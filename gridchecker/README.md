# GridChecker

App Android đo tường bằng camera (mét và yard), rồi tính số miếng dán hoặc cuộn giấy cần mua. Độc lập với app Măm.

## Quét phòng
Đưa máy từ sàn lên tường: ô cam tự hiện đè lên tường, sàn, mặt bàn mà ARCore nhận ra, kích thước (cm) ghi trong từng ô, tổng mét + yard ở nhãn trắng. Một ô = một miếng dán đang chọn (miếng nhỏ thì gộp ô).
- **Chọn tường**: lấy bức tường đang ngắm làm khung, trừ cửa nếu có, rồi Lưu. Quét tiếp bức khác, cuối cùng bấm Xong.
- **Chấm góc**: tường trơn không hiện ô thì tự chấm chân tường trái, chân tường phải, rồi mép trên.

Mặt tường được dựng từ hai điểm trên sàn, nên tường trơn một màu vẫn đo được. "Đo khoảng cách" dùng cho vật bất kỳ: chấm hai điểm.
Máy không có ARCore thì dùng "Nhập tay". Muốn chắc số, đo hai lần rồi so lại, và kiểm tra với một vật đã biết kích thước.

## Cách tính (`Calc.kt`)
- **Miếng**: xếp lưới từ góc dưới bên trái, bỏ ô nằm trọn trong cửa, miếng cắt ở mép tận dụng lại phần thừa. Cộng thêm % dự phòng.
- **Cuộn**: cắt dải dọc, mỗi dải dư 10 cm để xén, xếp các dải vào ít cuộn nhất. Chưa tính khớp hoa văn giữa các dải.

## Mã nguồn (`app/src/main/java/com/askai/gridchecker/`)
- `MainActivity`: danh sách tường, loại đồ dán, kết quả, gửi cho cửa hàng.
- `MeasureActivity`: ARCore + camera; `CameraBackground` vẽ hình camera, `GridPaint.kt` dựng lưới ô cam (Kotlin thuần), `OverlayView` vẽ lên màn hình.
- `Geo.kt` (hình học, các bước đo) và `Calc.kt` (tính số lượng) là Kotlin thuần, có test.

## Build
```bash
gradle testReleaseUnitTest assembleRelease
```
APK: `app/build/outputs/apk/release/app-release.apk`, ký bằng khoá debug của máy build. Build ở máy khác thì phải gỡ bản cũ trước khi cài.
