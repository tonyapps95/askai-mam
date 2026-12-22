import math
import random
from datetime import datetime, timedelta, timezone

import pytest

from orb_bot.strategy import Candle
from orb_bot.trend import TrendConfig, ema, htf_trend, run_trend_backtest, split_trades, summarize

M15 = timedelta(minutes=15)
T0 = datetime(2024, 1, 1, tzinfo=timezone.utc)


def walk(n, drift=0.0, vol=0.003, seed=1, start=100.0):
    rnd = random.Random(seed)
    out, p = [], start
    for i in range(n):
        o = p
        c = o * (1 + drift + rnd.gauss(0, vol))
        h = max(o, c) * (1 + abs(rnd.gauss(0, vol / 2)))
        lo = min(o, c) * (1 - abs(rnd.gauss(0, vol / 2)))
        t = T0 + i * M15
        out.append(Candle(t, o, h, lo, c, t + M15))
        p = c
    return out


def test_ema_matches_definition():
    e = ema([1, 2, 3, 4, 5], 3)
    assert e[:2] == [None, None] and e[2] == 2
    assert e[3] == pytest.approx(4 * 0.5 + 2 * 0.5)


def test_htf_uses_only_closed_hours():
    c = walk(400)
    cfg = TrendConfig(ema_fast_htf=2, ema_slow_htf=3)
    tr = htf_trend(c, cfg)
    # thay đổi giá của giờ hiện tại không được ảnh hưởng tới giá trị đang dùng
    i = 300  # bar đầu tiên của 1 giờ (300 % 4 == 0)
    c2 = c[:i] + [Candle(k.open_time, k.open * 2, k.high * 2, k.low * 2, k.close * 2, k.close_time) for k in c[i:]]
    assert htf_trend(c2, cfg)[i + 3] == tr[i + 3]
    assert htf_trend(c2, cfg)[i + 4] != tr[i + 4]  # sang giờ mới mới thấy


def test_random_walk_has_no_edge():
    """Kiểm tra không 'nhìn trước tương lai': dữ liệu ngẫu nhiên phải ra winrate ~25% và PF < 1 vì phí."""
    s = summarize(run_trend_backtest(walk(96 * 365, seed=3), TrendConfig())["trades"])
    assert s["trades"] > 200
    assert 0.20 < s["winrate"] < 0.30
    assert s["pf"] < 1.05


def test_trending_market_is_profitable_and_rr_is_3():
    c = walk(96 * 120, drift=0.0004, seed=5)
    res = run_trend_backtest(c, TrendConfig(slippage=0, fee_rate=0))
    s = summarize(res["trades"])
    assert s["trades"] > 30 and s["net"] > 0
    t = next(t for t in res["trades"] if t["exit_reason"] == "TP")
    assert abs(t["tp"] - t["entry_price"]) == pytest.approx(3 * abs(t["entry_price"] - t["sl"]))
    assert t["pnl"] == pytest.approx(60)  # rủi ro 20$ x 3
    assert all(x["side"] == "LONG" for x in res["trades"][5:])  # xu hướng tăng -> chỉ Buy


def test_loss_is_one_r_and_split():
    c = walk(96 * 120, seed=9)
    res = run_trend_backtest(c, TrendConfig(slippage=0, fee_rate=0))
    sl = [t for t in res["trades"] if t["exit_reason"] == "SL" and math.isclose(t["exit_price"], t["sl"])]
    assert sl and all(t["pnl"] == pytest.approx(-20) for t in sl)  # thua đúng 1R khi khớp tại SL
    cut = c[len(c) // 2].open_time
    a, b = split_trades(res["trades"], cut)
    assert len(a) + len(b) == len(res["trades"])


class PagingClient:
    def __init__(self, candles):
        self.candles, self.calls = candles, 0

    def klines(self, symbol, interval, limit=1000, start_ms=None, retries=3, **kw):
        self.calls += 1
        rows = [k for k in self.candles if k.open_time.timestamp() * 1000 >= start_ms]
        return rows[:limit]


def test_fetch_history_pages_and_caches(tmp_path, monkeypatch):
    import orb_bot.backtest as bt
    monkeypatch.setattr(bt.time, "sleep", lambda s: None)
    now = datetime.now(timezone.utc).replace(second=0, microsecond=0)
    now -= timedelta(minutes=now.minute % 15)
    c = walk(96 * 30)
    shift = now - c[-1].close_time
    c = [Candle(k.open_time + shift, k.open, k.high, k.low, k.close, k.close_time + shift) for k in c]
    cl = PagingClient(c)
    got = bt.fetch_history(cl, "TEST", 20, cache_dir=tmp_path, pause=0)
    assert 96 * 20 - 1 <= len(got) <= 96 * 20 and cl.calls >= 2
    assert (tmp_path / "TEST_15m.csv").exists()
    cl2 = PagingClient(c)
    again = bt.fetch_history(cl2, "TEST", 20, cache_dir=tmp_path, pause=0)
    assert cl2.calls == 1 and [k.close for k in again] == pytest.approx([k.close for k in got])
