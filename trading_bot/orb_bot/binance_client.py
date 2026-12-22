"""Client tối giản cho Binance USDⓈ-M Futures (Testnet / Demo Trading / thật) qua REST API."""
from __future__ import annotations

import hashlib
import hmac
import logging
import math
import time
from datetime import datetime, timezone
from urllib.parse import urlencode

import requests

from .strategy import Candle

log = logging.getLogger(__name__)


class BinanceError(Exception):
    def __init__(self, status: int, code: int | None, msg: str):
        super().__init__(f"HTTP {status} code={code}: {msg}")
        self.status, self.code, self.msg = status, code, msg


def _ms_to_dt(ms: int) -> datetime:
    return datetime.fromtimestamp(ms / 1000, tz=timezone.utc)


class BinanceFutures:
    def __init__(self, base_url: str, api_key: str = "", api_secret: str = "", recv_window: int = 5000):
        self.base = base_url.rstrip("/")
        self.key, self.secret = api_key, api_secret
        self.recv_window = recv_window
        self.s = requests.Session()
        if api_key:
            self.s.headers["X-MBX-APIKEY"] = api_key
        self.time_offset = 0

    # ------------------------------------------------------------------ low level
    def _request(self, method: str, path: str, params: dict | None = None, signed: bool = False, retries: int = 3):
        params = {k: v for k, v in (params or {}).items() if v is not None}
        for attempt in range(retries):
            p = dict(params)
            if signed:
                p["timestamp"] = int(time.time() * 1000) + self.time_offset
                p["recvWindow"] = self.recv_window
                q = urlencode(p)
                p["signature"] = hmac.new(self.secret.encode(), q.encode(), hashlib.sha256).hexdigest()
            try:
                r = self.s.request(method, self.base + path, params=p, timeout=15)
            except requests.RequestException as e:
                log.warning("Lỗi mạng %s %s: %s (thử lại %d)", method, path, e, attempt + 1)
                time.sleep(2 * (attempt + 1))
                continue
            if r.status_code in (429, 418):  # vượt giới hạn tần suất của Binance -> chờ rồi thử lại
                wait = int(r.headers.get("Retry-After") or 0) or 30 * (attempt + 1)
                log.warning("Binance %s %s -> %s (gọi quá nhanh), chờ %ss rồi thử lại", method, path, r.status_code, wait)
                time.sleep(wait)
                continue
            if r.status_code >= 500:
                log.warning("Binance %s %s -> %s, thử lại", method, path, r.status_code)
                time.sleep(2 * (attempt + 1))
                continue
            data = r.json() if r.content else {}
            if r.status_code >= 400:
                code = data.get("code") if isinstance(data, dict) else None
                if code == -1021 and attempt < retries - 1:  # lệch giờ
                    self.sync_time()
                    continue
                raise BinanceError(r.status_code, code, data.get("msg", r.text) if isinstance(data, dict) else r.text)
            return data
        raise BinanceError(0, None, f"Không kết nối được {path} sau {retries} lần")

    def sync_time(self) -> None:
        server = self._request("GET", "/fapi/v1/time")["serverTime"]
        self.time_offset = server - int(time.time() * 1000)

    # ------------------------------------------------------------------ market data
    def klines(self, symbol: str, interval: str = "15m", limit: int = 200, start_ms: int | None = None,
               end_ms: int | None = None, retries: int = 3) -> list[Candle]:
        rows = self._request("GET", "/fapi/v1/klines", {"symbol": symbol, "interval": interval, "limit": limit,
                                                         "startTime": start_ms, "endTime": end_ms}, retries=retries)
        return [Candle(_ms_to_dt(r[0]), float(r[1]), float(r[2]), float(r[3]), float(r[4]), _ms_to_dt(r[6] + 1))
                for r in rows]

    def mark_price(self, symbol: str) -> float:
        return float(self._request("GET", "/fapi/v1/premiumIndex", {"symbol": symbol})["markPrice"])

    def symbol_filters(self, symbol: str) -> dict:
        info = self._request("GET", "/fapi/v1/exchangeInfo")
        for s in info["symbols"]:
            if s["symbol"] == symbol:
                f = {x["filterType"]: x for x in s["filters"]}
                return {
                    "tick": float(f["PRICE_FILTER"]["tickSize"]),
                    "step": float(f["LOT_SIZE"]["stepSize"]),
                    "min_qty": float(f["LOT_SIZE"]["minQty"]),
                    "market_step": float(f.get("MARKET_LOT_SIZE", f["LOT_SIZE"])["stepSize"]),
                    "max_market_qty": float(f.get("MARKET_LOT_SIZE", f["LOT_SIZE"])["maxQty"]),
                    "min_notional": float(f.get("MIN_NOTIONAL", {}).get("notional", 5)),
                }
        raise ValueError(f"Không tìm thấy symbol {symbol}")

    # ------------------------------------------------------------------ account
    def is_hedge_mode(self) -> bool:
        return bool(self._request("GET", "/fapi/v1/positionSide/dual", signed=True)["dualSidePosition"])

    def set_leverage(self, symbol: str, leverage: int) -> None:
        self._request("POST", "/fapi/v1/leverage", {"symbol": symbol, "leverage": leverage}, signed=True)

    def balance(self, asset: str = "USDT") -> float:
        for b in self._request("GET", "/fapi/v2/balance", signed=True):
            if b["asset"] == asset:
                return float(b["balance"]) + float(b.get("crossUnPnl", 0))
        return 0.0

    def position_amt(self, symbol: str) -> float:
        for p in self._request("GET", "/fapi/v2/positionRisk", {"symbol": symbol}, signed=True):
            if p["symbol"] == symbol:
                return float(p["positionAmt"])
        return 0.0

    def income_since(self, symbol: str, start_ms: int) -> tuple[float, float]:
        """(pnl ròng = realized + commission + funding, phí) kể từ start_ms."""
        rows = self._request("GET", "/fapi/v1/income", {"symbol": symbol, "startTime": start_ms, "limit": 1000},
                             signed=True)
        pnl = fees = 0.0
        for r in rows:
            v = float(r["income"])
            if r["incomeType"] in ("REALIZED_PNL", "COMMISSION", "FUNDING_FEE"):
                pnl += v
            if r["incomeType"] == "COMMISSION":
                fees += -v
        return pnl, fees

    def last_trade_price(self, symbol: str, start_ms: int) -> float | None:
        rows = self._request("GET", "/fapi/v1/userTrades", {"symbol": symbol, "startTime": start_ms}, signed=True)
        return float(rows[-1]["price"]) if rows else None

    # ------------------------------------------------------------------ orders
    def new_order(self, **params) -> dict:
        params.setdefault("newOrderRespType", "RESULT")
        return self._request("POST", "/fapi/v1/order", params, signed=True)

    def get_order(self, symbol: str, order_id: int) -> dict:
        return self._request("GET", "/fapi/v1/order", {"symbol": symbol, "orderId": order_id}, signed=True)

    def cancel_order(self, symbol: str, order_id: int) -> None:
        try:
            self._request("DELETE", "/fapi/v1/order", {"symbol": symbol, "orderId": order_id}, signed=True)
        except BinanceError as e:
            log.info("Huỷ lệnh %s: %s", order_id, e)

    def cancel_all(self, symbol: str) -> None:
        for path in ("/fapi/v1/allOpenOrders", "/fapi/v1/algoOpenOrders"):
            try:
                self._request("DELETE", path, {"symbol": symbol}, signed=True)
            except BinanceError as e:
                log.debug("cancel_all %s: %s", path, e)

    def protective_order(self, symbol: str, side: str, kind: str, trigger: float) -> dict:
        """Đặt lệnh SL (STOP_MARKET) / TP (TAKE_PROFIT_MARKET) đóng toàn bộ vị thế.
        Binance đã chuyển lệnh điều kiện sang Algo Order API – thử endpoint cũ trước, lỗi thì dùng algo."""
        try:
            return self.new_order(symbol=symbol, side=side, type=kind, stopPrice=trigger, closePosition="true",
                                  workingType="MARK_PRICE")
        except BinanceError as e:
            if e.code == -2021:  # lệnh sẽ kích hoạt ngay
                raise
            log.info("Endpoint order thường từ chối %s (%s) – thử Algo Order API", kind, e)
            return self._request("POST", "/fapi/v1/algoOrder", {
                "algoType": "CONDITIONAL", "symbol": symbol, "side": side, "type": kind,
                "triggerPrice": trigger, "closePosition": "true", "workingType": "MARK_PRICE"}, signed=True)


# ---------------------------------------------------------------------- rounding helpers
def floor_step(x: float, step: float) -> float:
    n = math.floor(x / step + 1e-9)
    return round(n * step, 10)


def round_tick(x: float, tick: float) -> float:
    return round(round(x / tick) * tick, 10)


def fmt(x: float, step: float) -> str:
    decimals = max(0, -int(math.floor(math.log10(step)))) if step < 1 else 0
    return f"{x:.{decimals}f}"
