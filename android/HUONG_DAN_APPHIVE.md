# Hướng dẫn chạy Closed testing bằng App Hive – AskAI Măm

> Mục tiêu: đủ **12+ tester tham gia liên tục 14 ngày** để xin lên **Production** trên Google Play.
> App Hive: app "App Hive: Android Testing Hub" (com.codignia.apphive), web getapphive.com.

## 1. App Hive hoạt động thế nào

- App Hive gom **17 nhà phát triển thành một "Hive"**. Khi anh vào một Hive, 16 người còn lại thành tester cho app của anh, và anh làm tester cho 16 app của họ.
- **Miễn phí**, theo kiểu "test qua lại" (Earn-to-Test). Có gói trả phí Plus/Pro (test riêng 16 hoặc 20 tester), không bắt buộc.
- **Mỗi ngày** anh phải mở và test app của các thành viên khác, làm nhiệm vụ chụp màn hình. Có điểm thưởng, và **bị phạt nếu bỏ ngày**. Ước tính 15–30 phút/ngày trong 14 ngày.
- App Hive **chặn máy ảo**: anh phải test bằng điện thoại thật.
- Anh phải **thêm địa chỉ Google Group của App Hive** vào danh sách tester của track Closed testing. Địa chỉ chính xác sẽ hiện trong app khi anh thêm app của mình.

> Lưu ý: tester bỏ giữa chừng sẽ làm đứt chuỗi 14 ngày, vì vậy Hive có cơ chế phạt. Anh cũng đừng bỏ ngày nào, kẻo bị loại khỏi Hive.

## 2. Việc cần xong TRƯỚC khi vào App Hive

| # | Việc | Trạng thái |
|---|---|---|
| 1 | Khai báo Foreground service + link video YouTube | ⏳ đang làm |
| 2 | Release Closed testing (Alpha) bản mới nhất → **Send for review** → Google duyệt (1–3 ngày) | ⏳ |
| 3 | **Countries**: chọn **tất cả quốc gia** cho track Closed testing. Tester App Hive ở khắp thế giới, chỉ chọn Việt Nam thì họ không cài được | ❗ cần sửa |
| 4 | **Testers**: chọn Google Groups, thêm email nhóm của App Hive (giữ cả danh sách email của anh) | ❗ |
| 5 | **Trang Store tiếng Anh**: Play Console → Store listing → Add translation → English (en-US) | ❗ thiếu |
| 6 | **App có giao diện tiếng Anh**: tester nước ngoài phải hiểu app để test và góp ý | ❗ thiếu (em làm ở bản 2.2) |
| 7 | **Nút Góp ý / Feedback** trong app + nút 🚩 Báo cáo câu trả lời AI | ❗ thiếu (em làm ở bản 2.2) |
| 8 | Hướng dẫn test bằng tiếng Anh (mục 5 bên dưới) | ✅ có sẵn |

**Thứ tự đề nghị:** em làm bản **2.2** (tiếng Anh, Góp ý, Báo cáo) → anh tải lên Closed testing → gửi duyệt → duyệt xong mới vào App Hive.

## 3. Các bước trong App Hive

1. Cài **App Hive** từ CH Play trên điện thoại thật → đăng nhập bằng tài khoản Google.
2. Chọn **Add app / Join a Hive** → điền thông tin:
   - Tên app: **AskAI Măm**
   - Package: **com.askai.mam**
   - Link tham gia test (opt-in link): Play Console → Closed testing → Alpha → tab **Testers** → copy **"Join on the web"** (dạng `https://play.google.com/apps/testing/com.askai.mam`)
   - Link tải (dạng `https://play.google.com/store/apps/details?id=com.askai.mam`)
   - Icon, mô tả ngắn, hướng dẫn test: lấy ở mục 5
3. App Hive hiện **email Google Group** → anh vào Play Console → Closed testing → Alpha → **Testers** → **Google Groups** → dán email đó → **Save**.
4. Chờ đủ 17 người, Hive bắt đầu → **bắt đầu tính 14 ngày**.
5. **Mỗi ngày**: mở App Hive → test từng app trong danh sách (cài từ link, mở vài phút, chụp màn hình, ghi góp ý nếu có) → đánh dấu xong.
6. Theo dõi số tester ở Play Console → **Dashboard** → mục Production: *"X testers currently opted-in"* phải ≥ 12 suốt 14 ngày.

## 4. Trong 14 ngày nên làm gì (để Google duyệt Production dễ)

- **Đọc góp ý** của tester trong App Hive và trong Play Console (**Quality → Ratings and reviews → Testing feedback**).
- **Ra 1–2 bản cập nhật** sửa theo góp ý (ví dụ 2.2.1). Google thích thấy app được cải thiện trong lúc test.
- **Ghi chép lại**: ai góp ý gì, anh đã sửa gì. Lúc xin Production, Google sẽ hỏi những câu này.

## 5. Nội dung soạn sẵn cho App Hive (tiếng Anh)

**Short description**
> Drag the Măm mascot onto any image or message on your screen and ask AI about it instantly.

**Testing instructions**
> 1. Open AskAI Măm and follow the 3-step intro (allow "Display over other apps").
> 2. Turn on Măm with the switch on the home tab – a small orange mascot appears on screen.
> 3. Open any app (Messages, Chrome, Facebook…), drag Măm onto a message or picture and let go.
> 4. Tap "Start now" when Android asks to share the screen (once per session).
> 5. Măm "eats" the content and shows suggested questions – pick one to open it in ChatGPT / Gemini / Claude (free mode).
> 6. Try the characters tab: tap a character to preview its effect (fire, water, wind, earth, light, dark…).
> 7. To hide Măm, drag it onto the ✕ at the bottom, or use the notification.
> Feedback: please use the in-app "Feedback" button or reply here. Thank you! 🙏

**What to check**
> Does dragging Măm feel smooth? Did it grab the right area? Is anything confusing or not translated?

## 6. Lúc xin Production (sau 14 ngày)

Play Console → Dashboard → **Apply for production** → trả lời bảng câu hỏi (tiếng Anh):
- Cách tìm tester: *"Through App Hive, an Android developer testing community, plus friends and family."*
- Tester dùng app thế nào, góp ý gì, anh đã sửa gì (dựa vào ghi chép ở mục 4).
- App đã sẵn sàng ra sao.

Google thường trả lời trong khoảng 7 ngày. Nếu bị từ chối vì "testers chưa tương tác đủ", anh chạy thêm 14 ngày rồi nộp lại.
