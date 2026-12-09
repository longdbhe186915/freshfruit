# shared_context.md — Hợp đồng giữa các thành viên

File này là nơi duy nhất ghi: ai sở hữu phần nào, hàm nào người khác được gọi, trạng thái đơn có những giá trị gì. Agent của mọi thành viên đọc file này trước khi gọi sang phần của người khác. Sửa file này cần người sở hữu phần liên quan đồng ý.

## 1. Phân công

| Thành viên | Phần sở hữu | Package |
|---|---|---|
| Long | Giỏ hàng, checkout, đơn của tôi, thanh toán online, duyệt đơn, ngoại lệ thanh toán, job hủy và tự hoàn tất | `cart`, `checkout`, `order`, `payment`, `admin.order`, `admin.config` |
| Hiếu | Đăng nhập, tài khoản, sổ địa chỉ, hộp thông báo | `auth`, `account`, `address`, `notification` |
| Tấn | Kho, lô hàng, giữ và nhả hàng, xuất kho | `inventory` |
| Khánh | Voucher, điểm thưởng | `voucher`, `loyalty` |
| Ngọc | Giao hàng, khiếu nại | `delivery`, `complaint` |

(Bổ sung thành viên còn lại và phần của họ.)

## 2. Trạng thái đơn (`orders.status_code`, theo `lookup_values` loại `order_status`)

| Giá trị | Ý nghĩa | Ai chuyển vào |
|---|---|---|
| `pending_payment` | Chờ thanh toán online | Long (đặt đơn) |
| `pending_confirm` | Chờ xác nhận | Long (đặt COD, IPN thành công) |
| `confirmed` | Đã xác nhận, chờ nhặt hàng | Long (Shop Owner duyệt) |
| `picking` | Đang nhặt hàng | Kho |
| `shipped_out` | Đã xuất kho | Kho |
| `delivering` | Đang giao | Giao hàng |
| `delivered` | Đã giao | Giao hàng |
| `completed` | Hoàn tất | Long (khách xác nhận, job tự hoàn tất) |
| `cancelled` | Đã hủy | Long (khách hủy, job quá hạn) |
| `rejected` | Bị từ chối | Long (Shop Owner từ chối, có lý do) |

Cạnh chuyển hợp lệ nằm trong bảng `status_transitions`; trigger DB chặn cạnh sai và tự ghi `order_status_history`.

## 3. Hàm Long viết, người khác gọi

| Hàm | Ai gọi | Hợp đồng |
|---|---|---|
| `OrderStatusService.changeStatus(orderId, from, to, actorId, reason)` | Người phụ trách kho, giao hàng | `UPDATE orders SET status_code=?, status_reason=?, status_changed_by=? WHERE id=? AND status_code=?`; 0 dòng thì ném `OrderStateChangedException`. Không INSERT lịch sử (trigger làm) |
| `CartService.mergeGuestCart(guestToken, userId)` | Hiếu (sau khi đăng nhập thành công) | Gộp giỏ guest vào giỏ tài khoản, trùng biến thể thì cộng số lượng, xóa giỏ guest |

## 4. Hàm người khác viết, Long gọi

| Hàm | Người viết | Gọi ở | Ghi chú |
|---|---|---|---|
| Giữ hàng và nhả hàng (phiếu `reserve`, `release` trong `stock_documents`) | Tấn | Đặt đơn, nhả đơn | Chạy trong giao dịch của người gọi; trigger DB báo `STOCK_INSUFFICIENT` khi thiếu hàng |
| Kiểm voucher | Khánh | Tính tạm đơn, đặt đơn | Lượt dùng tự tính qua view `v_voucher_usage` |
| Trừ điểm, hoàn điểm, tích điểm (`loyalty_transactions`) | Khánh | Đặt đơn, nhả đơn, hoàn tất | |
| Tạo thông báo (`notifications`) | Hiếu | Khi đổi trạng thái đơn | |
| Thêm địa chỉ (`addresses`) | Hiếu | Thêm địa chỉ trong checkout | |

## 5. Dữ liệu của người khác Long chỉ đọc

- `complaint_items.is_open`: job tự hoàn tất bỏ qua đơn có khiếu nại đang mở.
- `delivery_attempts.failure_reason_code`: đếm lần giao thất bại do khách để chặn COD.

## 6. Câu hỏi còn mở

| # | Câu hỏi | Người trả lời | Hạn |
|---|---|---|---|
| Q1 | Hàm giữ và nhả hàng nhận tham số gì, có nhận connection của người gọi không? | Tấn | |
| Q2 | Ai đổi `payment_status_code` của đơn COD sang `paid` khi giao thành công? | Người phụ trách giao hàng | |
