# NY ORB Breakout Bot – chạy thử trên tài khoản ảo Binance Futures

Bot Python chạy **đúng logic** của file Pine `tradingview/NY_ORB_Breakout_RR.pine`, vào lệnh trên tài khoản **ảo** Binance Futures (Testnet hoặc Demo Trading), và **mỗi ngày gửi 1 file Excel** báo cáo qua Telegram và/hoặc Email.

## Bot làm gì

| Bước | Chi tiết |
|---|---|
| Session | 20:00 → 05:00 giờ Việt Nam (chỉnh được) |
| ORB | High/Low (tính cả râu) của 2 nến 15m đầu tiên (20:00 và 20:15) |
| Tín hiệu | Nến 15m **đóng** ngoài vùng → Buy/Sell. Cạnh nào break trước lấy cạnh đó, 1 lệnh/phiên |
| Entry | `body`: market ngay khi nến đóng · `level`: limit tại thanh H/L |
| SL / TP | SL = thanh đối diện · TP = thanh H/L ± (H − L) × RR |
| Bỏ qua | Nến breakout đóng vượt quá TP |
| Hết session | Đóng lệnh còn mở, huỷ limit chưa khớp |
| Martingale | `add` (+5$), `mult` (x2), `cover` (gỡ lỗ cộng dồn), có giới hạn chuỗi thua |
| SL/TP trên sàn | Đặt lệnh STOP_MARKET / TAKE_PROFIT_MARKET. Bot cũng tự theo dõi giá mỗi 5 giây để dự phòng |
| Report | 07:00 mỗi sáng: file Excel gồm 4 sheet: **Tổng quan, Lệnh, Theo ngày (có biểu đồ), Phiên** |

## Cài đặt (Windows)

1. Cài **Python 3.11+** từ python.org (nhớ tick *Add Python to PATH*).
2. Mở **Command Prompt** trong thư mục `trading_bot`:
   ```bat
   pip install -r requirements.txt
   copy config.example.yaml config.yaml
   copy .env.example .env
   ```
3. Mở `config.yaml` và `.env` bằng Notepad để điền (xem bên dưới).

### Lấy API key tài khoản ảo

**Cách A – Futures Testnet** (`network: testnet`)
1. Vào https://testnet.binancefuture.com, đăng nhập (tài khoản Binance / GitHub).
2. Ở dưới khung đặt lệnh chọn tab **API Key**, copy *API Key* và *Secret Key*.
3. Testnet đã có sẵn USDT ảo.

**Cách B – Demo Trading** (`network: demo`)
1. Trên binance.com bật **Demo Trading** → *API Management* → tạo API key cho Demo.

Dán vào `.env`:
```
BINANCE_API_KEY=xxxx
BINANCE_API_SECRET=yyyy
```
Tài khoản Futures phải ở **One-way Mode** (không phải Hedge Mode).

### Nhận report qua Telegram (khuyên dùng)
1. Trên Telegram nhắn **@BotFather** → `/newbot` → đặt tên → nhận **token**.
2. Nhắn cho bot vừa tạo 1 tin bất kỳ (vd. `hi`).
3. Mở `https://api.telegram.org/bot<TOKEN>/getUpdates` trên trình duyệt, tìm `"chat":{"id":123456789` → đó là **chat id**.
4. Điền vào `.env`: `TELEGRAM_BOT_TOKEN=...` và `TELEGRAM_CHAT_ID=...`

### Nhận report qua Email (Gmail)
1. Bật xác minh 2 bước cho Gmail → tạo **App password** (myaccount.google.com → Security → App passwords).
2. `.env`: `SMTP_USER=ban@gmail.com`, `SMTP_PASSWORD=<app password 16 ký tự>`, `EMAIL_TO=ban@gmail.com`
3. `config.yaml`: `notify: email: true`

## Chạy

```bat
python -m orb_bot check      :: kiểm tra kết nối, số dư, gửi tin nhắn test
python -m orb_bot run        :: chạy bot (để cửa sổ mở)
python -m orb_bot report     :: tạo + gửi report ngay lập tức
```
Hoặc nhấp đúp `start_bot.bat` (tự chạy lại nếu bot bị tắt).

⚠️ Bot chỉ chạy khi máy **bật và có mạng**. Máy tắt/ngủ lúc 20:00–05:00 là lỡ lệnh. Muốn chạy 24/7 nên thuê một VPS nhỏ (Windows hoặc Linux) rồi chạy y hệt.
- Tắt chế độ Sleep: *Settings → System → Power → Sleep: Never*.
- Tự chạy khi bật máy: bỏ shortcut của `start_bot.bat` vào thư mục `shell:startup`.

## Backtest bằng chính code của bot

```bat
python -m orb_bot backtest --days 90          :: lấy 90 ngày nến 15m từ Binance (không cần API key)
python -m orb_bot backtest --csv near_15m.csv :: hoặc file CSV export từ TradingView (time,open,high,low,close)
```
Kết quả là file Excel cùng định dạng report trong thư mục `reports/`. Dùng để so với Strategy Tester của TradingView.

## Dữ liệu
- `data/bot.db` – toàn bộ lệnh, phiên, số dư (bot tắt/mở lại vẫn nhớ chuỗi thua martingale).
- `reports/` – các file Excel. `logs/bot.log` – nhật ký chi tiết.

## Lưu ý
- Giá trên **Testnet khác giá sàn thật** (thanh khoản mỏng, có lúc giật). Kết quả sẽ không khớp 100% với TradingView. Demo Trading thường sát giá thật hơn.
- Bot vào lệnh tại giá đóng nến 15m. Giá khớp thực tế có thể lệch vài tick (slippage).
- TradingView đóng lệnh "hết session" ở cuối nến 05:00. Bot đóng đúng lúc 05:00.
- **Không** đổi `network: live` khi chưa test kỹ. Martingale có thể làm cháy tài khoản thật.

---

# Trend Pullback 1:3 (chiến lược theo xu hướng)

Pine: `tradingview/Trend_Pullback_1R3.pine` · Python: `orb_bot/trend.py` – **cùng một bộ luật**.

| | Luật |
|---|---|
| Xu hướng | Khung 1H (chỉ nến đã đóng): Buy khi EMA50 > EMA200 và giá > EMA200; Sell ngược lại |
| Nhịp hồi | Trong 3 nến 15m gần nhất có nến chạm EMA20 |
| Kích hoạt | Buy: nến xanh đóng trên high nến trước và trên EMA20 · Sell ngược lại |
| SL | Đáy (đỉnh) thấp (cao) nhất 10 nến gần nhất ∓ 0.1 ATR. Bỏ lệnh nếu SL < 0.5 ATR hoặc > 3 ATR |
| TP | **3R** |
| Vốn | Rủi ro **cố định** mỗi lệnh (mặc định 20$), tối đa 3 lệnh/ngày/coin, **không martingale** |

## Kiểm tra trước khi tin

```bat
python -m orb_bot trend --days 1095
python -m orb_bot trend --days 1095 --symbols BTCUSDT,ETHUSDT,SOLUSDT
```
- Lấy 3 năm nến 15m (không cần API key) cho các coin trong `trend_symbols`.
- 60% thời gian đầu là **in-sample**, 40% sau là **out-of-sample** (dữ liệu "chưa nhìn thấy").
- In ra bảng: số lệnh, winrate, profit factor, lời/lỗ, max drawdown, chuỗi thua dài nhất, % tháng có lời, trung bình/tháng, tháng tệ nhất.
- **ĐẠT** khi out-of-sample có PF ≥ 1.3 và ≥ 60% số tháng có lời (và ≥ 150 lệnh tổng).
- File Excel có thêm sheet **Theo tháng** để xem từng tháng lời/lỗ bao nhiêu.

Đã kiểm tra: trên dữ liệu giá **ngẫu nhiên**, chiến lược ra winrate ~25% và PF ~0.85, đúng như kỳ vọng khi không có lợi thế (phí ăn mất phần còn lại). Tức là backtest **không nhìn trước tương lai**. Lời hay lỗ trên dữ liệu thật hoàn toàn phụ thuộc vào việc thị trường có xu hướng hay không.

**Để trung bình 100$/tháng:** nếu backtest cho trung bình X$/tháng với rủi ro 20$/lệnh, thì rủi ro cần ≈ 20 × 100 / X. Ví dụ X = 50 → rủi ro 40$/lệnh. Nhớ nhìn **tháng tệ nhất** và **max drawdown** khi nhân rủi ro lên.
