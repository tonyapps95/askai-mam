# Test AskAI Măm trên PC bằng scrcpy (chiếu điện thoại lên máy tính)

scrcpy là phần mềm miễn phí, mã nguồn mở. Nó hiện màn hình điện thoại lên PC và cho anh bấm bằng chuột, gõ bằng bàn phím. App chạy **thật trên điện thoại** nên Măm nổi, chia sẻ màn hình và mua hàng đều hoạt động như thật.

## Bước 1 – Bật gỡ lỗi USB trên điện thoại (làm 1 lần)

1. **Cài đặt → Giới thiệu điện thoại** → bấm 7 lần liên tục vào dòng **Phiên bản HyperOS**. Điện thoại báo "Bạn đã là nhà phát triển".
2. **Cài đặt → Cài đặt bổ sung → Tuỳ chọn nhà phát triển**, bật:
   - **Gỡ lỗi USB**
   - **Cài đặt qua USB**
   - **Gỡ lỗi USB (Cài đặt bảo mật)**: Xiaomi bắt buộc bật mục này thì PC mới bấm được. Máy sẽ yêu cầu đăng nhập Tài khoản Xiaomi và có SIM.

## Bước 2 – Tải scrcpy về PC (làm 1 lần)

1. Vào https://github.com/Genymobile/scrcpy/releases → ở bản mới nhất, mục **Assets**, tải file **scrcpy-win64-v….zip**.
2. Giải nén ra một thư mục, ví dụ `C:\scrcpy`.
3. Chép 3 file `.bat` em gửi vào **cùng thư mục** đó (nằm chung với `scrcpy.exe`).

## Bước 3 – Kết nối

1. Cắm cáp USB giữa điện thoại và PC. Chọn chế độ **Truyền tệp** nếu điện thoại hỏi.
2. Nhấp đúp **`1-Ket-noi-USB.bat`**.
3. Lần đầu, điện thoại hiện bảng **"Cho phép gỡ lỗi USB?"** → tick **Luôn cho phép từ máy tính này** → **OK**.
4. Màn hình điện thoại hiện lên PC. Anh dùng chuột để bấm, kéo Măm và cuộn như dùng tay.

**Không dây (tuỳ chọn):** khi đang cắm cáp, chạy **`2-Khong-day.bat`** rồi rút cáp ra. PC và điện thoại phải cùng một mạng Wi-Fi.

**Quay video** (dùng cho Google Play, App Hive…): chạy **`3-Quay-video.bat`**. Đóng cửa sổ là video `.mp4` được lưu trong thư mục scrcpy.

## Mẹo dùng hằng ngày

| Muốn làm | Cách |
|---|---|
| Cài APK mới | **Kéo file `AskAI-Mam.apk` thả vào cửa sổ scrcpy** là tự cài |
| Gửi file (ảnh…) lên điện thoại | Kéo file thả vào cửa sổ, file nằm trong thư mục Download |
| Copy chữ PC ↔ điện thoại | Ctrl+C / Ctrl+V như bình thường |
| Nút Back / Home | Chuột phải = Back, chuột giữa = Home |
| Xoay màn hình | Alt + ← / → |
| Tắt màn hình điện thoại cho đỡ tốn pin (PC vẫn thấy) | Alt + O |
| Chụp màn hình gửi em | Phím Windows + Shift + S trên PC |

## Lỗi hay gặp

- **Cửa sổ hiện nhưng bấm không ăn** (báo lỗi `INJECT_EVENTS`): anh chưa bật **Gỡ lỗi USB (Cài đặt bảo mật)** ở Bước 1.
- **"device unauthorized"**: rút cáp ra cắm lại, rồi bấm **Cho phép** trên điện thoại.
- **Không thấy thiết bị**: đổi sang cáp khác (cáp chỉ để sạc thì không truyền dữ liệu), hoặc cắm cổng USB khác.

## ⚡ Cập nhật bản mới chỉ 1 cú nhấp (không cần tải trên điện thoại)

1. Tải file `AskAI-Mam.apk` em gửi về thư mục **Downloads** trên PC.
2. Cắm cáp điện thoại (hoặc đang kết nối không dây).
3. Nhấp đúp **`4-Cai-ban-moi.bat`** → tự tìm APK mới nhất trong Downloads, cài đè (giữ nguyên dữ liệu, API key), rồi mở Măm lên.

Cách khác: **kéo file APK thả vào cửa sổ scrcpy** cũng tự cài.

> Lần đầu nếu điện thoại đang có bản cài từ Google Play (khác chữ ký), máy sẽ báo lỗi `INSTALL_FAILED_UPDATE_INCOMPATIBLE` → gỡ bản cũ 1 lần rồi chạy lại.
