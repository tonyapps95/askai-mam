"""Dòng lệnh:
  python -m orb_bot check                 # kiểm tra API key, số dư, chế độ vị thế
  python -m orb_bot run                   # chạy bot (để máy/VPS bật liên tục)
  python -m orb_bot report                # tạo + gửi report ngay
  python -m orb_bot backtest --days 90    # backtest dữ liệu Binance thật (cần mạng)
  python -m orb_bot backtest --csv file.csv
"""
from __future__ import annotations

import argparse
import logging
import sys
from datetime import date
from logging.handlers import RotatingFileHandler
from pathlib import Path

from .binance_client import BinanceFutures
from .config import BASE_URLS, base_url, load_config, load_env, sizing_config, strategy_config


def setup_logging(log_dir: str) -> None:
    Path(log_dir).mkdir(parents=True, exist_ok=True)
    fmt = logging.Formatter("%(asctime)s %(levelname)s %(name)s: %(message)s")
    root = logging.getLogger()
    root.setLevel(logging.INFO)
    fh = RotatingFileHandler(Path(log_dir) / "bot.log", maxBytes=5_000_000, backupCount=5, encoding="utf-8")
    fh.setFormatter(fmt)
    sh = logging.StreamHandler(sys.stdout)
    sh.setFormatter(fmt)
    root.addHandler(fh)
    root.addHandler(sh)


def main(argv: list[str] | None = None) -> None:
    ap = argparse.ArgumentParser(prog="orb_bot")
    ap.add_argument("command", choices=["run", "check", "report", "backtest"])
    ap.add_argument("--config", default="config.yaml")
    ap.add_argument("--env", default=".env")
    ap.add_argument("--csv", help="backtest: file CSV nến 15m")
    ap.add_argument("--days", type=int, default=90, help="backtest: số ngày lấy từ Binance")
    ap.add_argument("--out", help="backtest: đường dẫn file Excel")
    a = ap.parse_args(argv)

    cfg, env = load_config(a.config), load_env(a.env)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    setup_logging(cfg.get("log_dir", "logs"))
    symbol = cfg["exchange"].get("symbol", "NEARUSDT")

    if a.command == "backtest":
        from .backtest import fetch_history, load_csv, run_backtest
        from .report import build_report, compute_stats
        from .trader import settings_text

        if a.csv:
            candles = load_csv(a.csv)
        else:  # dữ liệu sàn thật (public, không cần API key)
            candles = fetch_history(BinanceFutures(BASE_URLS["live"]), symbol, a.days)
        res = run_backtest(candles, strategy_config(cfg), sizing_config(cfg), symbol,
                           fee_rate=float(cfg.get("backtest", {}).get("fee_rate", 0.0005)),
                           initial=float(cfg.get("backtest", {}).get("initial_capital", 1000)))
        sz = res["sizer"]
        out = a.out or Path(cfg["report"].get("dir", "reports")) / f"BACKTEST_{symbol}_{date.today()}.xlsx"
        build_report(out, res["trades"], res["sessions"], res["equity"],
                     {"symbol": symbol, "account": "backtest", "balance": res["balance"], "loss_streak": sz.loss_streak,
                      "cum_loss": sz.cum_loss, "next_stake": sz.stake(), "settings": settings_text(cfg)})
        st = compute_stats(res["trades"])
        print(f"{len(candles)} nến | {st['trades']} lệnh | winrate {st['winrate']:.1%} | lời/lỗ {st['net']:+.2f} | "
              f"max DD {st['max_dd']:.2f} | file: {out}")
        return

    from .trader import LiveTrader

    if not env.get("BINANCE_API_KEY") or not env.get("BINANCE_API_SECRET"):
        sys.exit("Thiếu BINANCE_API_KEY / BINANCE_API_SECRET trong file .env")
    trader = LiveTrader(cfg, env)
    if a.command == "check":
        c = trader.client
        c.sync_time()
        print("Kết nối:", base_url(cfg))
        print("Số dư USDT:", c.balance())
        print("Hedge mode:", c.is_hedge_mode(), "(cần False)")
        print("Bộ lọc symbol:", c.symbol_filters(symbol))
        print("Telegram:", trader.notifier.use_tg, "| Email:", trader.notifier.use_email)
        trader.notifier.message("✅ Kết nối bot NY ORB thành công", trade=False)
    elif a.command == "report":
        trader.client.sync_time()
        trader.rebuild_sizer()
        print("Đã tạo:", trader.daily_report())
    else:
        trader.run()


if __name__ == "__main__":
    main()
