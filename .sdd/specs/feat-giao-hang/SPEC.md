# Feature: Xuất kho, vận đơn, giao hàng

Status: Draft | Author: TanPTH | Reviewer: Tấn (`inventory`), Ngọc (`delivery`) | Màn: xuất kho, quản lý giao hàng, đơn được phân công

## 1. Bối cảnh

Đơn đã duyệt cần nhặt đúng lô, xuất kho, rồi giao đến khách. Kho kiểm tra danh sách lô và số lượng trên phiếu nhặt rồi xác nhận xuất; không yêu cầu quét QR (cập nhật theo yêu cầu người dùng 15/12/2026). Nhân viên giao hàng ghi kết quả từng lần giao kèm ảnh bằng chứng. Spec viết bổ sung sau khi code đã làm xong, để duyệt cùng PR.

## 2. Acceptance Criteria

- WHEN mở màn xử lý giao hàng THE SYSTEM SHALL gộp hàng đợi `confirmed` chờ xuất và vận đơn trên cùng màn, có các nhóm chờ xuất, chờ bàn giao, đang giao, hoàn kho và hoàn tất. Mọi danh sách xếp theo thời điểm đặt đơn mới nhất (`orders.created_at DESC`, trùng thời điểm thì `orders.id DESC`).
- WHEN mở `/staff/xuat-kho` cũ THE SYSTEM SHALL chuyển về `/staff/giao-hang`, giữ `?don=` để mở phiếu nhặt của đơn nếu còn chờ xuất. Xuất kho vẫn cần xác nhận riêng trước khi tạo vận đơn; sau đó phân công và bàn giao trên cùng màn.
- WHEN mở phiếu nhặt của đơn THE SYSTEM SHALL trả các dòng theo lô và SKU với số lượng đang giữ cho đơn.
- WHEN kho xác nhận xuất đơn đã duyệt, dùng lô và số lượng đang giữ trong DB THE SYSTEM SHALL chuyển đơn `confirmed → picking → shipped_out`, ghi phiếu `issue` (số lượng âm, trừ cả tồn lẫn phần giữ) và tạo vận đơn `created` với mã `VD-yyMMdd-XXXXXX`, trong một transaction.
- WHEN kho xác nhận xuất THE SYSTEM SHALL dùng phiếu nhặt và hàng giữ trên server, không yêu cầu nhập hoặc quét mã QR.
- IF đơn không còn ở `confirmed` hoặc không còn hàng giữ THEN THE SYSTEM SHALL trả HTTP 409.
- WHEN kho phân công vận đơn `created` hoặc `assigned` cho người có vai `delivery_staff` đang hoạt động THE SYSTEM SHALL ghi nhân viên, chuyển `assigned`. IF vận đơn đã giao đi THEN trả 409.
- WHEN nhân viên giao bắt đầu giao vận đơn `assigned` hoặc `failed` của chính mình THE SYSTEM SHALL chuyển `in_transit`, mở một lần giao mới, và nếu đơn đang `shipped_out` thì chuyển `delivering`.
- IF vận đơn không thuộc nhân viên đó THEN THE SYSTEM SHALL trả HTTP 404.
- WHEN ghi kết quả thành công kèm ít nhất một ảnh THE SYSTEM SHALL đóng lần giao, chuyển vận đơn `delivered`, đơn `delivered`; đơn COD thì ghi `cod_collected` = tổng đơn và `payment_status_code` = `paid`.
- IF thành công mà thiếu ảnh, hoặc thất bại mà thiếu lý do THEN THE SYSTEM SHALL từ chối (trigger DB `ATTEMPT_PROOF_REQUIRED`, `ATTEMPT_REASON_REQUIRED`) và không đổi trạng thái.
- WHEN ghi kết quả thất bại THE SYSTEM SHALL chuyển vận đơn `failed`, giữ đơn `delivering`; nhân viên có thể bắt đầu giao lại (tạo lần giao tiếp theo).
- THE SYSTEM SHALL chỉ nhận ảnh JPG, PNG, WEBP và đặt tên file do server sinh.

## 3. API

Ghi ở `docs/api/CRMS-API.md`: `/api/quan-tri/hang-doi-xuat`, `/api/quan-tri/don-hang/{id}/phieu-nhat`, `/xuat-kho`, `/api/quan-tri/van-don`, `/nhan-vien-giao-hang`, `/van-don/{id}/phan-cong`, `/api/giao-hang`, `/bat-dau`, `/hoan-tat`, `/anh`. Quyền: xuất kho và phân công cho chủ shop và nhân viên kho; `/api/giao-hang/**` chỉ nhân viên giao hàng.

## 4. Dữ liệu

- Ghi: `orders` (trạng thái, trạng thái thanh toán), `stock_documents` (`issue`), `stock_document_lines`, `shipments`, `delivery_attempts`. Đọc: lô, SKU, hàng đang giữ và `v_order_totals`.
- Trigger DB: `ORDER_NOT_READY` (chỉ tạo vận đơn khi đơn đã xuất kho), chuyển trạng thái vận đơn hợp lệ, bằng chứng giao hàng. Không đổi schema.

## 5. Gọi sang người khác

Tự ghi phiếu `issue` thay cho hàm của Tấn và tự đổi trạng thái đơn thay cho `OrderStatusService.changeStatus` của Long (xem Q1 của `feat-kho`). Tự ghi `payment_status_code` = `paid` cho COD khi giao thành công (trả lời tạm cho Q2 trong `shared_context.md`).

## 6. Trường hợp biên

- Hai nhân viên kho xuất cùng một đơn: người sau nhận 409.
- Bấm hoàn tất hai lần: lần hai báo chưa bắt đầu giao.
- Giao thất bại nhiều lần: mỗi lần là một dòng `delivery_attempts`, `attempt_no` tăng dần.

## 7. Ngoài phạm vi

Đổi lô khi xuất, quét QR bằng camera, vận đơn `returned` và hoàn hàng nhập kho (`return_in`), ẩn COD sau 3 lần thất bại do khách, thông báo cho khách, tự hoàn tất đơn.

## 8. Câu hỏi còn mở

- Q1: Xuất kho hiện không cho đổi lô. Có cần không khi lô được giữ hết hạn trước ngày giao? Người trả lời: Tấn.
- Q2 (trùng `shared_context.md` Q2): ai ghi COD `paid`: hiện nhân viên giao hàng, khi giao thành công. Người trả lời: Ngọc.
