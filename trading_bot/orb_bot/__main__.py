"""Dòng lệnh:
  python -m orb_bot check                 # kiểm tra API key, số dư, chế độ vị thế
  python -m orb_bot run                   # chạy bot (để máy/VPS bật liên tục)
  python -m orb_bot report                # tạo + gửi report ngay
  python -m orb_bot backtest --days 90    # backtest dữ liệu Binance thật (cần mạng)
  python -m orb_bot backtest --csv file.csv
  python -m orb_bot trend --days 1095 --symbols BTCUSDT,ETHUSDT,SOLUSDT,NEARUSDT   # Trend Pullback 1:3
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
    ap.add_argument("command", choices=["run", "check", "report", "backtest", "trend"])
    ap.add_argument("--config", default="config.yaml")
    ap.add_argument("--env", default=".env")
    ap.add_argument("--csv", help="backtest: file CSV nến 15m")
    ap.add_argument("--days", type=int, default=90, help="backtest: số ngày lấy từ Binance")
    ap.add_argument("--out", help="backtest: đường dẫn file Excel")
    ap.add_argument("--symbols", help="trend: danh sách symbol, cách nhau bởi dấu phẩy")
    ap.add_argument("--split", type=float, default=0.6, help="trend: tỉ lệ dữ liệu in-sample (mặc định 0.6)")
    a = ap.parse_args(argv)

    cfg, env = load_config(a.config), load_env(a.env)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    setup_logging(cfg.get("log_dir", "logs"))
    symbol = cfg["exchange"].get("symbol", "NEARUSDT")

    if a.command == "trend":
        run_trend_cli(cfg, a, symbol)
        return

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


def _fmt_row(name: str, st: dict, ok: bool | None = None) -> str:
    pf = "∞" if st["pf"] == float("inf") else f"{st['pf']:.2f}"
    flag = "" if ok is None else ("  ĐẠT" if ok else "  KHÔNG ĐẠT")
    return (f"{name:<22}{st['trades']:>6}{st['winrate']:>8.1%}{pf:>7}{st['avg_r']:>+8.2f}{st['net']:>10.0f}"
            f"{st['max_dd']:>9.0f}{st['max_loss_streak']:>6}{st['pos_months']:>8.0%}{st['avg_month']:>9.0f}"
            f"{st['worst_month']:>9.0f}{flag}")


def run_trend_cli(cfg: dict, a, default_symbol: str) -> None:
    from datetime import datetime, timezone

    from .backtest import fetch_history, load_csv
    from .report import build_report
    from .trend import CRITERIA, TrendConfig, passes, run_trend_backtest, split_trades, summarize

    tcfg = TrendConfig(**cfg.get("trend", {}))
    if a.csv:
        data = {default_symbol: load_csv(a.csv)}
    else:
        syms = (a.symbols or cfg.get("trend_symbols") or default_symbol)
        syms = syms if isinstance(syms, list) else [x.strip().upper() for x in syms.split(",") if x.strip()]
        client = BinanceFutures(BASE_URLS["live"])
        data = {}
        for s in syms:
            print(f"Tải {a.days} ngày nến 15m {s}...")
            data[s] = fetch_history(client, s, a.days)

    head = (f"{'':<22}{'Lệnh':>6}{'Win%':>8}{'PF':>7}{'TB R':>8}{'Lời/Lỗ':>10}{'MaxDD':>9}{'Thua':>6}"
            f"{'Th.lời':>8}{'TB/th':>9}{'Th.tệ':>9}")
    print(f"\nTrend Pullback 1:{tcfg.rr:g} | rủi ro {tcfg.risk_usd:g}$/lệnh | phí {tcfg.fee_rate:.2%}/chiều, "
          f"trượt giá {tcfg.slippage:.2%}\nTiêu chí ĐẠT (out-of-sample): >= {CRITERIA['trades']} lệnh (toàn bộ), "
          f"PF >= {CRITERIA['pf']}, >= {CRITERIA['pos_months']:.0%} số tháng có lời\n")
    print(head)
    all_trades, all_oos = [], []
    for sym, candles in data.items():
        if len(candles) < 2000:
            print(f"{sym}: quá ít dữ liệu ({len(candles)} nến) – bỏ qua")
            continue
        res = run_trend_backtest(candles, tcfg, sym)
        cut = candles[int(len(candles) * a.split)].open_time
        ins, oos = split_trades(res["trades"], cut)
        full = summarize(res["trades"])
        print(_fmt_row(f"{sym} in-sample", summarize(ins)))
        so = summarize(oos)
        print(_fmt_row(f"{sym} out-sample", so, passes(so, min_trades=0) and full["trades"] >= CRITERIA["trades"]))
        all_trades += res["trades"]
        all_oos += oos
    if not all_trades:
        return
    for i, t in enumerate(sorted(all_trades, key=lambda t: t["entry_time"]), 1):
        t["id"] = i
    tot, toos = summarize(all_trades), summarize(all_oos)
    print("-" * len(head))
    print(_fmt_row("TỔNG (mọi coin)", tot))
    print(_fmt_row("TỔNG out-sample", toos, passes(toos)))
    out = a.out or Path(cfg["report"].get("dir", "reports")) / f"TREND_1R{tcfg.rr:g}_{date.today()}.xlsx"
    pf = "∞" if tot["pf"] == float("inf") else f"{tot['pf']:.2f}"
    settings = (f"Trend Pullback 1:{tcfg.rr:g}, rủi ro {tcfg.risk_usd:g}$/lệnh, {', '.join(data)} | "
                f"PF {pf}, {tot['pos_months']:.0%} tháng có lời, TB {tot['avg_month']:.0f}$/tháng")
    build_report(out, sorted(all_trades, key=lambda t: t["entry_time"]), [], [],
                 {"symbol": ", ".join(data), "account": "backtest", "balance": None, "loss_streak": 0,
                  "cum_loss": 0.0, "next_stake": tcfg.risk_usd, "settings": settings})
    print(f"\nFile Excel: {out}")


if __name__ == "__main__":
    main()
