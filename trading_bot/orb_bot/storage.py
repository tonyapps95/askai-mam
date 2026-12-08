"""Lưu lệnh, phiên và số dư vào SQLite để bot khởi động lại không mất dữ liệu."""
from __future__ import annotations

import sqlite3
from pathlib import Path

TRADE_COLS = ["id", "symbol", "session_date", "side", "order_type", "status", "signal_time", "entry_time",
              "entry_price", "planned_entry", "sl", "tp", "qty", "stake", "loss_streak", "order_id",
              "exit_time", "exit_price", "exit_reason", "pnl", "fees", "note"]

SCHEMA = """
CREATE TABLE IF NOT EXISTS trades (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    symbol TEXT, session_date TEXT, side TEXT, order_type TEXT,
    status TEXT,              -- PENDING | OPEN | CLOSED | CANCELLED
    signal_time TEXT, entry_time TEXT, entry_price REAL, planned_entry REAL,
    sl REAL, tp REAL, qty REAL, stake REAL, loss_streak INTEGER, order_id INTEGER,
    exit_time TEXT, exit_price REAL, exit_reason TEXT, pnl REAL, fees REAL, note TEXT
);
CREATE TABLE IF NOT EXISTS sessions (
    symbol TEXT, session_date TEXT, orb_high REAL, orb_low REAL, result TEXT, note TEXT,
    PRIMARY KEY (symbol, session_date)
);
CREATE TABLE IF NOT EXISTS equity (day TEXT PRIMARY KEY, balance REAL);
CREATE TABLE IF NOT EXISTS kv (k TEXT PRIMARY KEY, v TEXT);
"""


class Store:
    def __init__(self, path: str | Path):
        Path(path).parent.mkdir(parents=True, exist_ok=True)
        self.db = sqlite3.connect(str(path))
        self.db.row_factory = sqlite3.Row
        self.db.executescript(SCHEMA)
        self.db.commit()

    # ---------------------------------------------------------------- trades
    def add_trade(self, **t) -> int:
        cols = [c for c in t if c in TRADE_COLS and c != "id"]
        cur = self.db.execute(f"INSERT INTO trades ({','.join(cols)}) VALUES ({','.join('?' * len(cols))})",
                              [t[c] for c in cols])
        self.db.commit()
        return cur.lastrowid

    def update_trade(self, trade_id: int, **t) -> None:
        cols = [c for c in t if c in TRADE_COLS and c != "id"]
        self.db.execute(f"UPDATE trades SET {','.join(c + '=?' for c in cols)} WHERE id=?",
                        [t[c] for c in cols] + [trade_id])
        self.db.commit()

    def active_trade(self, symbol: str) -> dict | None:
        r = self.db.execute("SELECT * FROM trades WHERE symbol=? AND status IN ('PENDING','OPEN') "
                            "ORDER BY id DESC LIMIT 1", (symbol,)).fetchone()
        return dict(r) if r else None

    def trades(self, symbol: str | None = None) -> list[dict]:
        q, a = "SELECT * FROM trades", ()
        if symbol:
            q, a = q + " WHERE symbol=?", (symbol,)
        return [dict(r) for r in self.db.execute(q + " ORDER BY id", a)]

    # ---------------------------------------------------------------- sessions
    def upsert_session(self, symbol: str, session_date: str, **kw) -> None:
        self.db.execute("INSERT OR IGNORE INTO sessions (symbol, session_date) VALUES (?, ?)", (symbol, session_date))
        if kw:
            cols = list(kw)
            self.db.execute(f"UPDATE sessions SET {','.join(c + '=?' for c in cols)} WHERE symbol=? AND session_date=?",
                            [kw[c] for c in cols] + [symbol, session_date])
        self.db.commit()

    def sessions(self, symbol: str | None = None) -> list[dict]:
        q, a = "SELECT * FROM sessions", ()
        if symbol:
            q, a = q + " WHERE symbol=?", (symbol,)
        return [dict(r) for r in self.db.execute(q + " ORDER BY session_date", a)]

    # ---------------------------------------------------------------- equity / kv
    def set_equity(self, day: str, balance: float) -> None:
        self.db.execute("INSERT OR REPLACE INTO equity VALUES (?, ?)", (day, balance))
        self.db.commit()

    def equity(self) -> list[dict]:
        return [dict(r) for r in self.db.execute("SELECT * FROM equity ORDER BY day")]

    def get(self, k: str, default: str | None = None) -> str | None:
        r = self.db.execute("SELECT v FROM kv WHERE k=?", (k,)).fetchone()
        return r["v"] if r else default

    def set(self, k: str, v: str) -> None:
        self.db.execute("INSERT OR REPLACE INTO kv VALUES (?, ?)", (k, v))
        self.db.commit()
