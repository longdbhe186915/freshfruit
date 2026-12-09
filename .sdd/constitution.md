# Constitution — FreshFruit

Version: 1.0.0 | Status: DRAFT (cả nhóm duyệt xong thì đổi thành LOCKED) | Cập nhật: 2026-12-09

Mọi spec và code phải theo file này. Sửa file cần cả nhóm đồng ý.

## Luật cứng

- **SEC-01:** Mật khẩu băm bằng BCrypt cost 12. Không lưu dạng rõ.
- **SEC-02:** Mọi request thay đổi dữ liệu cần đăng nhập và CSRF. Ngoại lệ có comment `// PUBLIC ENDPOINT: <lý do>`: giỏ hàng guest (cookie `guest_token`), IPN cổng thanh toán (kiểm chữ ký, tắt CSRF riêng đường này).
- **SEC-03:** Kiểm tra dữ liệu vào bằng `@Valid` và quy tắc ở service. Không nối chuỗi SQL với dữ liệu người dùng.
- **SEC-04:** Mật khẩu DB, khóa cổng thanh toán chỉ nằm trong `application-local.yml` (không commit).
- **SEC-05:** Giỏ, đơn, thanh toán phải kiểm tra thuộc về người gọi ngay trong câu truy vấn.
- **DATA-01:** Dùng schema `crms` của nhóm (trạng thái, cạnh chuyển, cấu hình là dữ liệu trong `lookup_values`, `status_transitions`, `app_settings`). Sửa bảng cần cả nhóm đồng ý. Hibernate không tự sửa schema.
- **AUDIT-01:** Lịch sử trạng thái đơn do trigger DB ghi vào `order_status_history`. App chỉ set `status_reason`, `status_changed_by`, không tự INSERT lịch sử.

## Kiến trúc

- **ARCH-01:** Ghi endpoint vào `docs/api/` và được duyệt trước khi code.
- **ARCH-02:** `controller → service → repository`. Không gọi repository của feature khác, chỉ gọi service ghi trong `shared_context.md`.
- **ARCH-03:** Không trả stack trace cho client. Lỗi JSON: `{errorCode, message, requestId}`.
- **ARCH-04:** Trạng thái đơn chỉ đổi qua `OrderStatusService.changeStatus(...)`.
- **ARCH-05:** Nghiệp vụ nhiều bước chạy trong một `@Transactional`. Cập nhật có điều kiện trả 0 dòng thì ném exception để rollback.

## Quy trình

Spec:

1. Viết `SPEC.md` trên nhánh `spec/<feature>`, theo `.sdd/specs/_template.md`.
2. Cho AI soát theo checklist cuối template, một thành viên duyệt, merge. Từ đây spec bị khóa; đổi thì ghi `CHANGELOG.md`.

Code:

1. Code trên nhánh `agent/<feature>`, theo spec đã duyệt.
2. PR: CI xanh, đã chạy `/ponytail-review branch`, người review đối chiếu từng acceptance criteria và xem demo ngắn.

## Agent

- Bắt buộc ponytail (mục 0 của `AGENTS.md`).
- Người duyệt phải giải thích được code agent viết trước khi merge.
