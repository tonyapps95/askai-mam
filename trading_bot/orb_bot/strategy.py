"""Logic thuần (không gọi API) của NY ORB Breakout – giống hệt bản Pine Script.

- Session NY theo giờ địa phương (mặc định 20:00 - 05:00 giờ Việt Nam).
- ORB = high/low (tính cả râu) của N cây nến đầu session (mặc định 2 nến 15m).
- Nến ĐÓNG ngoài vùng -> tín hiệu. Cạnh nào bị break trước lấy cạnh đó, 1 lệnh / session.
- Entry: giá đóng nến breakout ("body") hoặc limit tại thanh H/L ("level").
- SL = thanh đối diện. TP = thanh H/L ± (H - L) x RR.
- Nến breakout đóng vượt quá TP -> bỏ qua lệnh.
"""
from __future__ import annotations

from dataclasses import dataclass, field
from datetime import date, datetime, time, timedelta
from zoneinfo import ZoneInfo


@dataclass
class Candle:
    open_time: datetime  # timezone-aware (UTC)
    open: float
    high: float
    low: float
    close: float
    close_time: datetime  # = open_time + interval


@dataclass
class StrategyConfig:
    session_start: str = "20:00"
    session_end: str = "05:00"
    timezone: str = "Asia/Ho_Chi_Minh"
    orb_candles: int = 2
    breakout_mode: str = "close"  # "close" = close ngoài vùng | "body" = cả thân nến ngoài vùng
    entry_mode: str = "body"  # "body" = vào tại giá đóng nến breakout | "level" = limit tại thanh H/L
    rr: float = 1.0
    allow_long: bool = True
    allow_short: bool = True
    close_at_session_end: bool = True


@dataclass
class Event:
    kind: str  # SESSION_START | ORB_READY | ENTER | SKIP | SESSION_END
    time: datetime
    session_date: date
    orb_high: float | None = None
    orb_low: float | None = None
    side: str | None = None  # "LONG" | "SHORT"
    entry: float | None = None
    sl: float | None = None
    tp: float | None = None
    order_type: str | None = None  # "MARKET" | "LIMIT"
    reason: str = ""
    traded: bool = False  # cho SESSION_END: session đã có tín hiệu chưa


def _parse_hhmm(s: str) -> time:
    h, m = s.split(":")
    return time(int(h), int(m))


class OrbStrategy:
    def __init__(self, cfg: StrategyConfig):
        self.cfg = cfg
        self.tz = ZoneInfo(cfg.timezone)
        self.start = _parse_hhmm(cfg.session_start)
        self.end = _parse_hhmm(cfg.session_end)
        self.reset_session()
        self._prev_in = False

    # ------------------------------------------------------------------ session helpers
    def reset_session(self) -> None:
        self.session_date: date | None = None
        self.orb_high: float | None = None
        self.orb_low: float | None = None
        self.count = 0
        self.ready = False
        self.traded = False

    def in_session(self, t: datetime) -> bool:
        lt = t.astimezone(self.tz).time()
        if self.start < self.end:
            return self.start <= lt < self.end
        return lt >= self.start or lt < self.end

    def session_date_of(self, t: datetime) -> date:
        lt = t.astimezone(self.tz)
        if self.start > self.end and lt.time() < self.end:
            return (lt - timedelta(days=1)).date()
        return lt.date()

    # ------------------------------------------------------------------ main
    def on_candle(self, c: Candle, flat: bool = True) -> list[Event]:
        """Gọi cho MỖI nến đã đóng, theo thứ tự thời gian.
        flat=False khi đang có lệnh / lệnh chờ (giống strategy.position_size == 0 trong Pine)."""
        ev: list[Event] = []
        ins = self.in_session(c.open_time)

        if ins and not self._prev_in and c.open_time.astimezone(self.tz).time() != self.start:
            # Dữ liệu bắt đầu giữa session (vd. bot vừa khởi động) -> không đủ ORB, bỏ session này
            self.reset_session()
        elif ins and not self._prev_in:
            self.reset_session()
            self.session_date = self.session_date_of(c.open_time)
            self.orb_high, self.orb_low, self.count = c.high, c.low, 1
            ev.append(self._ev("SESSION_START", c))
        elif ins and not self.ready and self.session_date is not None:
            self.count += 1
            self.orb_high = max(self.orb_high, c.high)
            self.orb_low = min(self.orb_low, c.low)

        just_done = False
        if ins and self.session_date is not None and not self.ready and self.count >= self.cfg.orb_candles:
            self.ready = True
            just_done = True
            ev.append(self._ev("ORB_READY", c))

        if ins and self.ready and not just_done and not self.traded and flat:
            h, l = self.orb_high, self.orb_low
            strict = self.cfg.breakout_mode == "body"
            bull = c.close > h and (not strict or min(c.open, c.close) > h)
            bear = c.close < l and (not strict or max(c.open, c.close) < l)
            if bull and self.cfg.allow_long:
                ev.append(self._signal(True, c))
            elif bear and self.cfg.allow_short:
                ev.append(self._signal(False, c))
            if bull or bear:
                self.traded = True

        # nến cuối cùng của session (nến kế tiếp nằm ngoài session)
        if ins and self.session_date is not None and not self.in_session(c.close_time):
            e = self._ev("SESSION_END", c)
            e.traded = self.traded
            ev.append(e)

        self._prev_in = ins
        return ev

    def _ev(self, kind: str, c: Candle) -> Event:
        return Event(kind, c.close_time, self.session_date, self.orb_high, self.orb_low)

    def _signal(self, is_long: bool, c: Candle) -> Event:
        h, l, rr = self.orb_high, self.orb_low, self.cfg.rr
        rng = h - l
        level = self.cfg.entry_mode == "level"
        entry = (h if is_long else l) if level else c.close
        sl = l if is_long else h
        tp = h + rng * rr if is_long else l - rng * rr
        e = self._ev("ENTER", c)
        e.side = "LONG" if is_long else "SHORT"
        e.entry, e.sl, e.tp = entry, sl, tp
        e.order_type = "LIMIT" if level else "MARKET"
        if (is_long and c.close >= tp) or (not is_long and c.close <= tp):
            e.kind = "SKIP"
            e.reason = "Bỏ qua: nến breakout đóng vượt TP"
        return e


# ---------------------------------------------------------------------- position sizing
@dataclass
class SizingConfig:
    base_stake: float = 5.0
    mode: str = "add"  # off | add (+5) | mult (x2) | cover (gỡ lỗ cộng dồn)
    step: float = 5.0
    mult: float = 2.0
    max_steps: int = 0  # 0 = không giới hạn
    stake_mode: str = "risk"  # risk = tiền mất khi chạm SL | notional = giá trị vị thế (x leverage)
    leverage: float = 1.0  # chỉ dùng cho stake_mode = notional
    cover_by_tp: bool = True


@dataclass
class Sizer:
    cfg: SizingConfig
    loss_streak: int = 0
    cum_loss: float = 0.0

    def record(self, pnl: float) -> None:
        """Ghi nhận kết quả 1 lệnh đã đóng (pnl thật, đã trừ phí)."""
        if pnl < 0:
            self.loss_streak += 1
            self.cum_loss += -pnl
        else:
            self.loss_streak = 0
            self.cum_loss = 0.0
        if self.cfg.max_steps > 0 and self.loss_streak > self.cfg.max_steps:
            self.loss_streak = 0
            self.cum_loss = 0.0

    @property
    def is_cover(self) -> bool:
        return self.cfg.mode == "cover" and self.loss_streak > 0

    def stake(self) -> float:
        c, n = self.cfg, self.loss_streak
        if c.mode == "mult":
            return c.base_stake * c.mult ** n
        if c.mode == "cover":
            return max(c.base_stake, self.cum_loss)
        if c.mode == "add":
            return c.base_stake + c.step * n
        return c.base_stake

    def quantity(self, entry: float, sl: float, tp: float) -> float:
        s = self.stake()
        if self.is_cover:
            dist = abs(tp - entry) if self.cfg.cover_by_tp else abs(entry - sl)
            return s / dist
        if self.cfg.stake_mode == "risk":
            return s / abs(entry - sl)
        return s * self.cfg.leverage / entry
