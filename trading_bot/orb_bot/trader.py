"""Bot chạy thật trên Binance Futures (Testnet / Demo): đọc nến 15m, vào lệnh, theo dõi SL/TP, gửi report."""
from __future__ import annotations

import logging
import time
from dataclasses import asdict
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from zoneinfo import ZoneInfo

from .binance_client import BinanceError, BinanceFutures, floor_step, fmt, round_tick
from .config import base_url, sizing_config, strategy_config
from .notify import Notifier
from .report import build_report, compute_stats
from .storage import Store
from .strategy import Event, OrbStrategy, Sizer

log = logging.getLogger(__name__)


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


def parse_interval(s: str) -> timedelta:
    n, u = int(s[:-1]), s[-1]
    return {"m": timedelta(minutes=n), "h": timedelta(hours=n)}[u]


def iso(dt: datetime) -> str:
    return dt.astimezone(timezone.utc).isoformat(timespec="seconds")


def settings_text(cfg: dict) -> str:
    s, z = cfg["strategy"], cfg["sizing"]
    return (f"Session {s.get('session_start', '20:00')}-{s.get('session_end', '05:00')} {s.get('timezone', 'Asia/Ho_Chi_Minh')}, "
            f"ORB {s.get('orb_candles', 2)} nến, entry={s.get('entry_mode', 'body')}, RR={s.get('rr', 1.0)} | "
            f"Vốn đầu {z.get('base_stake', 5)}$, martingale={z.get('mode', 'add')}, tính theo {z.get('stake_mode', 'risk')}, "
            f"giới hạn chuỗi={z.get('max_steps', 0)}")


class LiveTrader:
    def __init__(self, cfg: dict, env: dict, client: BinanceFutures | None = None, store: Store | None = None,
                 notifier: Notifier | None = None):
        self.cfg = cfg
        ex = cfg["exchange"]
        self.symbol = ex.get("symbol", "NEARUSDT")
        self.interval = ex.get("interval", "15m")
        self.iv = parse_interval(self.interval)
        self.leverage = int(ex.get("leverage", 20))
        self.poll = float(ex.get("poll_seconds", 5))
        self.client = client or BinanceFutures(base_url(cfg), env.get("BINANCE_API_KEY", ""),
                                               env.get("BINANCE_API_SECRET", ""))
        self.store = store or Store(Path(cfg.get("data_dir", "data")) / "bot.db")
        self.notifier = notifier or Notifier(cfg["notify"], env)
        self.strategy = OrbStrategy(strategy_config(cfg))
        self.sizer = Sizer(sizing_config(cfg))
        self.tz = ZoneInfo(cfg["strategy"].get("timezone", "Asia/Ho_Chi_Minh"))
        self.report_time = cfg["report"].get("time", "07:00")
        self.report_dir = Path(cfg["report"].get("dir", "reports"))
        self.trade: dict | None = None
        self.last_open: datetime | None = None
        self.filters: dict = {}

    # ================================================================== startup
    def rebuild_sizer(self) -> None:
        self.sizer = Sizer(self.sizer.cfg)
        for t in self.store.trades(self.symbol):
            if t["status"] == "CLOSED" and t["pnl"] is not None:
                self.sizer.record(t["pnl"])

    def start(self) -> None:
        c = self.client
        c.sync_time()
        if c.is_hedge_mode():
            raise RuntimeError("Tài khoản Futures đang ở Hedge Mode – hãy chuyển sang One-way Mode rồi chạy lại.")
        c.set_leverage(self.symbol, self.leverage)
        self.filters = c.symbol_filters(self.symbol)
        self.rebuild_sizer()

        self.trade = self.store.active_trade(self.symbol)
        if self.trade and self.trade["status"] == "OPEN" and c.position_amt(self.symbol) == 0:
            self.finalize(None)

        # Dựng lại trạng thái ORB của session hiện tại từ nến cũ (không vào lệnh cho nến cũ)
        now = utcnow()
        candles = [k for k in c.klines(self.symbol, self.interval, limit=150) if k.close_time <= now]
        for k in candles:
            self.strategy.on_candle(k, flat=True)
        if candles:
            self.last_open = candles[-1].open_time
        sd = self.strategy.session_date
        if sd and any(t["session_date"] == str(sd) for t in self.store.trades(self.symbol)):
            self.strategy.traded = True

        bal = c.balance()
        self.notifier.message(
            f"🤖 Bot NY ORB khởi động – {self.symbol}, số dư {bal:.2f} USDT, đòn bẩy {self.leverage}x\n"
            f"Chuỗi thua hiện tại {self.sizer.loss_streak}, vốn lệnh kế {self.sizer.stake():.2f}$", trade=False)

    # ================================================================== main loop
    def run(self) -> None:
        self.start()
        while True:
            try:
                self.tick()
            except BinanceError as e:
                log.error("Lỗi Binance: %s", e)
            except Exception:  # noqa: BLE001
                log.exception("Lỗi không mong muốn")
            time.sleep(self.poll)

    def tick(self) -> None:
        now = utcnow()
        self.watchdog()
        self.process_candles(now)
        self.maybe_report(now)

    def process_candles(self, now: datetime) -> None:
        if self.last_open and now < self.last_open + 2 * self.iv + timedelta(seconds=2):
            return  # chưa có nến mới đóng
        ks = self.client.klines(self.symbol, self.interval, limit=10)
        for k in ks:
            if k.close_time <= now - timedelta(seconds=1) and (self.last_open is None or k.open_time > self.last_open):
                self.handle_candle(k)
                self.last_open = k.open_time

    # ================================================================== strategy events
    def handle_candle(self, k) -> None:
        for e in self.strategy.on_candle(k, flat=self.trade is None):
            sd = str(e.session_date)
            if e.kind == "SESSION_START":
                self.store.upsert_session(self.symbol, sd)
            elif e.kind == "ORB_READY":
                self.store.upsert_session(self.symbol, sd, orb_high=e.orb_high, orb_low=e.orb_low)
                self.notifier.message(f"📦 ORB {self.symbol} phiên {sd}: High {e.orb_high} / Low {e.orb_low}")
            elif e.kind == "SKIP":
                self.store.upsert_session(self.symbol, sd, result="SKIP", note=e.reason)
                self.notifier.message(f"⏭️ {e.reason} ({'Buy' if e.side == 'LONG' else 'Sell'}, TP {e.tp:.4f})")
            elif e.kind == "ENTER":
                self.enter(e)
            elif e.kind == "SESSION_END":
                self.on_session_end(e)

    def on_session_end(self, e: Event) -> None:
        sd = str(e.session_date)
        t = self.trade
        if t and t["status"] == "PENDING":
            self.client.cancel_order(self.symbol, t["order_id"])
            self.sync_pending_after_cancel("Huỷ limit: hết session")
        if self.trade and self.trade["status"] == "OPEN" and self.strategy.cfg.close_at_session_end:
            self.close_position("SESSION_END")
        if not e.traded:
            self.store.upsert_session(self.symbol, sd, result="NO_BREAKOUT", note="Không có nến đóng ngoài vùng ORB")

    def enter(self, e: Event) -> None:
        f, sd = self.filters, str(e.session_date)
        stake = self.sizer.stake()
        qty = floor_step(self.sizer.quantity(e.entry, e.sl, e.tp), f["step"])
        if qty < f["min_qty"] or qty * e.entry < f["min_notional"]:
            self.store.upsert_session(self.symbol, sd, result="QTY_TOO_SMALL",
                                      note=f"qty {qty} < tối thiểu sàn (min notional {f['min_notional']})")
            self.notifier.message(f"⚠️ Bỏ lệnh: khối lượng {qty} nhỏ hơn mức tối thiểu của sàn")
            return
        side = "BUY" if e.side == "LONG" else "SELL"
        base = dict(symbol=self.symbol, session_date=sd, side=e.side, order_type=e.order_type, signal_time=iso(e.time),
                    planned_entry=e.entry, sl=e.sl, tp=e.tp, qty=qty, stake=stake, loss_streak=self.sizer.loss_streak)
        try:
            if e.order_type == "MARKET":
                r = self.client.new_order(symbol=self.symbol, side=side, type="MARKET", quantity=fmt(qty, f["step"]))
                price = float(r.get("avgPrice") or 0) or self.client.mark_price(self.symbol)
                self.store.add_trade(**base, status="OPEN", entry_time=iso(utcnow()), entry_price=price,
                                     order_id=r["orderId"])
                self.trade = self.store.active_trade(self.symbol)
                self.notifier.message(self._trade_text("✅ VÀO LỆNH", price))
                self.protect()
            else:
                px = round_tick(e.entry, f["tick"])
                r = self.client.new_order(symbol=self.symbol, side=side, type="LIMIT", timeInForce="GTC",
                                          quantity=fmt(qty, f["step"]), price=fmt(px, f["tick"]))
                self.store.add_trade(**base, status="PENDING", order_id=r["orderId"])
                self.trade = self.store.active_trade(self.symbol)
                self.notifier.message(self._trade_text("⏳ ĐẶT LIMIT", px))
            self.store.upsert_session(self.symbol, sd, result="TRADE")
        except BinanceError as err:
            log.error("Vào lệnh lỗi: %s", err)
            self.store.upsert_session(self.symbol, sd, result="ERROR", note=str(err))
            self.notifier.message(f"❌ Vào lệnh lỗi: {err}")

    def _trade_text(self, title: str, price: float) -> str:
        t = self.trade
        return (f"{title} {'BUY' if t['side'] == 'LONG' else 'SELL'} {self.symbol}\n"
                f"Entry {price:.4f} | SL {t['sl']:.4f} | TP {t['tp']:.4f}\n"
                f"Khối lượng {t['qty']} | Vốn lệnh {t['stake']:.2f}$ | Chuỗi thua trước {t['loss_streak']}")

    def protect(self) -> None:
        t, f = self.trade, self.filters
        close_side = "SELL" if t["side"] == "LONG" else "BUY"
        for kind, price in (("STOP_MARKET", t["sl"]), ("TAKE_PROFIT_MARKET", t["tp"])):
            try:
                self.client.protective_order(self.symbol, close_side, kind, fmt(round_tick(price, f["tick"]), f["tick"]))
            except BinanceError as e:
                if e.code == -2021:  # giá đã vượt mức SL/TP ngay khi khớp
                    self.close_position("SL" if kind == "STOP_MARKET" else "TP")
                    return
                log.warning("Không đặt được %s trên sàn: %s – bot sẽ tự theo dõi giá", kind, e)
                self.notifier.message(f"⚠️ Không đặt được {kind} trên sàn ({e.msg}). Bot sẽ tự đóng lệnh khi chạm giá.")

    # ================================================================== monitoring
    def watchdog(self) -> None:
        t = self.trade
        if not t:
            return
        if t["status"] == "PENDING":
            o = self.client.get_order(self.symbol, t["order_id"])
            if o["status"] == "FILLED":
                self._mark_open(float(o["avgPrice"]), float(o["executedQty"]))
            elif o["status"] in ("CANCELED", "EXPIRED", "REJECTED"):
                self.sync_pending_after_cancel(f"Lệnh limit {o['status']}")
            else:
                mark = self.client.mark_price(self.symbol)
                if (t["side"] == "LONG" and mark >= t["tp"]) or (t["side"] == "SHORT" and mark <= t["tp"]):
                    self.client.cancel_order(self.symbol, t["order_id"])
                    self.sync_pending_after_cancel("Huỷ limit: giá chạm TP trước khi khớp")
            return
        amt = self.client.position_amt(self.symbol)
        if amt == 0:
            self.finalize(None)  # SL/TP trên sàn đã khớp
            return
        mark = self.client.mark_price(self.symbol)
        if t["side"] == "LONG":
            hit = "SL" if mark <= t["sl"] else "TP" if mark >= t["tp"] else None
        else:
            hit = "SL" if mark >= t["sl"] else "TP" if mark <= t["tp"] else None
        if hit:
            self.close_position(hit)

    def _mark_open(self, price: float, qty: float) -> None:
        self.store.update_trade(self.trade["id"], status="OPEN", entry_price=price, qty=qty, entry_time=iso(utcnow()))
        self.trade = self.store.active_trade(self.symbol)
        self.notifier.message(self._trade_text("✅ LIMIT ĐÃ KHỚP", price))
        self.protect()

    def sync_pending_after_cancel(self, note: str) -> None:
        o = self.client.get_order(self.symbol, self.trade["order_id"])
        filled = float(o.get("executedQty", 0))
        if filled > 0:  # khớp một phần trước khi huỷ -> giữ phần đã khớp như lệnh bình thường
            self._mark_open(float(o["avgPrice"]), filled)
            return
        self.store.update_trade(self.trade["id"], status="CANCELLED", note=note)
        self.store.upsert_session(self.symbol, self.trade["session_date"], result="LIMIT_CANCELLED", note=note)
        self.notifier.message(f"🚫 {note}")
        self.trade = None

    def close_position(self, reason: str) -> None:
        amt = self.client.position_amt(self.symbol)
        if amt != 0:
            try:
                self.client.new_order(symbol=self.symbol, side="SELL" if amt > 0 else "BUY", type="MARKET",
                                      quantity=fmt(abs(amt), self.filters["step"]), reduceOnly="true")
            except BinanceError as e:
                log.warning("Đóng lệnh lỗi (có thể sàn đã đóng): %s", e)
        self.finalize(reason)

    def finalize(self, reason: str | None) -> None:
        t = self.trade
        self.client.cancel_all(self.symbol)
        start_ms = int(datetime.fromisoformat(t["entry_time"]).timestamp() * 1000) - 2000
        time.sleep(1.5)  # chờ sàn cập nhật lịch sử
        pnl, fees = self.client.income_since(self.symbol, start_ms)
        exit_price = self.client.last_trade_price(self.symbol, start_ms)
        if reason is None:
            reason = "TP" if exit_price and abs(exit_price - t["tp"]) < abs(exit_price - t["sl"]) else "SL"
        self.store.update_trade(t["id"], status="CLOSED", exit_time=iso(utcnow()), exit_price=exit_price,
                                exit_reason=reason, pnl=pnl, fees=fees)
        self.sizer.record(pnl)
        self.trade = None
        icon = "🟢" if pnl >= 0 else "🔴"
        self.notifier.message(f"{icon} ĐÓNG LỆNH ({reason}) {self.symbol}: {pnl:+.2f} USDT (phí {fees:.2f})\n"
                              f"Chuỗi thua {self.sizer.loss_streak} → vốn lệnh kế {self.sizer.stake():.2f}$")

    # ================================================================== daily report
    def maybe_report(self, now: datetime) -> None:
        local = now.astimezone(self.tz)
        if local.strftime("%H:%M") < self.report_time:
            return
        today = local.date().isoformat()
        if self.store.get("last_report") == today:
            return
        self.daily_report(local.date())
        self.store.set("last_report", today)

    def daily_report(self, day: date | None = None) -> Path:
        day = day or utcnow().astimezone(self.tz).date()
        session_day = (day - timedelta(days=1)).isoformat()
        try:
            bal = self.client.balance()
            self.store.set_equity(session_day, bal)
        except BinanceError as e:
            log.warning("Không lấy được số dư: %s", e)
            bal = None
        trades, sessions = self.store.trades(self.symbol), self.store.sessions(self.symbol)
        meta = {"symbol": self.symbol, "account": self.cfg["exchange"].get("network", "testnet"), "balance": bal,
                "loss_streak": self.sizer.loss_streak, "cum_loss": self.sizer.cum_loss,
                "next_stake": self.sizer.stake(), "settings": settings_text(self.cfg)}
        path = build_report(self.report_dir / f"ORB_{self.symbol}_{day.isoformat()}.xlsx", trades, sessions,
                            self.store.equity(), meta)
        st = compute_stats(trades)
        last = [t for t in trades if t["session_date"] == session_day and t["status"] == "CLOSED"]
        sess = next((s for s in sessions if s["session_date"] == session_day), None)
        day_pnl = sum(t["pnl"] for t in last)
        day_line = (f"Phiên {session_day}: {len(last)} lệnh, {day_pnl:+.2f} USDT" if last else
                    f"Phiên {session_day}: không có lệnh ({(sess or {}).get('note') or (sess or {}).get('result') or 'không có dữ liệu'})")
        caption = (f"📊 Báo cáo NY ORB {self.symbol} – {day.strftime('%d/%m/%Y')}\n{day_line}\n"
                   f"Tổng: {st['trades']} lệnh, winrate {st['winrate']:.1%}, lời/lỗ {st['net']:+.2f} USDT, "
                   f"max DD {st['max_dd']:.2f}\nSố dư: {bal if bal is None else f'{bal:.2f}'} USDT")
        self.notifier.send_report(path, caption)
        return path
