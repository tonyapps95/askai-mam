# Ký ức dự án AskAI Măm 🧠

> **Tên mới (29/12/2026, anh chốt): "Glimmo – Your Screen Companion"** (tên dưới icon: Glimmo; linh vật vẫn là Măm; tên gói giữ `com.askai.mam`).
> **Tên linh vật** (từ bản 39 mặc định là **Glimmo**, anh chốt 31/12; người dùng tự đổi được): prefs `mascot_name`, `L.mascot`, `L.DEFAULT_NAME = "Glimmo"`. Chữ trong code vẫn viết "Măm"; `tr()` tự thay mọi chữ "Măm" bằng tên linh vật (trừ tiếng nhai "Măm măm"). Đổi tên: chạm lời chào ở trang chủ (`renameDialog`) hoặc Nhân vật → Hình → Tên của bé; xong khởi động lại app (`MainActivity.reopen`). `strings.xml` (nhãn "Hỏi Glimmo") cố định tên Glimmo.
> **Bản 43 (2.3.0) – 📝 Chỉ gửi chữ** (`Prefs.textOnly`, công tắc trong Hỏi AI → Cách hỏi AI): ảnh Măm chụp được đọc chữ bằng ML Kit (`Ocr.kt`, chạy trên máy) rồi nuốt dạng `Eaten.Text` (`MamCore.swallowCapture`); không thấy chữ thì giữ ảnh. "📷 Lấy dạng ảnh" đặt `forceImageOnce`. Bảng hỏi có nút "📝 Chỉ lấy chữ" khi món cuối là ảnh (`onTextFromImage`). Bản `play` dùng `play-services-mlkit-text-recognition` (AAB ~9 MB), bản `full` gói sẵn mô hình `com.google.mlkit:text-recognition`. Bản 42: bảng hỏi thu gọn khi gõ (`PanelView.setTyping`), chạm món = xem to (`showPreview`).
> **Bản 38 (2.2.5)**: R8 bật cho release (`proguard-rules.pro`); thư viện Claude chỉ ở flavor `full` (`src/full/.../ClaudeClient.kt`, bản `play` có lớp rỗng cùng tên) → AAB CH Play ~8 MB, làm rối 91% mã. Tràn viền mọi bản Android qua `Bars.edge` (bỏ statusBarColor/navigationBarColor/systemUiVisibility). Bỏ khoá màn hình dọc trong manifest.

> File này là "bộ nhớ" của dự án. Mở một phiên Claude mới (Claude Code, hoặc dán file này vào chat)
> trong thư mục dự án là Claude đọc được ngay và làm tiếp như chưa từng ngắt quãng.
> Lịch sử trò chuyện đầy đủ nằm trong `LICH_SU_CHAT.md`.

## Người làm cùng

- Chủ dự án: anh (người Việt, xưng "anh", gọi Claude là "em"). Anh đặt tên cho Claude là **Emily Krishna**.
- Trả lời bằng tiếng Việt, gọn, thân thiện. Gửi APK sau mỗi lần sửa, kèm ảnh minh hoạ khi được. Hiện anh chỉ cần **APK để tự cài**; tài liệu, AAB, hồ sơ Play cứ giữ, khi nào anh hỏi mới đưa.
- Anh test trên điện thoại thật (có dùng Facebook, Zalo; Android, có thể là Xiaomi).

## Ý tưởng

Kéo linh vật **Măm** thả lên hình hoặc chữ trong app bất kỳ (Zalo, Facebook…) → Măm "ăn" nội dung đó
→ gợi ý câu hỏi → hỏi AI. Không cần tải ảnh về.

- **Miễn phí** (mặc định): chia sẻ sang app ChatGPT / Gemini / Claude, câu hỏi điền sẵn và copy sẵn.
- **Claude API**: Claude gợi ý câu hỏi và trả lời ngay trên bong bóng (stream).

## Hành trình (các bản)

| Bản | Nội dung chính |
|---|---|
| ≤ 0.8 | Măm nổi trên màn hình (Trợ năng), kéo thả ăn hình/chữ, bảng hỏi, chế độ miễn phí + API, đổi hình Măm (vd ảnh mèo cưng), giao diện dễ thương |
| 0.8.1 | Sửa bong bóng bị biến mất |
| 0.9 | **Câu hỏi tự đặt** ⭐ (vd "Điều này có thật không? Xác minh giùm tôi"), "Bối cảnh về bạn"; **Tính cách Măm**: Dễ thương / Chiến thần combat (giận dữ, đỏ mặt, hỏi có muốn soạn văn combat lại không) / Thám tử / Gia sư |
| 0.10 | Ăn nhiều món một lúc: giữ yên Măm ~0.9s trên món để ăn liên hoàn, khay gom món, ✕ bỏ món, "＋ Gom thêm món" |
| 1.0 | **Bỏ bắt buộc Trợ năng**: chỉ cần quyền "Hiển thị trên ứng dụng khác" + xác nhận chia sẻ màn hình 1 lần/phiên. Thêm "Hỏi Măm" khi bôi đen chữ và khi Chia sẻ (không cần quyền). Trợ năng thành tuỳ chọn "🎯 Chế độ chính xác" |
| 1.2 | **Bán nhân vật qua Google Play Billing** (thư viện billing-ktx 8.0.0, `Store.kt`): Măm miễn phí, 4 nhân vật còn lại mua lẻ (`hero_granny`, `hero_grandpa`, `hero_chubby`, `hero_gravity`) hoặc cả bộ (`hero_all`); xem thử miễn phí trong app; khôi phục giao dịch; tự khoá khi hoàn tiền. Thêm 2 bản build: `play` (AAB, không Trợ năng, ký upload key) và `full` (APK tự cài, có Trợ năng, ký khoá debug cũ). Hướng dẫn lên Play: `HUONG_DAN_GOOGLE_PLAY.md` |
| 1.4 | **Giao diện gọn**: màn chính chia 3 thẻ dưới đáy (🏠 Măm: trạng thái, chỉ hiện bước chưa xong, 4 ô lối tắt, mẹo; 🦸 Nhân vật: lưới 3 cột 5 nhân vật + Xưởng, Hình của Măm; 💬 Hỏi AI: cách hỏi, tính cách, câu hỏi của bạn, chế độ chính xác) |
| 1.4.1 | **Kéo Măm vào nút ✕ dưới đáy để ẩn nhanh** (như bong bóng Messenger): `HighlightView.showDismiss`, `MamCore.hideByDismiss`; gọi lại bằng "Hiện Măm" ở thông báo / ô cài đặt nhanh / trong app |
| 1.4.2 | **Cài đặt gập/mở**: thẻ Hỏi AI (Cách hỏi AI, Tính cách, Câu hỏi của bạn, Chế độ chính xác) và "Hình của Măm" thành dòng tóm tắt, chạm mở, mỗi trang mở 1 mục (`fold()`, `toggleFold`, `refreshFolds`); ô lối tắt trang chủ mở thẳng mục tương ứng; khung chào + mẹo nhỏ gọn hơn |
| 1.4.3 | **Bỏ lặp**: trang chủ bỏ 4 ô lối tắt (Nhân vật/Tính cách/Hỏi AI/Câu hỏi – đã có thẻ riêng), chỉ còn chào + bước chưa xong + mẹo; Tính cách bỏ danh sách "Ăn xong Măm sẽ hỏi"; mẹo "giữ 1 giây" (đã có ở thẻ nhân vật) đổi thành mẹo kéo vào ✕ |
| 1.5 | **Hướng dẫn lần đầu** (`OnboardingActivity`, cờ prefs `onboard_done`): 3 bước chào → cho phép hiện trên app khác (kèm xin quyền thông báo Android 13+, `POST_NOTIFICATIONS`) → kéo thử Măm ăn một bài mẫu ngay trong app (dùng `Demo.gather`), hiện các câu hỏi mẫu, pháo giấy; có "Bỏ qua"; Măm nổi tạm ẩn khi đang xem; dịch vụ nổi chỉ bật khi xong. Xem lại từ thẻ 🎓 cuối hàng Mẹo hay |
| 1.5.1 | **Câu lệnh gửi AI chi tiết**: `Persona.brief()` dựng câu lệnh theo khung MỤC ĐÍCH → GIỌNG VĂN → CÁCH LÀM → TRÌNH BÀY → GIỚI HẠN; viết lại mọi câu của các tính cách; thêm 🎩 **Đáp trả kiểu quý tộc Anh** (`Persona.BRITISH`, trong Chiến thần combat + gợi ý thêm nhanh); câu gợi ý ngắn theo loại món map sang câu chi tiết (`Persona.DETAIL`); `AiApps.buildPrompt` đóng khung nội dung trong """ và ghi rõ là tư liệu. Desktop 1.2.0 dùng cùng bộ câu lệnh (thêm 🎩 và 🔥) |
| 1.3 | **Xưởng tự tạo nhân vật** (`StudioActivity`, `Studio.kt`): tự đặt tên, biểu tượng, cách gom (đớp/vợt/lưới/ôm/hố đen), thân vẽ 8 màu hoặc ảnh riêng (người thân, thú cưng – dùng chung trình tách nền của Hình Măm), mũ/tóc (vương miện, nón lá, mũ phù thuỷ, tóc búi, bím tóc), phụ kiện mặt (kính, kính râm, râu, mắt sáng), mắt (tròn, cười, sao, tim), 3 câu thoại; nút Ngẫu nhiên; xem thử miễn phí, dùng cần mua gói `studio` (49.000 ₫). Trang phục tách thành từng món (`Hero.Look`), nhân vật có sẵn cũng ghép từ các món này |
| 1.1 | **Nhân vật & cách gom** (bước 1 của kế hoạch kiếm tiền): Bà Tư cầm vợt (vợt nhanh), Ông Ba quăng lưới (vẽ vòng), Bé Mũm (ôm cả cụm), Hắc Tinh (hố đen hút cả màn hình, nhân vật gốc – không dùng nhân vật có bản quyền như Pain/Naruto), âm thanh tự tổng hợp |
| 1.5.2–1.5.3 | **Giá mới, gọn**: mọi nhân vật miễn phí trừ Hắc Tinh (`hero_gravity` 19.000 ₫); Xưởng trọn gói kể cả câu thoại (`studio` 49.000 ₫); bỏ nút "Mua cả bộ" (`hero_all` cũ vẫn mở Hắc Tinh). `Store.isPaid`. **Sửa lỗi Xưởng**: ảnh của nhân vật tự tạo lưu ngăn riêng (`StudioPhoto`, `PhotoSlot` trong `Avatar.kt`, `EXTRA_STUDIO` cho `AvatarActivity`), không còn đổi theo "Hình của Măm" và các nhân vật khác |
| 1.6 | **⚡ Lôi Cầu** (`Hero.ZAP`, `Style.ZAP`, `hero_zap` 19.000 ₫): nhân vật điện tự sáng tạo (không dùng Pikachu – có bản quyền), thân màu "storm", mũ mây giông `cloud`, tia điện lách tách (`Costume.sparks`). Kỹ năng **sét giật dây chuyền**: thả lên 1 món → `MamCore.zapChain` dò thêm món kề trên/dưới (tối đa 5) → `HighlightView.zap` (sét gấp khúc nhảy từ món gần nhất, điện quanh mép, kéo cả chuỗi về miệng; theo tỉ lệ hoạt ảnh của máy) + `Sfx.Kind.ZAP`. `eatenBounds` chuyển ra ngoài DragHandler. Xưởng có thêm cách gom ⚡ Sét và mũ ⛈️ Mây giông |
| 1.7 | **Sét vàng xen trắng loá** (boltEdge cam đậm + glow vàng + lõi đổi vàng/trắng theo nhịp). **🌊 Thuỷ Cầu** (`Hero.WATER`, `Style.WATER`, `hero_water` 19.000 ₫, thân `ocean`, mũ giọt nước `droplet`, bong bóng `Costume.bubbles`): thả ở đâu thì nước dâng từ đáy màn hình lên tới đó (`MamCore.waterTarget`), cuốn trôi cả vùng bên dưới (hợp lấy loạt tin nhắn mới nhất) → `HighlightView.drawWater` (mặt nước gợn sóng, bọt trắng, bong bóng, khối nước xoáy thành dòng chảy vào miệng, bọt bắn) + `Sfx.Kind.WATER`. **Kế hoạch nguyên tố (anh chốt)**: đủ 5 nguyên tố cơ bản + Ánh sáng + Bóng tối, đặt tên bộ "… Cầu": Lôi (sét, xong), Thuỷ (nước, xong), còn Hoả, Phong, Thổ, Quang (ánh sáng), Ám (bóng tối; Hắc Tinh là hố đen) |
| 1.7.1 | **Thuỷ Cầu đổi sang lốc xoáy nước** (anh yêu cầu): `drawWater` = nước loang phủ vùng + gợn sóng tròn, cột phễu nước (gradient, vệt xoáy trắng, vành miệng phễu, mắt lốc, giọt văng), chữ/hình vỡ thành mảnh (`makeShards(tâm vùng)`) bị cuốn xoắn ốc vào lốc, rồi cả cột lốc chạy về miệng + bọt "tõm"; âm thanh nước cuộn vòng |
| 1.8 | **🔥 Hoả Cầu** (`Hero.FIRE`, `Style.FIRE`, `hero_fire` 19.000 ₫, thân `fire`, mũ tóc lửa `flame`, đốm lửa `Costume.embers`, quầng nóng). Cách gom như Măm (thả/giữ ~1s để đốt liên hoàn). Hiệu ứng `HighlightView.drawFire`: lửa bén từ đáy món lên (lưỡi lửa 3 lớp đỏ-cam-vàng, mép cháy sém), phần đã cháy phủ màu nền lấy từ góc ảnh; `makeAsh` tạo đốm lửa, vảy tro (màu lấy từ chữ: chữ đen thành vảy than), khói mềm bay lên rồi bị hút xoáy vào miệng; `Sfx.Kind.FIRE` (phừng, lách tách, hít). Còn lại: Phong, Thổ, Quang, Ám |
| 1.9 | **🌪️ Phong Cầu** (`Hero.WIND`, `Style.WIND`, `hero_wind` 19.000 ₫, thân `breeze`, mầm 2 lá `leaf`, vệt gió + lá bay vòng `Costume.breeze`): thả ở đâu thì gió cuốn từ đầu màn hình xuống tới đó (`MamCore.windTarget`, hợp lấy loạt tin cũ phía trên). Hiệu ứng `HighlightView.drawWind`: vệt gió trắng quét ngang, lá xanh-vàng-cam bay (`makeLeaves`), chữ rung rồi phủ sương; lốc xoáy xám trắng thành hình, **đôi mắt vàng sáng rực** mở ra trong lốc (chớp một cái), chữ vỡ mảnh và lá bị hút xoắn vào lốc, lốc chạy về miệng; `Sfx.Kind.WIND`. **Gói Xưởng tăng lên 99.000 ₫.** Còn lại: Thổ, Quang, Ám |
| 2.0 | **Đủ 7 nguyên tố + Hắc Tinh.** 🪨 **Thổ Cầu** (`Style.EARTH`, `hero_earth`, thân `earth`, mũ `rocks`, sỏi bay vòng `Costume.pebbles`): `drawEarth` đất rung, vết nứt zigzag từ mép dưới, món hoá đá từ dưới lên (`stonePaint` ColorMatrix), vỡ thành tảng đa giác (`makeRocks`) bắn lên rơi xuống nền rồi lăn về miệng. ☀️ **Quang Cầu** (`Style.LIGHT`, `hero_light`, thân `light`, mũ `halo`, quầng + tia sáng sau lưng, sao `twinkles`): `drawLight` cột sáng chiếu xuống, tia sáng xoay, món rực lên rồi tan từ trên xuống thành hạt sáng (`makeMotes`, màu pha từ món) bay vòng cung vào miệng, chớp sáng. 🌑 **Ám Cầu** (`Style.DARK`, `hero_dark`, thân `shadow`, mũ trăng khuyết `moon`, khói tím `wisps`): `drawDark` vũng bóng tối loang, xúc tu thuôn (`makeTendrils`, vẽ đa giác) quấn lên, mực bóng tối loang từ mép vào, món chìm xuống vũng (gợn tím), vũng hoá dải khói tím bay vào miệng. Cả 3 gom từng món như Hoả Cầu (giữ ~1s để liên hoàn), `bgFill` phủ màu nền (pixel góc ảnh) lên chỗ cũ. `Sfx.Kind.EARTH/LIGHT/DARK` |
| 2.1 | **Bảng giá 3 bậc**: lẻ 19k/nhân vật hiệu ứng → `pack_elements` Bộ Nguyên Tố 79k (cả 8) → `pack_all` Trọn gói 129k (8 nhân vật + Xưởng + nhân vật mới sau này). `studio` hạ còn 49k và chỉ chào bán cho ai đã đủ 8 nhân vật (`Store.studioProduct`). `Store.owns` hiểu cả 2 gói; `ownsAllEffects`, `ownsEverything`. Thẻ nhân vật thêm nút "Cả Bộ Nguyên Tố" cạnh nút mua lẻ + khung "💎 Mua theo gói"; Xưởng bán Trọn gói |
| 2.1.1 | **targetSdk/compileSdk 36** (Google Play bắt buộc API 36). `android:enableOnBackInvokedCallback="false"` để `onBackPressed` (MainActivity, OnboardingActivity) vẫn chạy trên Android 16 |
| 2.2 | **Đa ngôn ngữ (Tiếng Việt + English)**: chữ trong code vẫn viết tiếng Việt, bọc bằng `tr("…")` / `trf("… {0}", x)` (`L.kt`); bản tiếng Anh tra trong `En.kt` (map theo câu gốc). `L.lang` chọn lúc mở app (`MamApp`): Tự động theo máy (vi → Việt, còn lại → English) hoặc chọn tay ở thẻ Hỏi AI → 🌐 Ngôn ngữ (lưu prefs `lang`, khởi động lại app). Câu lệnh gửi AI (Persona, ClaudeClient) cũng có bản tiếng Anh. Tài nguyên Android: `values` = English, `values-vi` = Việt. **Thêm chữ mới: bọc `tr()` và thêm dòng vào `En.kt`.** Thêm 💌 Góp ý (thẻ Hỏi AI) và 🚩 Báo cáo câu trả lời AI (bảng hỏi, chế độ API) qua `Feedback.kt`: gửi email nếu đặt `FEEDBACK_EMAIL` trong build.gradle, không thì mở trang CH Play |
| 2.2.1 | **Phần mua bán nhẹ nhàng hơn** (anh yêu cầu: không phô trương chuyện tiền): ô nhân vật chỉ còn 🔒 (bỏ giá, bỏ "Miễn phí/Đã mua"); thẻ nhân vật chưa mua chỉ còn 1 nút viền "Mở khoá · 19.000 ₫" (bỏ nút cả bộ 79k và câu quảng cáo); bỏ khung "💎 Mua theo gói", thay bằng link nhỏ "Gói nhân vật ›" cuối thẻ mở hộp thoại `showPacks()` (Bộ Nguyên Tố, Trọn gói/Xưởng, Khôi phục); chân thẻ "Không quảng cáo, không thuê bao."; Xưởng: nút chính là "Lưu bản nháp", nút mở khoá dạng viền, chữ ngắn gọn |
| 1.0.1 | Sửa: bài Facebook (chữ trên nền trơn) chỉ ăn được từng chữ → giờ ăn **cả bài**, nhãn "Cả bài", không lan qua dải phân cách giữa 2 bài |

## Báo bản mới cho người dùng (từ bản 37, `Updates.kt` + `PlayUpdate.kt` theo flavor)
- Bản `play`: thư viện `com.google.android.play:app-update` (In-app updates, kiểu linh hoạt). Măm đang trực mà CH Play có bản mới → thông báo "Măm có bản mới 🎉" (mỗi bản 1 lần). Mở app → màn tải của Google Play (từ chối thì 3 ngày sau hỏi lại), tải xong → hộp "Khởi động lại".
- Bản `full` (APK tự cài): `PlayUpdate` rỗng, không tự kiểm tra.
- Mọi bản: mở app lần đầu sau khi cập nhật → hộp "Có gì mới". **Mỗi lần ra bản: thêm 1 mục vào `Updates.NOTES` (chữ Việt) + bản tiếng Anh vào `En.kt`.**

## Kiến trúc (app/src/main/java/com/askai/mam/)

- `MamCore` – toàn bộ logic Măm: kéo thả, dwell ăn liên hoàn, bảng hỏi, tính cách. Chạy trên 1 trong 2 host (`MamHost`):
  - `MamOverlayService` (mặc định) – foreground service, `TYPE_APPLICATION_OVERLAY`; ảnh màn hình qua MediaProjection (`ScreenGrabber`, `CaptureConsentActivity`); đoán vùng bằng `RegionFinder`.
  - `MamService` (chế độ chính xác) – AccessibilityService, `TargetFinder` đọc cây giao diện, `takeScreenshot()`.
- `RegionFinder` – trên ảnh thu nhỏ 4×: (1) khối cùng màu quanh điểm (bong bóng chat) → (2) mảng nổi to/nhiều màu (ảnh, avatar) → (3) gom chữ: 3.5dp thành đoạn; đoạn là chữ trên nền trơn (tỉ lệ phủ < 0.43) và rộng ≥ 60% màn hình thì gom tiếp 6×16dp thành cả bài (tối đa 85% màn hình); dải ngang hết bề ngang = ranh giới; khối lộn xộn giới hạn 20%; cuối cùng lùi về từng dòng 1.5dp rồi vùng vuông 300dp.
- Khi kéo: chụp ảnh "sạch" (vá chỗ Măm bằng khung hình khác) để vùng cắt không dính Măm.
- `AskActivity` – "Hỏi Măm" từ bôi đen chữ (PROCESS_TEXT) / Chia sẻ (SEND, SEND_MULTIPLE ≤ 5 ảnh).
- `Hero.kt` (nhân vật + Style gom + `Look` trang phục ghép món + bảng màu thân), `Studio.kt` + `StudioActivity` (nhân vật tự tạo, id `custom`, lưu JSON trong prefs; `Hero.resolve(ctx,id)` hiểu cả nhân vật này), `Demo.kt` (xem thử cách gom trong app), `Costume.kt` (vẽ trang phục theo Look), `Sfx.kt` (âm thanh tổng hợp bằng AudioTrack). Cách gom xử lý trong `MamCore.DragHandler` (netTrack cho lưới, dwell nhanh cho vợt, findWide cho ôm, Target cả màn hình cho Hắc Tinh); hoạt ảnh trong `HighlightView` (drawNetHaul, drawHug, drawGravity).
- `Persona.kt` – tính cách + `MyAsks` (câu hỏi tự đặt, bối cảnh). `PanelView` – bảng hỏi. `MamView` – vẽ Măm và biểu cảm. `HighlightView` – khung cam, chữ bay, thanh giữ-để-ăn, khay.
- `AiApps` – chia sẻ sang app AI. `ClaudeClient` – SDK `com.anthropic:anthropic-java`; gợi ý bằng Haiku, trả lời bằng model đã chọn.
- `MainActivity` – màn hình cài đặt: các bước, cách hỏi AI, tính cách, câu hỏi của bạn, chế độ chính xác.

## Build & thử

- Kotlin, giao diện viết bằng code (không XML layout). minSdk 30, target 35, AGP 8.13.2, Kotlin 2.2.21.
- Build APK tự cài: `gradle assembleFullRelease` → `app/build/outputs/apk/full/release/app-full-release.apk` → copy thành `AskAI-Mam.apk`.
- Build cho Google Play: `gradle bundlePlayRelease` → `app/build/outputs/bundle/playRelease/app-play-release.aab` → copy thành `AskAI-Mam-play.aab`. Ký bằng `askai-mam-upload.jks` + `keystore.properties` (BÍ MẬT, không đưa vào zip mã nguồn / GitHub; anh giữ bản riêng).
- Tăng `versionCode`/`versionName` trong `app/build.gradle.kts` mỗi bản (hiện: 34 / 2.2.1).
- Thử `RegionFinder` nhanh không cần điện thoại: bọc lớp `Bitmap`/`Rect` giả trên JVM rồi chạy với ảnh chụp màn hình anh gửi.

## Kế hoạch kiếm tiền (đã chốt với anh)

> **Cập nhật 24/12/2026 (anh chốt):**
> - **Đang test kín**: tạm thời MIỄN PHÍ 100% (`Store.FREE_FOR_TESTING = true`): mọi nhân vật hiệu ứng + Xưởng đều mở, ẩn link "Gói nhân vật". Hết đợt test thì đổi về `false`.
> - **Sau này chỉ tính phí 3 thứ**: (1) hiệu ứng (nhân vật nguyên tố/Hắc Tinh, Xưởng), (2) ⭐ câu hỏi tự đặt, (3) AI trả lời ngay trên bảng (Claude API). Còn lại miễn phí, kể cả tính cách và **ảnh thú cưng làm hình Măm** (luôn miễn phí).
> - **Bản CH Play không có ô nhập Claude API key** (`BuildConfig.HAS_API = false` ở flavor `play`; `Prefs.useApi` luôn false). Chỉ bản tự cài `full` (anh test) còn chế độ Claude API.

1. Nhân vật + cách gom riêng (xong ở 1.1).
2. Google Play Billing (từ 1.5.2): bán nhân vật hiệu ứng: Hắc Tinh `hero_gravity` 19k, Lôi Cầu `hero_zap` 19k (từ 1.6), Thuỷ Cầu `hero_water` 19k (từ 1.7), Hoả Cầu `hero_fire` 19k (từ 1.8), Phong Cầu `hero_wind` 19k (từ 1.9), Thổ `hero_earth` / Quang `hero_light` / Ám `hero_dark` 19k (từ 2.0); các nhân vật khác miễn phí (anh cần tạo app + sản phẩm trên Play Console).
2b. Xưởng tự tạo nhân vật trọn gói kể cả câu thoại: từ 2.1 nằm trong Trọn gói `pack_all` 129k; `studio` riêng 49k chỉ cho ai đã có đủ 8 nhân vật. Bộ Nguyên Tố `pack_elements` 79k.
3. Măm Pro (39k/tháng, 299k/năm): AI trả lời sẵn qua máy chủ riêng (không cần key), tất cả nhân vật, xưởng tự tạo nhân vật.
- Chỉ dùng nhân vật tự sáng tạo; không làm lại nhân vật/thương hiệu có bản quyền.

## Agent test tự động + trang tổng quan (từ 20/12/2026)

- **Agent test**: tác vụ theo lịch "Agent test AskAI Măm" (trig_01B9n67bgC4KCCjrR5dHJEwZ), 2 ngày/lần lúc 1:47 sáng giờ VN, mỗi lần mở phiên mới trong môi trường `askai-mam` (setup script cài Android SDK + AVD t30). Làm theo `android/qa/QA_AGENT.md`: đóng vai người dùng (xoay vòng 6 vai), tối đa 40 thao tác, ghi `android/qa/issues.json` + `runs.json`, `make_report.py` xuất `android/qa/reports/<ngày>.xlsx` và `latest.xlsx`, push lên main. Công cụ máy ảo: `android/qa/emu.sh`.
- **Trang tổng quan**: https://claude.ai/artifact/X9MewL5hCVCuEyseRMQdJM (slug `f41cd6a7-3e5f-4c2d-9a9e-58f6f0d9c916`), nguồn ở `dashboard/` trong repo. Anh chọn Sửa / Bỏ qua / Để sau cho từng lỗi ngay trên trang (lưu trong db `decisions`). Mỗi lần làm việc: đọc `decisions` (db_list), cập nhật `dashboard/data.json` (ai đang làm gì, kế hoạch, mốc) và đăng lại file đó (xem `dashboard/README.md`).

## Việc có thể làm tiếp

- Thử v1.0.1 trên máy thật (Facebook, Zalo, Messenger), chỉnh `RegionFinder` theo ảnh chụp anh gửi.
- Bài dài hơn 1 màn hình: hiện phải ăn từng phần + "Gom thêm món" (có thể làm tự cuộn + ghép ảnh).
- Desktop **2.1** (tiện ích Chrome): bảng 3 thẻ giống app (🏠 Măm / 🦸 Nhân vật / 💬 Hỏi AI), đủ 12 nhân vật (hình xuất từ `MamView` thành sprite `desktop/sprites/<id>.webp`: hàng nghỉ 30 khung, đói 8, đớp 10, vui 1, khung 128px), ⭐ Câu hỏi của bạn, 🌐 Ngôn ngữ (`i18n.js` + `en.js`, `tr()` như Android; đổi ngôn ngữ thì Măm trên trang tự gắn lại). Trên máy tính mọi nhân vật đều đớp từng món, chưa có hiệu ứng nguyên tố, chưa có Tính cách.
- Desktop: tiện ích trình duyệt ở `desktop/` trong repo GitHub `tonyapps95/askai-mam` (code Android ở `android/`). Mỗi lần sửa thì push lên repo.
- Có thể đưa lên Google Play (bản không bắt buộc Trợ năng dễ duyệt hơn).

### Hai agent định kỳ (Karen → Ellen, xen kẽ)
- **Karen** (gom feedback): ngày chẵn 1:17 sáng giờ VN, scheduled task trig_011r3rDo1jRaHJh5apqPCovx. Hướng dẫn `android/qa/feedback/KAREN.md`.
  Nguồn: `android/qa/feedback/inbox.md` (anh dán, repo công khai nên không dán thông tin cá nhân) + GitHub Issues có nhãn/tiêu đề "Feedback".
  Kết quả: `android/qa/feedback/feedback.json` (K-xxx), mục "Chờ Ellen" giao Ellen kiểm.
- **Ellen** (agent test): ngày lẻ 1:47 sáng, trig_01B9n67bgC4KCCjrR5dHJEwZ. Hướng dẫn `android/qa/QA_AGENT.md`; kiểm feedback Karen giao trước rồi test theo vai.
- **Từ 25/12/2026 (anh chốt): không đẩy kết quả lên GitHub.** Dữ liệu nằm trong `data.json` của trang tổng quan (`qa` = lỗi, `fb` = feedback). Mỗi lần chạy: đọc data.json từ trang → cập nhật → `python3 android/qa/tong_hop.py data.json tong-hop.xlsx` (Excel 2 sheet **Feedback** + **Bug issue**) → đăng lại `data.json` + `tong-hop.xlsx`. Anh tải bằng nút "File tổng hợp" trên trang. Claude cũng cập nhật file này khi sửa lỗi (đổi trạng thái "Đã sửa (bản xx)").
