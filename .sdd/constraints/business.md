# Ràng buộc nghiệp vụ

Áp dụng cho mọi spec. Database của nhóm (`crms_swp`, xem `docs/DB/database.md`) là nguồn chốt: tên trạng thái và khóa cấu hình lấy theo `lookup_values`, `app_settings`. Cạnh chuyển trạng thái do Java kiểm (DB không có bảng hay trigger chặn cạnh sai). Spec nào trái các điều dưới đây phải sửa file này trước, có cả nhóm đồng ý.

## Phạm vi

- Chỉ giao hàng trong Hà Nội (vùng trong `delivery_zones`). Địa chỉ ngoài vùng không chọn được.
- Hoàn tiền không thuộc phần giỏ hàng, checkout, thanh toán.

## Khách hàng

- Guest xem sản phẩm và có giỏ hàng theo `carts.guest_token` (cookie, hạn 7 ngày). Muốn thanh toán phải đăng nhập.
- Sau đăng nhập: giỏ tài khoản trống thì chuyển giỏ guest sang; đi từ nút thanh toán thì tự gộp; còn lại thì hỏi gộp hay bỏ giỏ tạm. Gộp cộng số lượng dòng trùng (tối đa 99).
- Chỉ khách có tài khoản mới đặt đơn.

## Giỏ hàng

- Giỏ không giữ hàng. Khi thêm hoặc sửa số lượng chỉ cảnh báo nếu vượt tồn khả dụng. Tồn được kiểm lại và giữ một lần, lúc đặt đơn.
- Dòng giỏ lưu `unit_price_when_added`. Mở giỏ thì báo dòng đổi giá (`v_cart_price_changes`) hoặc biến thể ngừng bán.

## Giờ mở cửa và ngày giao *(bỏ 15/12, Long)*

- Cửa hàng nhận đơn mọi lúc, không có giờ mở, đóng cửa. Khách không chọn và không thấy ngày giao; `orders.delivery_date` ghi ngày đặt (giờ Việt Nam), `slot_id` = NULL.

## Phí giao hàng *(sửa 15/12, Long: chờ nhóm đồng ý)*

- Phí ship = (tiền hàng ≥ ngưỡng miễn phí ? 0 : phí vùng) + (đơn lô ? phụ phí lô : 0). Ngưỡng miễn phí lấy của vùng, không có thì `free_ship_threshold`.
- Đơn lô = tổng khối lượng hàng ≥ 10 kg (combo tính theo thành phần). Ngưỡng 10 kg và phụ phí 20.000 đ để trong `application.yml` tới khi nhóm thêm key vào `app_settings`.
- Phí ship lúc đặt ghi vào `orders.ship_fee_snapshot`, không đổi sau đó.

## Đơn hàng (`order_status`)

- COD tạo ra ở `pending_confirm`. Online tạo ra ở `pending_payment`; thanh toán thành công (qua hàm xử lý kết quả) chuyển sang `pending_confirm`.
- Shop Owner duyệt: `pending_confirm → confirmed`. Từ chối: `pending_confirm → rejected`, bắt buộc có lý do.
- Khách tự hủy được khi đơn đang `pending_payment` hoặc `pending_confirm`.
- Đơn online quá `payment_due_at` (giữ `freshfruit.thanh-toan.han-phut` phút, mặc định 5; `order_hold_minutes` không còn đọc) mà chưa trả thì job hủy (`pending_payment → cancelled`, lý do "Đơn đã quá hạn thanh toán, vui lòng đặt lại."); khách mở danh sách hoặc chi tiết đơn cũng hủy ngay đơn quá hạn của mình. Không hủy đơn COD hay đơn đã trả tiền.
- Khách bấm "Mua lại" ở đơn đã hủy, bị từ chối, giao thất bại, đã giao hoặc hoàn tất: các món vào giỏ theo giá hiện tại, món ngừng bán hoặc hết hàng bị bỏ qua.
- Đơn `delivered` quá `auto_complete_after_hours` giờ, không có khiếu nại đang mở, thì job chuyển `completed` (làm nếu còn thời gian).
- Lịch sử trạng thái do trigger DB tự ghi; app không INSERT `order_status_history`.
- `orders` và `order_items` không sửa được sau khi ghi. Tổng giảm (voucher + điểm) chia xuống `order_items.net_paid_snapshot` ngay lúc đặt; `discount_snapshot` = 0.

## Thanh toán

- Thanh toán online qua VNPay (2.1.0, sandbox khi dev). Mỗi lần thanh toán là một dòng `payment_transactions` với `gateway_code` = `vnpay`. Kết quả từ IPN và ReturnUrl phải đúng chữ ký HMAC-SHA512 và đúng số tiền rồi mới qua hàm xử lý kết quả; trang kết quả chỉ đọc trạng thái. Mã TMN và HashSecret chỉ để ở biến môi trường hoặc `application-local.yml`. Nút "Giả lập thanh toán thất bại" chỉ dùng khi dev (`freshfruit.vnpay.gia-lap-that-bai`). *(sửa 15/12, Long: chờ nhóm đồng ý)*
- COD không có dòng `payment_transactions`; trạng thái tiền nằm ở `orders.payment_status_code`.
- Ngoại lệ (`txn_exception`) dùng: `late_payment`, `paid_after_cancel`. `amount_mismatch` có trong DB nhưng không dùng (cổng giả lập trả đúng số tiền giao dịch). Hàm xử lý kết quả ghi ngoại lệ và không mở lại đơn. Màn Shop Owner xử lý ngoại lệ: làm nếu còn thời gian.

## Cấu hình dùng trong phần này (`app_settings`)

`store_open_time`, `store_close_time`, `free_ship_threshold`, `order_hold_minutes` (không còn đọc, hạn trả online lấy từ `freshfruit.thanh-toan.han-phut`), `auto_complete_after_hours`, `max_orders_per_slot` (dùng tính sức chứa ngày giao). *(sửa 15/12, Long: chờ nhóm đồng ý)*
