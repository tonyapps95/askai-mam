"""Backtest offline dùng CHUNG logic với bot live – để so sánh với TradingView và kiểm tra cấu hình."""
from __future__ import annotations

import csv
from datetime import datetime, timedelta, timezone
from pathlib import Path

from .strategy import Candle, OrbStrategy, Sizer, SizingConfig, StrategyConfig


def load_csv(path: str | Path, interval: timedelta = timedelta(minutes=15)) -> list[Candle]:
    """CSV có cột time,open,high,low,close (time = unix giây/ms hoặc ISO) – vd. file export từ TradingView."""
    out = []
    with open(path, newline="", encoding="utf-8-sig") as f:
        for r in csv.DictReader(f):
            r = {k.strip().lower(): v for k, v in r.items()}
            t = r.get("time") or r.get("open_time") or r.get("date")
            if t.replace(".", "").isdigit():
                v = float(t)
                dt = datetime.fromtimestamp(v / 1000 if v > 1e11 else v, tz=timezone.utc)
            else:
                dt = datetime.fromisoformat(t)
                dt = dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)
            out.append(Candle(dt, float(r["open"]), float(r["high"]), float(r["low"]), float(r["close"]), dt + interval))
    return sorted(out, key=lambda c: c.open_time)


def fetch_history(client, symbol: str, days: int, interval: str = "15m") -> list[Candle]:
    end = datetime.now(timezone.utc)
    start = end - timedelta(days=days)
    out: list[Candle] = []
    cur = int(start.timestamp() * 1000)
    while True:
        ks = client.klines(symbol, interval, limit=1500, start_ms=cur)
        ks = [k for k in ks if k.close_time <= end]
        if not ks:
            break
        out.extend(ks)
        cur = int(ks[-1].close_time.timestamp() * 1000)
        if len(ks) < 1500:
            break
    return out


def run_backtest(candles: list[Candle], scfg: StrategyConfig, zcfg: SizingConfig, symbol: str = "",
                 fee_rate: float = 0.0005, initial: float = 1000.0) -> dict:
    strat, sizer = OrbStrategy(scfg), Sizer(zcfg)
    trades: list[dict] = []
    sessions: dict[str, dict] = {}
    pos: dict | None = None  # lệnh đang mở / đang chờ

    def sess(sd, **kw):
        s = sessions.setdefault(sd, {"symbol": symbol, "session_date": sd, "orb_high": None, "orb_low": None,
                                     "result": None, "note": None})
        s.update(kw)

    def close(p, price, when, reason):
        d = 1 if p["side"] == "LONG" else -1
        fees = fee_rate * p["qty"] * (p["entry_price"] + price)
        pnl = d * (price - p["entry_price"]) * p["qty"] - fees
        p.update(status="CLOSED", exit_price=price, exit_time=when.isoformat(), exit_reason=reason, pnl=pnl, fees=fees)
        sizer.record(pnl)

    for k in candles:
        # ---- lệnh limit chờ khớp
        if pos and pos["status"] == "PENDING":
            long_ = pos["side"] == "LONG"
            e = pos["planned_entry"]
            if (long_ and k.low <= e) or (not long_ and k.high >= e):
                pos.update(status="OPEN", entry_price=min(k.open, e) if long_ else max(k.open, e),
                           entry_time=k.open_time.isoformat())
            elif (long_ and k.high >= pos["tp"]) or (not long_ and k.low <= pos["tp"]):
                pos.update(status="CANCELLED", note="Huỷ limit: chạm TP trước")
                sess(pos["session_date"], result="LIMIT_CANCELLED", note=pos["note"])
                pos = None
        # ---- kiểm tra SL/TP trong nến (giả định giống TradingView: giá đi về phía gần open trước)
        if pos and pos["status"] == "OPEN":
            long_ = pos["side"] == "LONG"
            sl, tp = pos["sl"], pos["tp"]
            if long_ and k.open <= sl or not long_ and k.open >= sl:
                close(pos, k.open, k.open_time, "SL")
            elif long_ and k.open >= tp or not long_ and k.open <= tp:
                close(pos, k.open, k.open_time, "TP")
            else:
                hit_sl = k.low <= sl if long_ else k.high >= sl
                hit_tp = k.high >= tp if long_ else k.low <= tp
                if hit_sl and hit_tp:
                    high_first = (k.high - k.open) < (k.open - k.low)
                    tp_first = high_first if long_ else not high_first
                    close(pos, tp if tp_first else sl, k.close_time, "TP" if tp_first else "SL")
                elif hit_sl:
                    close(pos, sl, k.close_time, "SL")
                elif hit_tp:
                    close(pos, tp, k.close_time, "TP")
            if pos["status"] == "CLOSED":
                pos = None

        # ---- logic chiến lược tại giá đóng nến
        for e in strat.on_candle(k, flat=pos is None):
            sd = str(e.session_date)
            if e.kind == "SESSION_START":
                sess(sd)
            elif e.kind == "ORB_READY":
                sess(sd, orb_high=e.orb_high, orb_low=e.orb_low)
            elif e.kind == "SKIP":
                sess(sd, result="SKIP", note=e.reason)
            elif e.kind == "ENTER":
                qty = sizer.quantity(e.entry, e.sl, e.tp)
                pos = {"id": len(trades) + 1, "symbol": symbol, "session_date": sd, "side": e.side,
                       "order_type": e.order_type, "status": "PENDING", "signal_time": e.time.isoformat(),
                       "entry_time": None, "entry_price": None, "planned_entry": e.entry, "sl": e.sl, "tp": e.tp,
                       "qty": qty, "stake": sizer.stake(), "loss_streak": sizer.loss_streak, "order_id": None,
                       "exit_time": None, "exit_price": None, "exit_reason": None, "pnl": None, "fees": None,
                       "note": None}
                if e.order_type == "MARKET":
                    pos.update(status="OPEN", entry_price=k.close, entry_time=e.time.isoformat())
                trades.append(pos)
                sess(sd, result="TRADE")
            elif e.kind == "SESSION_END":
                if pos and pos["status"] == "PENDING":
                    pos.update(status="CANCELLED", note="Huỷ limit: hết session")
                    sess(sd, result="LIMIT_CANCELLED", note=pos["note"])
                    pos = None
                if pos and pos["status"] == "OPEN" and scfg.close_at_session_end:
                    close(pos, k.close, k.close_time, "SESSION_END")
                    pos = None
                if not e.traded:
                    sess(sd, result="NO_BREAKOUT", note="Không có nến đóng ngoài vùng ORB")

    # số dư cuối mỗi phiên
    bal, equity = initial, []
    by_day: dict[str, float] = {}
    for t in trades:
        if t["status"] == "CLOSED":
            by_day[t["session_date"]] = by_day.get(t["session_date"], 0.0) + t["pnl"]
    for d in sorted(by_day):
        bal += by_day[d]
        equity.append({"day": d, "balance": bal})
    return {"trades": trades, "sessions": [sessions[k] for k in sorted(sessions)], "equity": equity,
            "balance": bal, "sizer": sizer}
