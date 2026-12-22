"""Trend Pullback 1:3 – chiến lược theo xu hướng, RR cố định 1:3, rủi ro cố định mỗi lệnh.

Luật (đánh giá tại giá ĐÓNG của mỗi nến 15m, không nhìn trước tương lai):
  Xu hướng (khung 1H, chỉ dùng nến 1H đã đóng):
      Long  : EMA50(1H) > EMA200(1H) và giá > EMA200(1H)
      Short : EMA50(1H) < EMA200(1H) và giá < EMA200(1H)
  Hồi về  : trong `pullback_bars` nến gần nhất có nến chạm EMA20(15m)
            (Long: low <= EMA20 · Short: high >= EMA20)
  Kích hoạt: Long : nến xanh, close > high nến trước và close > EMA20
            Short: nến đỏ, close < low nến trước và close < EMA20
  SL      : đáy (đỉnh) thấp (cao) nhất `swing_bars` nến gần nhất ∓ `sl_buffer_atr` x ATR
            Bỏ lệnh nếu khoảng SL < min_risk_atr x ATR hoặc > max_risk_atr x ATR
  TP      : entry ± rr x (khoảng SL)  (mặc định rr = 3)
  Quản lý : 1 lệnh tại một thời điểm, tối đa `max_trades_per_day` lệnh / ngày,
            rủi ro cố định `risk_usd` mỗi lệnh (không martingale).
Backtest giả định bảo thủ: nến chạm cả SL lẫn TP -> tính SL; giá gap qua SL -> khớp ở giá open;
lệnh vào/SL chịu thêm trượt giá `slippage`; phí `fee_rate` mỗi chiều.
"""
from __future__ import annotations

from collections import OrderedDict
from dataclasses import asdict, dataclass
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

from .strategy import Candle


@dataclass
class TrendConfig:
    ema_fast_htf: int = 50
    ema_slow_htf: int = 200
    htf_minutes: int = 60
    ema_ltf: int = 20
    atr_len: int = 14
    pullback_bars: int = 3
    swing_bars: int = 10
    sl_buffer_atr: float = 0.1
    min_risk_atr: float = 0.5
    max_risk_atr: float = 3.0
    rr: float = 3.0
    max_trades_per_day: int = 3
    allow_long: bool = True
    allow_short: bool = True
    risk_usd: float = 20.0
    fee_rate: float = 0.0005
    slippage: float = 0.0002
    timezone: str = "Asia/Ho_Chi_Minh"


# ---------------------------------------------------------------------------- indicators
def ema(values: list[float], n: int) -> list[float | None]:
    out: list[float | None] = []
    k = 2 / (n + 1)
    e = None
    for i, v in enumerate(values):
        if i < n - 1:
            out.append(None)
            continue
        e = sum(values[i - n + 1:i + 1]) / n if e is None else v * k + e * (1 - k)
        out.append(e)
    return out


def atr(c: list[Candle], n: int) -> list[float | None]:
    out: list[float | None] = []
    a = None
    trs = []
    for i, k in enumerate(c):
        tr = k.high - k.low if i == 0 else max(k.high - k.low, abs(k.high - c[i - 1].close), abs(k.low - c[i - 1].close))
        trs.append(tr)
        if i < n - 1:
            out.append(None)
        elif a is None:
            a = sum(trs[-n:]) / n
            out.append(a)
        else:
            a = (a * (n - 1) + tr) / n  # RMA giống ta.atr của TradingView
            out.append(a)
    return out


def htf_trend(c: list[Candle], cfg: TrendConfig) -> list[tuple[float | None, float | None]]:
    """(EMA nhanh, EMA chậm) của khung lớn, chỉ tính từ nến khung lớn ĐÃ ĐÓNG trước giờ mở nến hiện tại."""
    step = timedelta(minutes=cfg.htf_minutes)
    buckets: "OrderedDict[datetime, float]" = OrderedDict()
    for k in c:  # giá đóng của mỗi nến khung lớn = close của nến nhỏ cuối cùng trong khung
        ts = k.open_time.timestamp()
        b = datetime.fromtimestamp(ts - ts % step.total_seconds(), tz=k.open_time.tzinfo)
        buckets[b] = k.close
    times = list(buckets)
    closes = list(buckets.values())
    ef, es = ema(closes, cfg.ema_fast_htf), ema(closes, cfg.ema_slow_htf)
    out = []
    j = -1  # chỉ số nến khung lớn đã đóng mới nhất
    for k in c:
        while j + 1 < len(times) and times[j + 1] + step <= k.open_time:
            j += 1
        out.append((ef[j], es[j]) if j >= 0 else (None, None))
    return out


# ---------------------------------------------------------------------------- backtest
def run_trend_backtest(c: list[Candle], cfg: TrendConfig, symbol: str = "") -> dict:
    tz = ZoneInfo(cfg.timezone)
    closes = [k.close for k in c]
    e20 = ema(closes, cfg.ema_ltf)
    a = atr(c, cfg.atr_len)
    tr = htf_trend(c, cfg)
    trades: list[dict] = []
    pos: dict | None = None
    per_day: dict[str, int] = {}
    warm = max(cfg.swing_bars, cfg.pullback_bars, cfg.ema_ltf, cfg.atr_len) + 1

    def close_pos(p, price, when, reason):
        d = 1 if p["side"] == "LONG" else -1
        fees = cfg.fee_rate * p["qty"] * (p["entry_price"] + price)
        pnl = d * (price - p["entry_price"]) * p["qty"] - fees
        p.update(status="CLOSED", exit_price=price, exit_time=when.isoformat(), exit_reason=reason, pnl=pnl,
                 fees=fees, r=pnl / cfg.risk_usd)

    for i, k in enumerate(c):
        # ---- quản lý lệnh đang mở (từ nến sau nến vào lệnh)
        if pos:
            long_ = pos["side"] == "LONG"
            sl, tp = pos["sl"], pos["tp"]
            slip = 1 - cfg.slippage if long_ else 1 + cfg.slippage
            if (long_ and k.open <= sl) or (not long_ and k.open >= sl):
                close_pos(pos, k.open * slip, k.open_time, "SL")
            elif (long_ and k.open >= tp) or (not long_ and k.open <= tp):
                close_pos(pos, k.open, k.open_time, "TP")
            else:
                hit_sl = k.low <= sl if long_ else k.high >= sl
                hit_tp = k.high >= tp if long_ else k.low <= tp
                if hit_sl:  # bảo thủ: chạm cả 2 -> tính SL
                    close_pos(pos, sl * slip, k.close_time, "SL")
                elif hit_tp:
                    close_pos(pos, tp, k.close_time, "TP")
            if pos["status"] == "CLOSED":
                pos = None

        if pos or i < warm or e20[i] is None or a[i] is None or tr[i][1] is None:
            continue
        day = k.close_time.astimezone(tz).date().isoformat()
        if per_day.get(day, 0) >= cfg.max_trades_per_day:
            continue
        fast, slow = tr[i]
        prev = c[i - 1]
        recent = range(i - cfg.pullback_bars + 1, i + 1)
        swing = c[i - cfg.swing_bars + 1:i + 1]
        side = None
        if (cfg.allow_long and fast > slow and k.close > slow
                and any(c[j].low <= e20[j] for j in recent if e20[j] is not None)
                and k.close > k.open and k.close > prev.high and k.close > e20[i]):
            side, stop = "LONG", min(x.low for x in swing) - cfg.sl_buffer_atr * a[i]
        elif (cfg.allow_short and fast < slow and k.close < slow
              and any(c[j].high >= e20[j] for j in recent if e20[j] is not None)
              and k.close < k.open and k.close < prev.low and k.close < e20[i]):
            side, stop = "SHORT", max(x.high for x in swing) + cfg.sl_buffer_atr * a[i]
        if not side:
            continue
        entry = k.close * (1 + cfg.slippage if side == "LONG" else 1 - cfg.slippage)
        risk = abs(entry - stop)
        if not (cfg.min_risk_atr * a[i] <= risk <= cfg.max_risk_atr * a[i]):
            continue
        tp = entry + cfg.rr * risk if side == "LONG" else entry - cfg.rr * risk
        pos = {"id": len(trades) + 1, "symbol": symbol, "session_date": day, "side": side, "order_type": "MARKET",
               "status": "OPEN", "signal_time": k.close_time.isoformat(), "entry_time": k.close_time.isoformat(),
               "entry_price": entry, "planned_entry": k.close, "sl": stop, "tp": tp, "qty": cfg.risk_usd / risk,
               "stake": cfg.risk_usd, "loss_streak": 0, "order_id": None, "exit_time": None, "exit_price": None,
               "exit_reason": None, "pnl": None, "fees": None, "note": None, "r": None}
        trades.append(pos)
        per_day[day] = per_day.get(day, 0) + 1

    if pos:  # lệnh còn mở ở cuối dữ liệu -> đóng ở giá cuối
        close_pos(pos, c[-1].close, c[-1].close_time, "END")
    return {"trades": trades, "config": asdict(cfg)}


# ---------------------------------------------------------------------------- thống kê
def monthly(trades: list[dict], tz: str = "Asia/Ho_Chi_Minh") -> "OrderedDict[str, float]":
    z = ZoneInfo(tz)
    m: "OrderedDict[str, float]" = OrderedDict()
    for t in sorted((t for t in trades if t["status"] == "CLOSED"), key=lambda t: t["exit_time"]):
        key = datetime.fromisoformat(t["exit_time"]).astimezone(z).strftime("%Y-%m")
        m[key] = m.get(key, 0.0) + t["pnl"]
    return m


def summarize(trades: list[dict]) -> dict:
    closed = [t for t in trades if t["status"] == "CLOSED"]
    pnls = [t["pnl"] for t in closed]
    wins = [p for p in pnls if p > 0]
    losses = [p for p in pnls if p <= 0]
    cum = peak = mdd = 0.0
    streak = max_streak = 0
    for p in pnls:
        cum += p
        peak = max(peak, cum)
        mdd = max(mdd, peak - cum)
        streak = streak + 1 if p <= 0 else 0
        max_streak = max(max_streak, streak)
    months = monthly(trades)
    mv = list(months.values())
    return {
        "trades": len(closed), "winrate": len(wins) / len(closed) if closed else 0.0,
        "net": sum(pnls), "pf": sum(wins) / -sum(losses) if losses and sum(losses) < 0 else float("inf"),
        "avg_r": sum(t["r"] for t in closed) / len(closed) if closed else 0.0,
        "max_dd": mdd, "max_loss_streak": max_streak,
        "months": len(mv), "pos_months": sum(v > 0 for v in mv) / len(mv) if mv else 0.0,
        "avg_month": sum(mv) / len(mv) if mv else 0.0, "worst_month": min(mv) if mv else 0.0,
        "best_month": max(mv) if mv else 0.0,
    }


CRITERIA = {"trades": 150, "pf": 1.3, "pos_months": 0.6}


def passes(s: dict, min_trades: int = CRITERIA["trades"]) -> bool:
    return s["trades"] >= min_trades and s["pf"] >= CRITERIA["pf"] and s["pos_months"] >= CRITERIA["pos_months"]


def split_trades(trades: list[dict], cut: datetime) -> tuple[list[dict], list[dict]]:
    """Chia lệnh theo thời điểm vào lệnh: trước `cut` = in-sample, từ `cut` = out-of-sample."""
    ins = [t for t in trades if datetime.fromisoformat(t["entry_time"]) < cut]
    return ins, [t for t in trades if datetime.fromisoformat(t["entry_time"]) >= cut]
