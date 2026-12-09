# Ràng buộc nghiệp vụ

Áp dụng cho mọi spec. Database của nhóm (`crms`) là nguồn chốt: tên trạng thái, khóa cấu hình, cạnh chuyển trạng thái lấy theo `lookup_values`, `status_transitions`, `app_settings`. Spec nào trái các điều dưới đây phải sửa file này trước, có cả nhóm đồng ý.

## Phạm vi

- Chỉ giao hàng trong Hà Nội (vùng trong `delivery_zones`). Địa chỉ ngoài vùng không chọn được.
- Hoàn tiền không thuộc phần giỏ hàng, checkout, thanh toán.

## Khách hàng

- Guest xem sản phẩm và có giỏ hàng theo `carts.guest_token`. Muốn thanh toán phải đăng nhập; giỏ guest được gộp vào giỏ tài khoản.
- Chỉ khách có tài khoản mới đặt đơn.

## Giỏ hàng

- Giỏ không kiểm tồn và không giữ hàng. Tồn chỉ được kiểm và giữ một lần, lúc đặt đơn.
- Dòng giỏ lưu `unit_price_when_added`. Mở giỏ thì báo dòng đổi giá (`v_cart_price_changes`) hoặc biến thể ngừng bán.

## Giờ mở cửa

- Giờ mở và đóng cửa lấy từ `app_settings`: `store_open_time`, `store_close_time`.
- Ngoài giờ mở cửa: khách vẫn thêm, sửa, xóa giỏ; không vào được checkout và không đặt được đơn. Server kiểm lại giờ ngay trước khi tạo đơn.
- Đơn online đã đặt trong giờ vẫn được thanh toán tiếp sau giờ đóng cửa, miễn chưa quá `payment_due_at`.

## Đơn hàng (`order_status`)

- COD tạo ra ở `pending_confirm`. Online tạo ra ở `pending_payment`, IPN thành công chuyển sang `pending_confirm`.
- Shop Owner duyệt: `pending_confirm → confirmed`. Từ chối: `pending_confirm → rejected`, bắt buộc có lý do.
- Khách tự hủy được khi đơn đang `pending_payment` hoặc `pending_confirm`.
- Đơn online quá `payment_due_at` (giữ `order_hold_minutes` phút) mà chưa trả thì job hủy (`pending_payment → cancelled`). Job không hủy đơn COD hay đơn đã trả tiền.
- Đơn `delivered` quá `auto_complete_after_hours` giờ, không có khiếu nại đang mở, thì job chuyển `completed`.
- Lịch sử trạng thái do trigger DB tự ghi; app không INSERT `order_status_history`.

## Thanh toán

- Thanh toán online qua VNPay (sandbox khi phát triển), mỗi lần thanh toán là một dòng `payment_transactions`. IPN là nguồn duy nhất cập nhật DB; Return URL chỉ đọc trạng thái.
- COD không có dòng `payment_transactions`; trạng thái tiền nằm ở `orders.payment_status_code`.
- COD bị ẩn khi tài khoản có từ 3 lần giao thất bại do khách (`delivery_attempts.failure_reason_code` là `customer_absent`, `wrong_address`, `refused`).
- Ngoại lệ (`txn_exception`): `late_payment`, `amount_mismatch`, `paid_after_cancel`. Shop Owner xem và đánh dấu đã xử lý.

## Cấu hình dùng trong phần này (`app_settings`)

`store_open_time`, `store_close_time`, `free_ship_threshold`, `order_hold_minutes`, `auto_complete_after_hours`, `max_orders_per_slot`.
