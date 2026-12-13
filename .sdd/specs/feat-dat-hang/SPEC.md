# Feature: Giỏ hàng, đặt đơn, thanh toán online giả lập, duyệt đơn

Status: Draft | Author: Long | Reviewer: Tấn | Màn: giỏ hàng, thanh toán, cổng thanh toán giả lập, kết quả thanh toán, đặt thành công, đơn của tôi, chi tiết đơn, duyệt đơn, cấu hình giờ mở cửa

## 1. Bối cảnh

Khách (kể cả chưa đăng nhập) chọn hàng vào giỏ. Muốn đặt đơn phải đăng nhập; giỏ khách được chuyển hoặc gộp vào giỏ tài khoản. Khách chọn địa chỉ, ngày, khung giờ giao, voucher, điểm và trả COD hoặc online. Thanh toán online dùng **cổng giả lập** trong app, đi qua cùng hàm xử lý kết quả mà VNPay thật sẽ dùng sau này. Chủ shop duyệt hoặc từ chối đơn. Đặt đơn giữ tồn theo lô có hạn dùng gần nhất.

## 2. Acceptance Criteria

### 2.1 Giỏ hàng
- WHEN khách thêm SKU hoặc combo vào giỏ THE SYSTEM SHALL lưu `cart_items` với `unit_price_when_added` = giá hiện hành, cộng dồn nếu đã có (tối đa 99).
- IF SKU ngừng bán hoặc chưa có giá THEN THE SYSTEM SHALL trả HTTP 409.
- WHEN mở giỏ THE SYSTEM SHALL trả giá lúc thêm, giá hiện tại, tồn khả dụng và báo dòng đổi giá hoặc ngừng bán; WHEN khách chấp nhận giá mới THE SYSTEM SHALL cập nhật `unit_price_when_added` về giá hiện tại.
- THE SYSTEM SHALL chỉ cảnh báo khi số lượng trong giỏ vượt tồn khả dụng; giỏ không giữ hàng. Tồn được kiểm lại và giữ lúc đặt đơn.

### 2.2 Giỏ khách và gộp giỏ
- WHEN khách chưa đăng nhập thêm hàng THE SYSTEM SHALL tạo giỏ theo `carts.guest_token` (cookie `ff_guest`, hạn 7 ngày, `HttpOnly`).
- WHEN khách chưa đăng nhập bấm thanh toán THE SYSTEM SHALL chuyển tới đăng nhập, rồi sau khi đăng nhập thành công gộp giỏ khách vào giỏ tài khoản và mở trang thanh toán.
- WHEN đăng nhập thành công mà giỏ khách có hàng và giỏ tài khoản trống (gồm tài khoản vừa đăng ký) THE SYSTEM SHALL chuyển giỏ khách sang tài khoản, không hỏi.
- WHEN đăng nhập không đi từ nút thanh toán, giỏ khách và giỏ tài khoản đều có hàng THE SYSTEM SHALL hỏi khách "Gộp vào giỏ của bạn" hay "Bỏ giỏ tạm".
- WHEN gộp THE SYSTEM SHALL cộng số lượng dòng trùng (tối đa 99), thêm dòng khác, rồi xóa giỏ khách và cookie. WHEN bỏ THE SYSTEM SHALL xóa giỏ khách và cookie, giữ nguyên giỏ tài khoản.
- IF khách đóng hộp thoại mà không chọn THEN THE SYSTEM SHALL giữ giỏ khách và hỏi lại khi mở trang giỏ hàng.
- IF khách bắt đầu từ nút thanh toán rồi rẽ sang đăng ký THEN THE SYSTEM SHALL đưa khách về trang thanh toán sau khi kích hoạt và đăng nhập.

### 2.3 Giờ mở cửa
- WHILE ngoài khoảng `store_open_time`–`store_close_time` (giờ Việt Nam) THE SYSTEM SHALL cho khách sửa giỏ nhưng từ chối tính tạm và đặt đơn (HTTP 409, mã `STORE_CLOSED`, kèm giờ mở lại).
- WHEN chủ shop lưu giờ mở và đóng cửa THE SYSTEM SHALL kiểm định dạng `HH:mm` và giờ mở trước giờ đóng, rồi ghi `app_settings`.
- WHILE đơn online đã đặt trong giờ còn hạn `payment_due_at` THE SYSTEM SHALL cho thanh toán dù đã qua giờ đóng cửa.

### 2.4 Tính tạm và đặt đơn
- WHEN khách tính tạm THE SYSTEM SHALL trả tạm tính, phí ship theo vùng (miễn phí khi đạt ngưỡng), giảm voucher, giảm điểm và tổng, không ghi gì.
- WHEN khách đặt đơn với giỏ khác rỗng, địa chỉ của mình THE SYSTEM SHALL trong một transaction: tạo đơn, ghi dòng đơn, trừ điểm, ghi phiếu `reserve` theo lô hạn gần nhất, xóa giỏ.
- THE SYSTEM SHALL ghi đơn COD ở `pending_confirm`; đơn online ở `pending_payment` với `payment_due_at` = giờ đặt + `order_hold_minutes`.
- THE SYSTEM SHALL chia tổng giảm (voucher + điểm) xuống từng dòng theo tỷ lệ thành tiền, phần lẻ dồn dòng cuối; ghi vào `order_items.net_paid_snapshot` = thành tiền − phần được chia, `discount_snapshot` = 0. Tổng `net_paid_snapshot` các dòng = tạm tính − giảm voucher − giảm điểm.
- IF ngày giao sớm hơn hôm nay cộng `lead_time_days` của vùng THEN THE SYSTEM SHALL từ chối (HTTP 400, `field` = `ngay_giao`).
- IF vùng dùng khung giờ mà thiếu khung, vùng không dùng mà có khung, hoặc khung đã đủ đơn THEN THE SYSTEM SHALL từ chối. Khung giờ được khóa (`FOR UPDATE`) trước khi đếm.
- IF tồn khả dụng không đủ cho một dòng THEN THE SYSTEM SHALL không tạo đơn và báo tên sản phẩm (HTTP 409).
- WHEN gửi lại cùng `khoa_chong_trung` THE SYSTEM SHALL trả đơn đã tạo, không tạo thêm.
- THE SYSTEM SHALL khóa theo thứ tự voucher → khung giờ → người dùng (điểm) → lô hàng để hai đơn cùng lúc không dùng lố lượt voucher, chỗ khung giờ, điểm hay tồn.

### 2.5 Thanh toán online giả lập
- WHEN khách bấm thanh toán cho đơn `pending_payment` còn hạn THE SYSTEM SHALL tạo `payment_transactions` (`gateway_code` = `vnpay`, mã tự sinh, `status` = `created`, `amount` = tổng đơn, `expires_at` = `payment_due_at`) và chuyển tới trang cổng giả lập.
- WHEN cổng giả lập báo thành công THE SYSTEM SHALL qua hàm xử lý kết quả: giao dịch `success`, đơn `pending_payment → pending_confirm`, `payment_status` = `paid`.
- WHEN cổng giả lập báo thất bại THE SYSTEM SHALL đặt giao dịch `failed`, đơn giữ nguyên chờ tới hạn.
- IF thanh toán thành công tới khi đơn đã hủy hoặc quá hạn THEN THE SYSTEM SHALL ghi giao dịch `success` với `exception_code` = `paid_after_cancel` (đơn đã hủy) hoặc `late_payment` (quá hạn), không mở lại đơn.
- WHEN cùng một kết quả được báo lại THE SYSTEM SHALL không xử lý lần hai.
- THE SYSTEM SHALL cho trang kết quả chỉ đọc trạng thái, không ghi DB.

### 2.6 Hủy đơn quá hạn
- WHEN đơn online quá `payment_due_at` vẫn `pending_payment` THE SYSTEM SHALL (job mỗi phút) chuyển `cancelled` với lý do "Quá hạn thanh toán", nhả hàng, hoàn điểm, `payment_status` = `expired`.

### 2.7 Đơn của tôi và duyệt đơn
- WHEN khách hủy đơn `pending_payment` hoặc `pending_confirm` THE SYSTEM SHALL chuyển `cancelled`, ghi lý do, nhả hàng, hoàn điểm. IF đơn đã `confirmed` trở đi THEN THE SYSTEM SHALL từ chối (HTTP 409).
- WHEN chủ shop duyệt đơn `pending_confirm` THE SYSTEM SHALL chuyển `confirmed`. WHEN từ chối THE SYSTEM SHALL bắt buộc lý do, chuyển `rejected`, nhả hàng, hoàn điểm.
- WHEN khách xác nhận đã nhận đơn `delivered` THE SYSTEM SHALL chuyển `completed` và tích điểm một lần cho đơn.
- THE SYSTEM SHALL chỉ cho khách xem và thao tác đơn của chính mình (HTTP 404 với đơn của người khác).

## 3. API

Ghi ở `docs/api/CRMS-API.md`, mục "Giỏ hàng, đặt hàng, thanh toán". Duyệt, từ chối, cấu hình giờ: chỉ chủ shop.

## 4. Dữ liệu

- Ghi: `carts`, `cart_items`, `orders`, `order_items`, `payment_transactions`, `stock_documents` (`reserve`, `release`), `stock_document_lines`, `app_settings` (`store_open_time`, `store_close_time`). Đọc: `v_current_prices`, `v_zone_effective`, `delivery_slots`, `v_slot_usage`, `v_stock_by_lot_variant`, `v_order_totals`.
- `order_status_history` do trigger tự ghi. Không đổi schema.
- DB `crms_swp` không có trigger chặn cạnh chuyển trạng thái. Mỗi hàm đổi trạng thái tự cố định trạng thái đi và đến: `UPDATE orders SET status_code = ?, status_reason = ?, status_changed_by = ? WHERE id = ? AND status_code = ?`; 0 dòng thì trả 409.
- `orders` và `order_items` không sửa được sau khi ghi (trigger): mọi số tiền phải đúng ngay lúc INSERT.

## 5. Gọi sang người khác

- Hiếu: sau khi đăng nhập thành công gọi `GioHangService.sauDangNhap(guestToken, userId, tuThanhToan)`; giữ đích đến `/thanh-toan` qua các bước đăng ký và OTP.
- Khánh: `VoucherService.kiemTra`, `khoaChoDatHang`; `DiemThuongService.tinhDiem`, `truDiemKhiDat`, `hoanDiemKhiHuy`, `tichDiemChoDon` (phải chống tích trùng theo đơn).
- Phiếu `reserve`, `release` đang ghi trực tiếp trong `DonHangRepository` thay cho hàm của Tấn (xem Q4).

## 6. Trường hợp biên

- Bấm đặt hai lần: cùng khóa nên chỉ một đơn.
- Hai khách cùng đặt món cuối hoặc chỗ cuối của khung giờ: đơn sau chờ khóa rồi bị từ chối.
- Giá đổi giữa lúc xem giỏ và đặt: đơn chốt giá hiện hành lúc đặt.
- Hai người cùng duyệt một đơn: người sau nhận 409.
- Khách trả tiền đúng lúc job hủy đơn: bên nào khóa đơn trước thắng; bên sau thấy trạng thái đã đổi (thanh toán sau thì ghi `paid_after_cancel`).
- Cổng báo thành công khi đơn đã qua bước chờ thanh toán bằng đường khác (vd `pending_confirm`, `confirmed`): AC 2.5 không nói. Tạm thời trả 409, không ghi giao dịch, không đổi đơn (`KetQuaThanhToan.HanhDong.KHONG_HOP_LE`). Gần như không xảy ra vì mỗi đơn chỉ có một link `created` còn hạn. Cần chốt trước khi nối VNPay thật (khi đó tiền đã bị trừ, có thể cần ghi giao dịch `success` kèm ngoại lệ).
- Job hủy đơn quá hạn không có người dùng, mà `stock_documents.created_by` bắt buộc: phiếu `release` ghi `created_by` = khách của đơn (giống phiếu `reserve` lúc đặt); `orders.status_changed_by` = NULL (hệ thống).
- Job hủy đơn không chuyển giao dịch `created` của đơn sang `expired`. Tiền về sau khi hủy vẫn đi qua hàm xử lý kết quả và được ghi `success` + `paid_after_cancel`.

## 7. Ngoài phạm vi

VNPay thật (chữ ký, IPN công khai), hoàn tiền và `refunded_outside`, ẩn COD khi giao thất bại nhiều lần, `delivery_failed` (phía giao hàng). Làm nếu còn thời gian: màn chủ shop xử lý giao dịch ngoại lệ, job tự hoàn tất đơn sau `auto_complete_after_hours`.

## 8. Câu hỏi còn mở

- Q1: Hiếu đồng ý điểm gọi `sauDangNhap` và cách giữ đích đến qua đăng ký, OTP? Người trả lời: Hiếu.
- Q2: `DiemThuongService.tichDiemChoDon` đã chống tích trùng theo đơn chưa? Người trả lời: Khánh.
- Q3: Ai đổi `payment_status_code` của đơn COD sang `paid` khi giao thành công? Người trả lời: Ngọc.
- Q4: Giữ việc ghi phiếu `reserve`, `release` trong `DonHangRepository` như hiện tại, hay chuyển sang hàm của kho? Người trả lời: Tấn.
