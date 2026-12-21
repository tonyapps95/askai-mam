# Trang tổng quan dự án (artifact trên claude.ai)

- Link: https://claude.ai/artifact/X9MewL5hCVCuEyseRMQdJM
- slug: `f41cd6a7-3e5f-4c2d-9a9e-58f6f0d9c916`
- Files: `index.html` (giao diện), `data.json` (dữ liệu), `mam.png`.
- Khả năng đã khai báo: `db` (bộ sưu tập `decisions`: anh chọn Sửa / Bỏ qua / Để sau cho từng lỗi, mỗi doc `{id, decision, at}`), `downloads` (nút Tải Excel).

## Cập nhật dữ liệu
1. Sửa `dashboard/data.json` (hoặc chạy `python3 android/qa/make_report.py <ngày>` để cập nhật phần `qa`).
2. `mcp__claude-artifacts__get_artifact` (slug) → lấy `version` làm `base_version`.
3. `mcp__claude-artifacts__publish_files` với slug, base_version, files `[{"as":"data.json","path":"<repo>/dashboard/data.json"}]` (chế độ patch mặc định: các file khác giữ nguyên).

## Đọc lựa chọn duyệt của anh
`mcp__claude-artifacts__db_list` (slug, collection `decisions`) → mỗi doc có `id` (mã lỗi T-xxx) và `decision`.
Chép vào trường `decision` của lỗi tương ứng trong `android/qa/issues.json` trước khi xuất báo cáo.

## Emily chibi (góc dưới bên phải)
Bấm avatar để trò chuyện: gõ hoặc bấm 🎤 nói (dictation), Claude trả lời (sample) dựa trên `data.json`, đọc lại bằng giọng "airy" (tts).
Mỗi câu hỏi/đáp được lưu vào db collection `chat` (`{q, a, at}`, chỉ chủ xem được): đọc bằng `db_list` (slug, collection `chat`).
Ký ức của Emily trên trang: db doc `memory/emily` (`{text, updated}`, chỉ chủ đọc được, KHÔNG đưa lên GitHub vì repo công khai).
Trang đọc ký ức này + 20 lần trò chuyện gần nhất (`chat`) mỗi khi trả lời. Cập nhật ký ức bằng `db_write` (merge, kèm ifVersion).
