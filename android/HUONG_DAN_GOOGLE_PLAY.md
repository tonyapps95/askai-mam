# Đưa Măm lên Google Play và bật bán nhân vật

Thanh toán chỉ chạy khi app được **tải từ Google Play** (kể cả bản thử nội bộ). File APK tự cài sẽ hiện
"Mua nhân vật cần cài Măm từ Google Play". Các bước dưới đây anh làm trên máy tính, trong
[Google Play Console](https://play.google.com/console).

## 0. Chuẩn bị (một lần)

1. **Tài khoản nhà phát triển**: đăng ký Play Console, phí một lần 25 USD.
   - Tài khoản **cá nhân** tạo sau 11/2023: Google bắt buộc **thử kín (closed testing) với ít nhất 12 người trong 14 ngày** trước khi được phát hành công khai. Nên rủ 12+ bạn bè cài thử sớm.
   - Muốn nhận tiền: vào **Hồ sơ thanh toán** (Payments profile) điền thông tin ngân hàng.
2. **Khoá ký app** (đã tạo sẵn): `askai-mam-upload.jks` + mật khẩu trong `keystore.properties`.
   - ⚠️ **Cất 2 file này cẩn thận, không gửi cho ai, không đưa lên GitHub công khai.** Mất khoá thì phải nhờ Google hỗ trợ đổi khoá (mất vài ngày).
   - Khi tạo app, chọn **Play App Signing** (mặc định): Google giữ khoá phát hành, mình chỉ giữ khoá tải lên này.
3. **Chính sách quyền riêng tư** (bắt buộc): một trang web công khai giải thích Măm làm gì với dữ liệu. Em có thể soạn sẵn nội dung; anh đăng lên trang web / Google Sites / Notion công khai rồi dán link.

## 1. Tạo app và tải bản thử

1. Play Console → **Tạo ứng dụng**: tên "AskAI Măm", ngôn ngữ Tiếng Việt, Ứng dụng, Miễn phí (vẫn bán được đồ trong app).
2. **Kiểm thử → Kiểm thử nội bộ → Tạo bản phát hành** → tải file **`AskAI-Mam-play.aab`** lên.
3. Thêm email Google của anh (và người thử) vào danh sách người thử, mở link tham gia trên điện thoại, cài Măm **từ Play Store**.

## 2. Tạo sản phẩm bán (đúng mã, sai một chữ là không mua được)

Play Console → **Kiếm tiền → Sản phẩm → Sản phẩm trong ứng dụng → Tạo sản phẩm**:

| Mã sản phẩm (Product ID) | Tên hiển thị | Giá gợi ý |
|---|---|---|
| `hero_gravity` | Hắc Tinh + hiệu ứng hố đen hút cả màn hình | 19.000 ₫ |
| `hero_zap` | Lôi Cầu + hiệu ứng sét giật dây chuyền | 19.000 ₫ |
| `hero_water` | Thuỷ Cầu + hiệu ứng lốc xoáy nước | 19.000 ₫ |
| `hero_fire` | Hoả Cầu + hiệu ứng thiêu thành tro | 19.000 ₫ |
| `hero_wind` | Phong Cầu + hiệu ứng lốc gió cuốn lá | 19.000 ₫ |
| `hero_earth` | Thổ Cầu + hiệu ứng hoá đá vỡ vụn | 19.000 ₫ |
| `hero_light` | Quang Cầu + hiệu ứng tan thành ánh sáng | 19.000 ₫ |
| `hero_dark` | Ám Cầu + hiệu ứng bóng tối nuốt chửng | 19.000 ₫ |
| `pack_elements` | 🎁 Bộ Nguyên Tố: cả 8 nhân vật hiệu ứng | 79.000 ₫ |
| `pack_all` | 👑 Trọn gói: 8 nhân vật hiệu ứng + Xưởng tự tạo + nhân vật mới sau này | 129.000 ₫ |
| `studio` | 🎨 Chỉ Xưởng tự tạo (app chỉ chào bán cho ai đã có đủ 8 nhân vật hiệu ứng, để 79k + 49k ≈ trọn gói) | 49.000 ₫ |

**Bảng giá 3 bậc (từ 2.1):** lẻ 19k → Bộ Nguyên Tố 79k (mua lẻ cả 8 là 152k) → Trọn gói 129k.

Từ bản 1.5.2: Măm, Bà Tư, Ông Ba, Bé Mũm miễn phí. Không cần tạo `hero_granny`, `hero_grandpa`, `hero_chubby`, `hero_all` nữa
(nếu đã tạo thì đặt "Không hoạt động"; ai lỡ mua `hero_all` vẫn giữ Hắc Tinh).

Mỗi sản phẩm bấm **Kích hoạt**. Giá hiện trong app tự lấy từ đây (đúng tiền tệ từng nước).

## 3. Mua thử không mất tiền

Play Console → **Cài đặt → Kiểm thử giấy phép (License testing)** → thêm email Google của anh.
Tài khoản này khi mua sẽ thấy thẻ "Thẻ thử nghiệm, luôn chấp thuận" – không bị trừ tiền thật.
Thử cả: mua lẻ, mua cả bộ, "Khôi phục", và thẻ "chậm thanh toán" (để thấy thông báo "Đang chờ thanh toán").

## 4. Khai báo bắt buộc trước khi duyệt

Trong **Nội dung ứng dụng** (App content):

- **Quyền hiển thị trên ứng dụng khác** và **dịch vụ chạy nền**: Măm khai báo loại `mediaProjection` (chụp màn hình khi người dùng cho phép) và `specialUse` (bong bóng nổi). Google sẽ hỏi mô tả + **video ngắn** quay cảnh dùng Măm: quay màn hình lúc kéo Măm thả lên tin nhắn rồi hỏi AI là đủ.
- **An toàn dữ liệu** (Data safety): khai báo app gửi **ảnh/chữ người dùng chọn** sang app AI (chế độ miễn phí) hoặc Claude API (khi người dùng tự nhập key); không thu thập dữ liệu về máy chủ của mình; mua hàng qua Google Play.
- **Đối tượng**: 13+ (không nhắm tới trẻ em).
- **Phân loại nội dung**: điền bảng câu hỏi.

## 5. Hai bản build

| File | Dùng cho | Khác biệt |
|---|---|---|
| `AskAI-Mam-play.aab` | Tải lên Google Play | Không có "Chế độ chính xác" (Trợ năng) – Google chỉ duyệt Trợ năng cho app hỗ trợ người khuyết tật |
| `AskAI-Mam.apk` | Tự cài / gửi bạn bè | Có thêm Chế độ chính xác; không mua được nhân vật |

Mỗi lần cập nhật lên Play phải **tăng `versionCode`** trong `app/build.gradle.kts`.

## Việc nên làm sau

- Xác minh giao dịch trên máy chủ (chống bẻ khoá) – làm cùng lúc với gói Măm Pro, vì Pro cũng cần máy chủ.
- Thêm nhân vật theo mùa (Tết, Trung thu) để có lý do mua thêm.
