"""Tạo báo cáo Excel (.xlsx): Tổng quan, Lệnh, Theo ngày (có biểu đồ), Phiên."""
from __future__ import annotations

from collections import OrderedDict
from datetime import datetime
from pathlib import Path

from zoneinfo import ZoneInfo

from openpyxl import Workbook
from openpyxl.chart import BarChart, LineChart, Reference
from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.utils import get_column_letter

HEAD_FILL = PatternFill("solid", fgColor="1F2937")
HEAD_FONT = Font(bold=True, color="FFFFFF")
GREEN = PatternFill("solid", fgColor="D1FAE5")
RED = PatternFill("solid", fgColor="FEE2E2")
GREY = PatternFill("solid", fgColor="F3F4F6")
THIN = Border(bottom=Side(style="thin", color="E5E7EB"))

RESULT_VN = {"TRADE": "Có lệnh", "SKIP": "Bỏ qua (vượt TP)", "NO_BREAKOUT": "Không có breakout",
             "LIMIT_CANCELLED": "Huỷ limit", "QTY_TOO_SMALL": "Khối lượng quá nhỏ", "ERROR": "Lỗi"}
REASON_VN = {"TP": "Chạm TP", "SL": "Chạm SL", "SESSION_END": "Hết session", "MANUAL": "Đóng tay"}


def _local(s: str | None, tz: ZoneInfo) -> str | None:
    """ISO UTC -> giờ địa phương dễ đọc."""
    if not s:
        return s
    return datetime.fromisoformat(s).astimezone(tz).strftime("%d/%m/%Y %H:%M")


def compute_stats(trades: list[dict]) -> dict:
    closed = [t for t in trades if t["status"] == "CLOSED" and t["pnl"] is not None]
    pnls = [t["pnl"] for t in closed]
    wins = [p for p in pnls if p >= 0]
    losses = [p for p in pnls if p < 0]
    cum = peak = mdd = 0.0
    streak = max_streak = 0
    for p in pnls:
        cum += p
        peak = max(peak, cum)
        mdd = max(mdd, peak - cum)
        streak = streak + 1 if p < 0 else 0
        max_streak = max(max_streak, streak)
    return {
        "trades": len(closed), "wins": len(wins), "losses": len(losses),
        "winrate": len(wins) / len(closed) if closed else 0.0,
        "net": sum(pnls), "gross_win": sum(wins), "gross_loss": -sum(losses),
        "profit_factor": (sum(wins) / -sum(losses)) if losses else None,
        "max_dd": mdd, "largest_loss": min(losses) if losses else 0.0,
        "largest_win": max(wins) if wins else 0.0, "max_loss_streak": max_streak,
        "fees": sum(t["fees"] or 0 for t in closed),
        "max_stake": max((t["stake"] or 0 for t in closed), default=0.0),
    }


def _header(ws, row: int, titles: list[str]) -> None:
    for i, t in enumerate(titles, 1):
        c = ws.cell(row=row, column=i, value=t)
        c.fill, c.font = HEAD_FILL, HEAD_FONT
        c.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
    ws.freeze_panes = ws.cell(row=row + 1, column=1)


def _autosize(ws, min_w: int = 8, max_w: int = 40) -> None:
    for col in ws.columns:
        w = max((len(str(c.value)) for c in col if c.value is not None), default=0)
        ws.column_dimensions[get_column_letter(col[0].column)].width = max(min_w, min(max_w, w + 2))


def build_report(path: str | Path, trades: list[dict], sessions: list[dict], equity: list[dict], meta: dict) -> Path:
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    st = compute_stats(trades)
    tz = ZoneInfo(meta.get("timezone", "Asia/Ho_Chi_Minh"))
    wb = Workbook()

    # ------------------------------------------------------------ Tổng quan
    ws = wb.active
    ws.title = "Tổng quan"
    ws["A1"] = "BÁO CÁO NY ORB BREAKOUT"
    ws["A1"].font = Font(bold=True, size=14)
    ws["A2"] = f"Tạo lúc {datetime.now().strftime('%d/%m/%Y %H:%M')}"
    rows = [("Symbol", meta.get("symbol")), ("Tài khoản", meta.get("account", "")),
            ("Số dư hiện tại (USDT)", meta.get("balance")), ("", ""),
            ("Tổng lệnh đã đóng", st["trades"]), ("Thắng", st["wins"]), ("Thua", st["losses"]),
            ("Winrate", st["winrate"]), ("Tổng lời/lỗ ròng (USDT)", st["net"]),
            ("Tổng lời", st["gross_win"]), ("Tổng lỗ", -st["gross_loss"]),
            ("Profit factor", st["profit_factor"] if st["profit_factor"] is not None else "-"),
            ("Max drawdown (USDT)", -st["max_dd"]), ("Lệnh lỗ lớn nhất", st["largest_loss"]),
            ("Lệnh lời lớn nhất", st["largest_win"]), ("Chuỗi thua dài nhất", st["max_loss_streak"]),
            ("Vốn lệnh lớn nhất đã dùng", st["max_stake"]), ("Tổng phí", st["fees"]), ("", ""),
            ("Chuỗi thua hiện tại", meta.get("loss_streak")), ("Lỗ cộng dồn hiện tại", meta.get("cum_loss")),
            ("Vốn lệnh kế tiếp (USD)", meta.get("next_stake")), ("", ""),
            ("Cài đặt", meta.get("settings", ""))]
    for i, (k, v) in enumerate(rows, 4):
        ws.cell(row=i, column=1, value=k).font = Font(bold=True)
        c = ws.cell(row=i, column=2, value=v)
        if k == "Winrate":
            c.number_format = "0.00%"
        elif isinstance(v, float):
            c.number_format = "#,##0.00"
            if k.startswith(("Tổng lời/lỗ", "Max", "Lệnh lỗ")):
                c.font = Font(bold=True, color="059669" if v >= 0 else "DC2626")
    ws.column_dimensions["A"].width = 30
    ws.column_dimensions["B"].width = 60

    # ------------------------------------------------------------ Lệnh
    ws = wb.create_sheet("Lệnh")
    titles = ["#", "Phiên", "Chiều", "Loại", "Trạng thái", f"Giờ vào ({tz.key})", "Giá vào", "SL", "TP", "Khối lượng",
              "Vốn lệnh (USD)", "Chuỗi thua trước", "Giờ ra", "Giá ra", "Lý do ra", "Lời/Lỗ (USDT)", "Phí", "Ghi chú", "Symbol"]
    _header(ws, 1, titles)
    for r, t in enumerate(trades, 2):
        vals = [t["id"], t["session_date"], "Buy" if t["side"] == "LONG" else "Sell", t["order_type"], t["status"],
                _local(t["entry_time"] or t["signal_time"], tz), t["entry_price"] or t["planned_entry"], t["sl"], t["tp"],
                t["qty"], t["stake"], t["loss_streak"], _local(t["exit_time"], tz), t["exit_price"],
                REASON_VN.get(t["exit_reason"], t["exit_reason"]), t["pnl"], t["fees"], t["note"], t.get("symbol")]
        fill = GREY if t["status"] != "CLOSED" else (GREEN if (t["pnl"] or 0) >= 0 else RED)
        for col, v in enumerate(vals, 1):
            c = ws.cell(row=r, column=col, value=v)
            c.fill, c.border = fill, THIN
            if col in (7, 8, 9, 14):
                c.number_format = "0.0000####"
            elif col == 10:
                c.number_format = "#,##0.###"
            elif col in (11, 16, 17):
                c.number_format = "#,##0.00"
    _autosize(ws)

    # ------------------------------------------------------------ Theo ngày
    ws = wb.create_sheet("Theo ngày")
    _header(ws, 1, ["Phiên", "Số lệnh", "Thắng", "Thua", "Lời/Lỗ (USDT)", "Lũy kế (USDT)", "Số dư (USDT)"])
    days: OrderedDict[str, list] = OrderedDict()
    for t in trades:
        if t["status"] == "CLOSED" and t["pnl"] is not None:
            days.setdefault(t["session_date"], []).append(t["pnl"])
    eq = {e["day"]: e["balance"] for e in equity}
    cum = 0.0
    for r, (d, ps) in enumerate(days.items(), 2):
        cum += sum(ps)
        vals = [d, len(ps), sum(p >= 0 for p in ps), sum(p < 0 for p in ps), sum(ps), cum, eq.get(d)]
        for col, v in enumerate(vals, 1):
            c = ws.cell(row=r, column=col, value=v)
            if col >= 5:
                c.number_format = "#,##0.00"
            if col == 5:
                c.fill = GREEN if v >= 0 else RED
    n = len(days)
    if n:
        lc = LineChart()
        lc.title, lc.height, lc.width = "Lời/Lỗ lũy kế", 8, 18
        lc.add_data(Reference(ws, min_col=6, min_row=1, max_row=n + 1), titles_from_data=True)
        lc.set_categories(Reference(ws, min_col=1, min_row=2, max_row=n + 1))
        ws.add_chart(lc, "I2")
        bc = BarChart()
        bc.title, bc.height, bc.width = "Lời/Lỗ theo phiên", 8, 18
        bc.add_data(Reference(ws, min_col=5, min_row=1, max_row=n + 1), titles_from_data=True)
        bc.set_categories(Reference(ws, min_col=1, min_row=2, max_row=n + 1))
        ws.add_chart(bc, "I20")
    _autosize(ws)

    # ------------------------------------------------------------ Theo tháng
    ws = wb.create_sheet("Theo tháng")
    _header(ws, 1, ["Tháng", "Số lệnh", "Thắng", "Thua", "Lời/Lỗ (USDT)", "Lũy kế (USDT)"])
    months: OrderedDict[str, list] = OrderedDict()
    for t in sorted((t for t in trades if t["status"] == "CLOSED" and t["pnl"] is not None), key=lambda t: t["exit_time"]):
        months.setdefault(datetime.fromisoformat(t["exit_time"]).astimezone(tz).strftime("%Y-%m"), []).append(t["pnl"])
    cum = 0.0
    for r, (mth, ps) in enumerate(months.items(), 2):
        cum += sum(ps)
        for col, v in enumerate([mth, len(ps), sum(p > 0 for p in ps), sum(p <= 0 for p in ps), sum(ps), cum], 1):
            c = ws.cell(row=r, column=col, value=v)
            if col >= 5:
                c.number_format = "#,##0.00"
            if col == 5:
                c.fill = GREEN if v >= 0 else RED
    if months:
        bc = BarChart()
        bc.title, bc.height, bc.width = "Lời/Lỗ theo tháng", 8, 18
        bc.add_data(Reference(ws, min_col=5, min_row=1, max_row=len(months) + 1), titles_from_data=True)
        bc.set_categories(Reference(ws, min_col=1, min_row=2, max_row=len(months) + 1))
        ws.add_chart(bc, "H2")
    _autosize(ws)

    # ------------------------------------------------------------ Phiên
    ws = wb.create_sheet("Phiên")
    _header(ws, 1, ["Phiên", "ORB High", "ORB Low", "Biên độ %", "Kết quả", "Ghi chú"])
    for r, s in enumerate(sessions, 2):
        h, l = s["orb_high"], s["orb_low"]
        vals = [s["session_date"], h, l, (h - l) / l if h and l else None,
                RESULT_VN.get(s["result"], s["result"]), s["note"]]
        for col, v in enumerate(vals, 1):
            c = ws.cell(row=r, column=col, value=v)
            if col == 4:
                c.number_format = "0.00%"
    _autosize(ws)

    wb.save(path)
    return path
