"""Đọc config.yaml + file .env (API key, token – không bao giờ commit)."""
from __future__ import annotations

import os
from pathlib import Path

import yaml

from .strategy import SizingConfig, StrategyConfig

BASE_URLS = {
    "testnet": "https://testnet.binancefuture.com",
    "demo": "https://demo-fapi.binance.com",
    "live": "https://fapi.binance.com",
}


def load_env(path: str | Path = ".env") -> dict:
    env = dict(os.environ)
    p = Path(path)
    if p.exists():
        for line in p.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                env.setdefault(k.strip(), v.strip().strip('"').strip("'"))
    return env


def load_config(path: str | Path = "config.yaml") -> dict:
    with open(path, encoding="utf-8") as f:
        cfg = yaml.safe_load(f) or {}
    cfg.setdefault("exchange", {})
    cfg.setdefault("strategy", {})
    cfg.setdefault("sizing", {})
    cfg.setdefault("report", {})
    cfg.setdefault("notify", {})
    return cfg


def strategy_config(cfg: dict) -> StrategyConfig:
    return StrategyConfig(**cfg["strategy"])


def sizing_config(cfg: dict) -> SizingConfig:
    return SizingConfig(**cfg["sizing"])


def base_url(cfg: dict) -> str:
    ex = cfg["exchange"]
    return ex.get("base_url") or BASE_URLS[ex.get("network", "testnet")]
