"""Gửi thông báo / file report qua Telegram và/hoặc Email (tuỳ cấu hình)."""
from __future__ import annotations

import logging
import smtplib
from email.message import EmailMessage
from pathlib import Path

import requests

log = logging.getLogger(__name__)


class Notifier:
    def __init__(self, cfg: dict, env: dict):
        self.tg_token = env.get("TELEGRAM_BOT_TOKEN", "")
        self.tg_chat = env.get("TELEGRAM_CHAT_ID", "")
        self.smtp_host = cfg.get("smtp_host", "smtp.gmail.com")
        self.smtp_port = int(cfg.get("smtp_port", 465))
        self.smtp_user = env.get("SMTP_USER", "")
        self.smtp_pass = env.get("SMTP_PASSWORD", "")
        self.email_to = env.get("EMAIL_TO", "")
        self.use_tg = bool(cfg.get("telegram", True)) and bool(self.tg_token and self.tg_chat)
        self.use_email = bool(cfg.get("email", False)) and bool(self.smtp_user and self.smtp_pass and self.email_to)
        self.trade_alerts = bool(cfg.get("trade_alerts", True))

    def message(self, text: str, trade: bool = True) -> None:
        log.info("NOTIFY: %s", text)
        if trade and not self.trade_alerts:
            return
        if self.use_tg:
            try:
                requests.post(f"https://api.telegram.org/bot{self.tg_token}/sendMessage",
                              data={"chat_id": self.tg_chat, "text": text}, timeout=15)
            except requests.RequestException as e:
                log.warning("Telegram lỗi: %s", e)

    def send_report(self, path: Path, caption: str) -> None:
        if self.use_tg:
            try:
                with open(path, "rb") as f:
                    r = requests.post(f"https://api.telegram.org/bot{self.tg_token}/sendDocument",
                                      data={"chat_id": self.tg_chat, "caption": caption},
                                      files={"document": (path.name, f)}, timeout=60)
                if not r.ok:
                    log.warning("Telegram gửi file lỗi: %s", r.text)
            except requests.RequestException as e:
                log.warning("Telegram lỗi: %s", e)
        if self.use_email:
            try:
                msg = EmailMessage()
                msg["Subject"] = caption.splitlines()[0]
                msg["From"], msg["To"] = self.smtp_user, self.email_to
                msg.set_content(caption)
                msg.add_attachment(path.read_bytes(), maintype="application",
                                   subtype="vnd.openxmlformats-officedocument.spreadsheetml.sheet", filename=path.name)
                with smtplib.SMTP_SSL(self.smtp_host, self.smtp_port, timeout=30) as s:
                    s.login(self.smtp_user, self.smtp_pass)
                    s.send_message(msg)
            except Exception as e:  # noqa: BLE001
                log.warning("Gửi email lỗi: %s", e)
        if not (self.use_tg or self.use_email):
            log.info("Chưa cấu hình Telegram/Email – report chỉ lưu tại %s", path)
