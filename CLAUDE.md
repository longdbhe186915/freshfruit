# CLAUDE.md

@AGENTS.md

Nếu không có lệnh `/ponytail`, dừng lại và nhắc người dùng cài theo mục 0 của AGENTS.md.

## Ghi nhớ của nhóm

- Quyết định stack và cấu trúc: `.sdd/rfcs/ADR-001-stack-va-cau-truc-thu-muc.md`.
- Bài học (thêm khi gặp lỗi thật):
  - Khi sửa luồng kho, đặt đơn, giao hàng: đọc mục "LƯU Ý KHI SỬA" ở đầu các lớp service trong `service/` và spec trong `.sdd/specs/feat-kho`, `feat-dat-hang`, `feat-giao-hang`. Tồn kho và trạng thái đơn do trigger DB giữ; app chỉ gọi, không tự tính lại.
  - Chạy `mvn verify` trước khi mở PR: `OrderFlowTest` và `InventoryFlowTest` chạy luồng thật trên DB (tự hoàn tác).

## Khi hoàn thành một thay đổi

- Chỉ sửa chức năng được yêu cầu.
- Ghi luồng đã sửa kèm tên file: template/js → controller → service → repository.
- Màn có dùng JS: giải thích ngắn JS gửi gì, đến đường dẫn nào, nhận lại gì.
- Nói rõ phần nào còn là dữ liệu mẫu.