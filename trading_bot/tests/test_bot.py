from datetime import datetime, timedelta, timezone
from pathlib import Path

import openpyxl
import pytest

from orb_bot.backtest import run_backtest
from orb_bot.strategy import Candle, OrbStrategy, Sizer, SizingConfig, StrategyConfig
from orb_bot.storage import Store

M15 = timedelta(minutes=15)
DAY1 = datetime(2026, 12, 1, 13, 0, tzinfo=timezone.utc)  # 20:00 giờ VN


def mk(t, o, h, l, c):
    return Candle(t, o, h, l, c, t + M15)


def series(start, bars):
    return [mk(start + i * M15, *b) for i, b in enumerate(bars)]


def pre_session(n=4):
    return series(DAY1 - n * M15, [(10, 10.1, 9.9, 10)] * n)


# ---------------------------------------------------------------- strategy
def test_orb_uses_wicks_of_first_two_candles():
    s = OrbStrategy(StrategyConfig())
    for c in pre_session():
        s.on_candle(c)
    s.on_candle(mk(DAY1, 10, 10.5, 9.8, 10.1))        # nến 1
    ev = s.on_candle(mk(DAY1 + M15, 10.1, 10.3, 9.6, 10.0))  # nến 2: râu thấp hơn
    ready = [e for e in ev if e.kind == "ORB_READY"][0]
    assert (ready.orb_high, ready.orb_low) == (10.5, 9.6)


def test_short_body_entry_and_levels():
    s = OrbStrategy(StrategyConfig())
    bars = [(10, 10.5, 9.6, 10.1), (10.1, 10.3, 9.6, 10.0), (10.0, 10.1, 9.4, 9.5)]
    evs = [e for c in pre_session() + series(DAY1, bars) for e in s.on_candle(c)]
    enter = [e for e in evs if e.kind == "ENTER"][0]
    assert enter.side == "SHORT" and enter.order_type == "MARKET"
    assert enter.entry == 9.5 and enter.sl == 10.5 and enter.tp == pytest.approx(9.6 - 0.9)
    # chỉ 1 lệnh / session
    assert not [e for e in s.on_candle(mk(DAY1 + 3 * M15, 9.5, 9.5, 8, 8.1)) if e.kind == "ENTER"]


def test_skip_when_close_beyond_tp():
    s = OrbStrategy(StrategyConfig())
    bars = [(10, 10.2, 9.9, 10), (10, 10.1, 9.8, 10), (10, 10.9, 10, 10.8)]  # TP = 10.2+0.4 = 10.6
    evs = [e for c in pre_session() + series(DAY1, bars) for e in s.on_candle(c)]
    assert [e.kind for e in evs if e.kind in ("ENTER", "SKIP")] == ["SKIP"]


def test_level_entry_is_limit_at_orb_edge():
    s = OrbStrategy(StrategyConfig(entry_mode="level"))
    bars = [(10, 10.5, 9.6, 10.1), (10.1, 10.3, 9.6, 10.0), (10.2, 10.7, 10.2, 10.6)]
    e = [e for c in pre_session() + series(DAY1, bars) for e in s.on_candle(c) if e.kind == "ENTER"][0]
    assert e.side == "LONG" and e.order_type == "LIMIT" and e.entry == 10.5 and e.sl == 9.6


def test_strict_body_mode_requires_open_outside():
    s = OrbStrategy(StrategyConfig(breakout_mode="body"))
    bars = [(10, 10.5, 9.6, 10.1), (10.1, 10.3, 9.6, 10.0), (10.0, 10.7, 10.0, 10.6)]  # open trong vùng
    assert not [e for c in pre_session() + series(DAY1, bars) for e in s.on_candle(c) if e.kind == "ENTER"]


def test_midsession_start_is_ignored():
    s = OrbStrategy(StrategyConfig())
    evs = [e for c in series(DAY1 + 2 * M15, [(10, 10.1, 9.9, 10), (10, 12, 10, 11.9)]) for e in s.on_candle(c)]
    assert not [e for e in evs if e.kind in ("ENTER", "ORB_READY")]


def test_session_end_on_last_candle_0445_vn():
    s = OrbStrategy(StrategyConfig())
    bars = [(10, 10.1, 9.9, 10)] * 36  # 20:00 -> 04:45 VN
    evs = [e for c in pre_session() + series(DAY1, bars) for e in s.on_candle(c)]
    end = [e for e in evs if e.kind == "SESSION_END"]
    assert len(end) == 1 and end[0].time == DAY1 + 36 * M15 and not end[0].traded


# ---------------------------------------------------------------- sizing
def test_sizer_modes():
    add = Sizer(SizingConfig(mode="add"))
    mult = Sizer(SizingConfig(mode="mult"))
    for z in (add, mult):
        z.record(-5)
        z.record(-10)
    assert add.stake() == 15 and mult.stake() == 20
    add.record(3)
    assert add.stake() == 5

    cov = Sizer(SizingConfig(mode="cover"))
    cov.record(-5)
    cov.record(-7)
    assert cov.stake() == 12
    # theo TP: entry 10, tp 9 -> lời 1/đv -> qty 12
    assert cov.quantity(10, 11, 9) == pytest.approx(12)
    cov.cfg.cover_by_tp = False
    assert cov.quantity(10, 12, 9) == pytest.approx(6)

    capped = Sizer(SizingConfig(mode="add", max_steps=2))
    for _ in range(3):
        capped.record(-1)
    assert capped.loss_streak == 0 and capped.stake() == 5


def test_risk_sizing():
    z = Sizer(SizingConfig(mode="off", stake_mode="risk"))
    assert z.quantity(10, 9.5, 11) == pytest.approx(10)  # 5$ / 0.5
    z = Sizer(SizingConfig(mode="off", stake_mode="notional", leverage=20))
    assert z.quantity(10, 9.5, 11) == pytest.approx(10)  # 100$ / 10


# ---------------------------------------------------------------- backtest + report
def make_two_sessions():
    day2 = DAY1 + timedelta(days=1)
    s1 = [(10, 10.5, 9.6, 10.1), (10.1, 10.3, 9.6, 10.0), (10.0, 10.1, 9.4, 9.5), (9.5, 9.5, 8.6, 8.7)]  # short -> TP 8.7
    s1 += [(8.7, 8.8, 8.6, 8.7)] * 32
    s2 = [(10, 10.5, 9.6, 10.1), (10.1, 10.3, 9.6, 10.0), (10.0, 10.1, 9.4, 9.5), (9.5, 10.6, 9.4, 10.4)]  # short -> SL
    s2 += [(10.4, 10.5, 10.3, 10.4)] * 32
    gap = lambda start: series(start, [(8.7, 8.8, 8.6, 8.7)] * 60)  # noqa: E731
    return (pre_session() + series(DAY1, s1) + gap(DAY1 + 36 * M15)
            + series(day2, s2) + series(day2 + 36 * M15, [(10.4, 10.5, 10.3, 10.4)] * 10))


def test_backtest_and_excel(tmp_path):
    from orb_bot.report import build_report
    res = run_backtest(make_two_sessions(), StrategyConfig(), SizingConfig(mode="add"), "TEST", fee_rate=0)
    closed = [t for t in res["trades"] if t["status"] == "CLOSED"]
    assert [t["exit_reason"] for t in closed] == ["TP", "SL"]
    assert closed[0]["pnl"] == pytest.approx(0.8 * 5)        # risk 5$ tới SL 1.0, lời 0.8
    assert closed[1]["pnl"] == pytest.approx(-5)
    assert res["sizer"].stake() == 10
    p = build_report(tmp_path / "r.xlsx", res["trades"], res["sessions"], res["equity"],
                     {"symbol": "TEST", "next_stake": 10})
    wb = openpyxl.load_workbook(p)
    assert wb.sheetnames == ["Tổng quan", "Lệnh", "Theo ngày", "Theo tháng", "Phiên"]
    assert wb["Lệnh"].max_row == 3


# ---------------------------------------------------------------- live trader with fake exchange
class FakeClient:
    def __init__(self, candles):
        self.candles, self.now_idx = candles, 0
        self.pos = 0.0
        self.mark = 10.0
        self.orders = []
        self.income = 0.0

    def sync_time(self): pass
    def is_hedge_mode(self): return False
    def set_leverage(self, *a): pass
    def balance(self): return 1000 + self.income
    def symbol_filters(self, s): return {"tick": 0.001, "step": 0.1, "min_qty": 0.1, "min_notional": 5}
    def klines(self, symbol, interval, limit=10, **kw): return self.candles[: self.now_idx][-limit:]
    def mark_price(self, s): return self.mark
    def position_amt(self, s): return self.pos
    def cancel_all(self, s): pass
    def cancel_order(self, *a): pass
    def last_trade_price(self, s, ms): return self.mark
    def income_since(self, s, ms): return self.income, 0.1

    def new_order(self, **p):
        self.orders.append(p)
        q = float(p["quantity"])
        self.pos += q if p["side"] == "BUY" else -q
        if p.get("reduceOnly"):
            self.pos = 0.0
        return {"orderId": len(self.orders), "avgPrice": str(self.mark)}

    def protective_order(self, *a):
        self.orders.append(a)
        return {}


class FakeNotifier:
    def __init__(self): self.msgs, self.files = [], []
    def message(self, t, trade=True): self.msgs.append(t)
    def send_report(self, p, c): self.files.append(p)


def test_live_trader_flow(tmp_path, monkeypatch):
    import orb_bot.trader as tr
    monkeypatch.setattr(tr.time, "sleep", lambda s: None)
    candles = make_two_sessions()
    cfg = {"exchange": {"symbol": "TEST"}, "strategy": {}, "sizing": {"mode": "add"},
           "report": {"dir": str(tmp_path)}, "notify": {}}
    fc, fn = FakeClient(candles), FakeNotifier()
    t = tr.LiveTrader(cfg, {}, client=fc, store=Store(tmp_path / "db.sqlite"), notifier=fn)
    fc.now_idx = 4  # chỉ có nến trước session
    t.start()
    # phát lần lượt từng nến của session 1
    for i in range(5, 8):
        fc.now_idx = i
        t.handle_candle(candles[i - 1])
    assert t.trade and t.trade["side"] == "SHORT" and t.trade["status"] == "OPEN"
    assert fc.orders[0]["type"] == "MARKET" and fc.orders[0]["quantity"] == "5.0"  # 5$ / (10.5-9.5)
    # giá chạm TP -> bot tự đóng
    fc.mark, fc.income = 8.69, 4.0
    t.watchdog()
    assert t.trade is None and fc.pos == 0
    tr_ = t.store.trades("TEST")[0]
    assert tr_["status"] == "CLOSED" and tr_["exit_reason"] == "TP" and tr_["pnl"] == 4.0
    path = t.daily_report(DAY1.date() + timedelta(days=1))
    assert Path(path).exists() and fn.files
