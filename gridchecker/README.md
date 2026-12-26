# GridChecker

App Android đo tường bằng camera (mét và yard), rồi tính số miếng dán hoặc cuộn giấy cần mua. Độc lập với app Măm.

## Quét phòng
Đưa máy từ sàn lên tường: ô cam tự hiện đè lên tường, sàn, mặt bàn mà ARCore nhận ra, kích thước (cm) ghi trong từng ô, tổng mét + yard ở nhãn trắng. Một ô = một miếng dán đang chọn (miếng nhỏ thì gộp ô).
- **Chọn tường**: lấy bức tường đang ngắm làm khung, trừ cửa nếu có, rồi Lưu. Quét tiếp bức khác, cuối cùng bấm Xong.
- **Chấm góc**: tường trơn không hiện ô thì tự chấm chân tường trái, chân tường phải, rồi mép trên.

Mặt tường được dựng từ hai điểm trên sàn, nên tường trơn một màu vẫn đo được. Sai số thì chạm vào tường ở màn hình chính để sửa số.

## Máy không có ARCore
App tự chuyển sang `SensorActivity`: camera + cảm biến xoay. Độ cao máy (hỏi chiều cao người đo một lần) và góc nghiêng cho ra điểm đang ngắm trên sàn.
- Phải đứng yên một chỗ, máy ngang mắt, chỉ xoay người. Ô cam có sẵn trên sàn; tường thì chấm góc (Kẻ tường).
- **Chỉnh chuẩn** (lần đầu app tự hỏi, sau đó là nút Chỉnh lại): chấm hai đầu một vật trên sàn đã biết độ dài, tốt nhất dài trên 1 m và gần chân tường. `Calibration.solve` tìm độ cao máy và độ lệch nghiêng của camera.
- Mỗi lần chấm, `Steady` lấy trung bình khoảng 0,7 giây giữ yên máy; rung quá thì báo chấm lại.
- `AccuracyTest` mô phỏng sai số trước và sau khi có hai bước trên.

## Cách tính (`Calc.kt`)
- **Miếng**: xếp lưới từ góc dưới bên trái, bỏ ô nằm trọn trong cửa, miếng cắt ở mép tận dụng lại phần thừa. Cộng thêm % dự phòng.
- **Cuộn**: cắt dải dọc, mỗi dải dư 10 cm để xén, xếp các dải vào ít cuộn nhất. Chưa tính khớp hoa văn giữa các dải.

## Mã nguồn (`app/src/main/java/com/askai/gridchecker/`)
- `MainActivity`: danh sách tường, loại đồ dán, kết quả, gửi cho cửa hàng.
- `MeasureActivity`: ARCore + camera; `CameraBackground` vẽ hình camera, `GridPaint.kt` dựng lưới ô cam (Kotlin thuần), `OverlayView` vẽ lên màn hình.
- `SensorActivity`: đo bằng cảm biến xoay. `Hud`: bảng hướng dẫn và nút, dùng chung hai màn đo.
- `Geo.kt` (hình học, các bước đo) và `Calc.kt` (tính số lượng) là Kotlin thuần, có test.

## Build
```bash
gradle testReleaseUnitTest assembleRelease
```
APK: `app/build/outputs/apk/release/app-release.apk`, ký bằng khoá debug của máy build. Build ở máy khác thì phải gỡ bản cũ trước khi cài.
