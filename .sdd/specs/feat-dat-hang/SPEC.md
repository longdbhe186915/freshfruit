# Feature: Giỏ hàng, đặt đơn, thanh toán online mô phỏng, duyệt đơn

Status: Draft (sửa 15/12/2026: ngày giao, phí ship lẻ/lô, FreshFruit Pay, đơn của tôi; chờ duyệt lại) | Author: Long | Reviewer: Tấn | Màn: giỏ hàng, thanh toán, cổng thanh toán mô phỏng, kết quả thanh toán, đặt thành công, đơn của tôi, chi tiết đơn, duyệt đơn, cấu hình giờ mở cửa

## 1. Bối cảnh

Khách (kể cả chưa đăng nhập) chọn hàng vào giỏ. Muốn đặt đơn phải đăng nhập; giỏ khách được chuyển hoặc gộp vào giỏ tài khoản. Khách chọn địa chỉ, **ngày giao** (giao trong ngày đã chọn, không chọn giờ), voucher, điểm và trả COD hoặc online. Thanh toán online dùng cổng mô phỏng **FreshFruit Pay (mô phỏng)** trong app; kết quả đi qua một hàm xử lý duy nhất để sau này nối cổng thật chỉ thay trang cổng và thêm kiểm chữ ký. Chủ shop duyệt hoặc từ chối đơn. Đặt đơn giữ tồn theo lô có hạn dùng gần nhất.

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
- Bổ sung theo yêu cầu ngày 15/12/2026: `00:00`–`00:00` là nhận đơn 24/24, bỏ chặn `STORE_CLOSED` trong chế độ này. Hôm nay nhận giao tới 22:00 (2 giờ trước hết ngày); sau mốc đó vẫn nhận đơn cho ngày khác đủ thời gian chuẩn bị và còn chỗ.
- WHILE ngoài khoảng `store_open_time`–`store_close_time` (giờ Việt Nam) THE SYSTEM SHALL cho khách sửa giỏ và mở trang thanh toán, nhưng từ chối lấy danh sách ngày giao, tính tạm và đặt đơn (HTTP 409, mã `STORE_CLOSED`, kèm giờ mở lại); trang thanh toán hiện thông báo và tắt nút Đặt hàng.
- WHEN chủ shop lưu giờ mở và đóng cửa THE SYSTEM SHALL kiểm định dạng `HH:mm` và giờ mở trước giờ đóng, rồi ghi `app_settings`.
- WHILE đơn online đã đặt trong giờ còn hạn `payment_due_at` THE SYSTEM SHALL cho thanh toán dù đã qua giờ đóng cửa.

### 2.4 Tính tạm và đặt đơn
- WHEN khách tính tạm THE SYSTEM SHALL trả tạm tính, phí ship (mục 2.8) kèm `loai_don`, `phi_co_ban`, `phu_phi_lo`, `con_thieu_de_mien_phi`, `giai_thich`, giảm voucher, giảm điểm và tổng, không ghi gì. Trang thanh toán gọi lại mỗi khi khách đổi địa chỉ, ngày giao, voucher, điểm hoặc giỏ.
- WHEN khách đặt đơn với giỏ khác rỗng, địa chỉ của mình THE SYSTEM SHALL trong một transaction: tạo đơn, ghi dòng đơn, trừ điểm, ghi phiếu `reserve` theo lô hạn gần nhất, xóa giỏ.
- THE SYSTEM SHALL ghi đơn COD ở `pending_confirm`; đơn online ở `pending_payment` với `payment_due_at` = giờ đặt + `order_hold_minutes`.
- THE SYSTEM SHALL tính lại phí ship theo giỏ lúc đặt và ghi vào `orders.ship_fee_snapshot`.
- THE SYSTEM SHALL chia tổng giảm (voucher + điểm) xuống từng dòng theo tỷ lệ thành tiền, phần lẻ dồn dòng cuối; ghi vào `order_items.net_paid_snapshot` = thành tiền − phần được chia, `discount_snapshot` = 0. Tổng `net_paid_snapshot` các dòng = tạm tính − giảm voucher − giảm điểm.
- **Ngày giao** (giờ Việt Nam; giao trong ngày đã chọn, không chọn giờ; đơn mới `orders.slot_id` = NULL):
  - THE SYSTEM SHALL cho chọn ngày từ hôm nay + `lead_time_days` của vùng tới hôm nay + 7 ngày.
  - IF ngày giao là hôm nay mà bây giờ còn dưới 2 giờ trước `store_close_time` THEN THE SYSTEM SHALL từ chối (HTTP 400, `field` = `ngay_giao`).
  - IF ngày giao ngoài khoảng trên THEN THE SYSTEM SHALL từ chối (HTTP 400, `field` = `ngay_giao`).
  - IF số đơn đã nhận của ngày đó ≥ sức chứa ngày THEN THE SYSTEM SHALL từ chối (HTTP 409, mã `DELIVERY_DATE_FULL`). Số đơn đã nhận = đơn của shop có `delivery_date` = ngày đó, trừ `cancelled` và `rejected` (tính cả đơn cũ còn `slot_id`). Sức chứa ngày = tổng `COALESCE(max_orders, app_settings.max_orders_per_slot)` của các `delivery_slots` đang bật của shop; không có khung nào bật thì = `max_orders_per_slot`.
  - THE SYSTEM SHALL khóa (`FOR UPDATE`) mọi dòng `delivery_slots` đang bật của shop, theo thứ tự `id`, trước khi đếm, để hai đơn cùng ngày chờ nhau.
  - WHEN khách mở trang thanh toán hoặc đổi địa chỉ THE SYSTEM SHALL trả danh sách ngày kèm ngày nào chọn được và lý do không chọn được (`GET /api/dat-hang/ngay-giao`). Danh sách chỉ để hiển thị; server kiểm lại lúc tính tạm và đặt.
- IF tồn khả dụng không đủ cho một dòng THEN THE SYSTEM SHALL không tạo đơn và báo tên sản phẩm (HTTP 409).
- WHEN gửi lại cùng `khoa_chong_trung` THE SYSTEM SHALL trả đơn đã tạo, không tạo thêm.
- THE SYSTEM SHALL khóa theo thứ tự voucher → khung giờ (các dòng `delivery_slots`, cho sức chứa ngày) → người dùng (điểm) → lô hàng để hai đơn cùng lúc không dùng lố lượt voucher, chỗ của ngày, điểm hay tồn.

### 2.5 Thanh toán online mô phỏng (FreshFruit Pay)
- WHEN khách bấm thanh toán cho đơn `pending_payment` còn hạn THE SYSTEM SHALL tạo `payment_transactions` (`gateway_code` = `vnpay`, mã tự sinh, `status` = `created`, `amount` = tổng đơn, `expires_at` = `payment_due_at`) và chuyển tới trang cổng **FreshFruit Pay (mô phỏng)**.
  - `gateway_code` có FK tới `lookup_values(payment_gateway)`; DB chỉ có `vnpay`, `momo`. Dùng mã khác phải sửa DB, nên giữ `vnpay` làm mã kỹ thuật. Giao diện không hiện chữ VNPay.
- WHEN cổng báo thành công THE SYSTEM SHALL qua hàm xử lý kết quả: giao dịch `success`, đơn `pending_payment → pending_confirm`, `payment_status` = `paid`.
- WHEN cổng báo thất bại THE SYSTEM SHALL đặt giao dịch `failed`, đơn giữ nguyên chờ tới hạn; khách tạo link mới bằng nút "Tiếp tục thanh toán" khi còn hạn.
- IF thanh toán thành công tới khi đơn đã hủy hoặc quá hạn THEN THE SYSTEM SHALL ghi giao dịch `success` với `exception_code` = `paid_after_cancel` (đơn đã hủy) hoặc `late_payment` (quá hạn), không mở lại đơn.
- WHEN cùng một kết quả được báo lại THE SYSTEM SHALL không xử lý lần hai.
- THE SYSTEM SHALL cho trang kết quả chỉ đọc trạng thái, không ghi DB.
- WHILE đơn `pending_payment` còn hạn THE SYSTEM SHALL hiện đếm ngược tới `payment_due_at` ở trang cổng, trang kết quả, danh sách và chi tiết "Đơn của tôi". Đếm ngược chạy ở trình duyệt; server vẫn quyết định hết hạn.

### 2.6 Hủy đơn quá hạn
- WHEN đơn online quá `payment_due_at` vẫn `pending_payment` THE SYSTEM SHALL (job mỗi phút) chuyển `cancelled` với lý do "Quá hạn thanh toán", nhả hàng, hoàn điểm, `payment_status` = `expired`, và báo khách "Đơn đã hủy vì quá hạn thanh toán". Không báo shop.

### 2.7 Đơn của tôi và duyệt đơn
- WHEN khách mở "Đơn của tôi" THE SYSTEM SHALL liệt kê đơn của khách (mới nhất trước), mỗi dòng có mã đơn, ngày đặt, ngày giao, tổng tiền, phương thức thanh toán, badge trạng thái; lọc theo trạng thái và tìm theo mã đơn ở trình duyệt, không phân trang.
- WHEN danh sách gồm cả đơn của tài khoản khác giao tới SĐT của khách (`gomDonGuest=true`) THE SYSTEM SHALL chỉ trả `ma`, `ngay_dat`, `ngay_giao`, `tong_tien`, `trang_thai` và cờ `don_guest` cho các dòng đó; không trả tên, SĐT, `user_id`, địa chỉ của người đặt; không cho mở chi tiết.
- WHEN khách mở chi tiết đơn THE SYSTEM SHALL hiện danh sách món (dòng combo kèm các món thành phần, không hiện ô SKU trống), tạm tính, phí ship, giảm voucher, giảm điểm, tổng, người nhận, địa chỉ, ngày giao, phương thức và trạng thái thanh toán, lịch sử trạng thái.
- WHILE đơn online `pending_payment` còn hạn THE SYSTEM SHALL hiện nút "Tiếp tục thanh toán" kèm đếm ngược ở cả danh sách và chi tiết; hết hạn thì ẩn nút.
- WHEN khách hủy đơn `pending_payment` hoặc `pending_confirm` THE SYSTEM SHALL chuyển `cancelled`, ghi lý do, nhả hàng, hoàn điểm. IF đơn đã `confirmed` trở đi THEN THE SYSTEM SHALL từ chối (HTTP 409).
- WHEN chủ shop duyệt đơn `pending_confirm` THE SYSTEM SHALL chuyển `confirmed`. WHEN từ chối THE SYSTEM SHALL bắt buộc lý do, chuyển `rejected`, nhả hàng, hoàn điểm.
- WHEN khách xác nhận đã nhận đơn `delivered` THE SYSTEM SHALL chuyển `completed` và tích điểm một lần cho đơn.
- THE SYSTEM SHALL chỉ cho khách xem và thao tác đơn của chính mình (HTTP 404 với đơn của người khác).

### 2.8 Phí giao hàng
- THE SYSTEM SHALL coi đơn là **đơn lô** (`loai_don` = `lo`) khi tổng khối lượng hàng trong đơn ≥ `freshfruit.ship.nguong-lo-kg` (10 kg, trong `application.yml`); còn lại là **đơn lẻ** (`le`). Khối lượng một dòng = số lượng × `product_variants.quantity` × `weight_units.factor_to_kg` (g quy về kg); dòng combo tính theo các biến thể thành phần × số lượng combo.
- THE SYSTEM SHALL tính `phi_co_ban` = 0 nếu tạm tính ≥ ngưỡng miễn phí, ngược lại = `ship_fee` của vùng (đọc `v_zone_effective`). Ngưỡng miễn phí = `free_ship_threshold` của vùng; vùng không có thì dùng `app_settings.free_ship_threshold`.
- THE SYSTEM SHALL tính `phu_phi_lo` = `freshfruit.ship.phu-phi-lo` (20.000 đ, trong `application.yml`) nếu là đơn lô, ngược lại 0. Phụ phí lô không được miễn.
- THE SYSTEM SHALL lấy phí ship = `phi_co_ban` + `phu_phi_lo`; `con_thieu_de_mien_phi` = ngưỡng − tạm tính khi `phi_co_ban` > 0, ngược lại 0.
- THE SYSTEM SHALL trả `giai_thich` một câu, ví dụ "Đơn lẻ: phí 20.000 đ, miễn phí từ 300.000 đ (còn thiếu 45.000 đ)" hoặc "Đơn trên 10 kg: phí vùng 20.000 đ + phụ phí hàng lô 20.000 đ".
- Phụ phí và ngưỡng kg để trong `application.yml` vì `app_settings` chưa có key; không INSERT vào DB.

### 2.9 Thông báo đơn hàng
- COD: lúc đặt báo khách "chờ xác nhận" và báo shop "đơn mới".
- Online: lúc đặt chỉ báo khách hạn thanh toán (giờ Việt Nam). Thanh toán thành công mới báo khách "chờ xác nhận" và báo shop "đơn mới". Thất bại khi đơn còn `pending_payment` và còn hạn: chỉ báo khách "thanh toán lại trước <hạn>". Job hủy quá hạn: chỉ báo khách.
- Khách tự hủy: chỉ báo shop khi hủy từ `pending_confirm` (đơn online chưa trả thì shop chưa từng được báo).

## 3. API

Ghi ở `docs/api/CRMS-API.md`, mục "Giỏ hàng, đặt hàng, thanh toán". Duyệt, từ chối, cấu hình giờ: chỉ chủ shop. Endpoint mới: `GET /api/dat-hang/ngay-giao`. Bỏ `GET /api/dat-hang/khung-gio` (chưa từng làm).

## 4. Dữ liệu

- Ghi: `carts`, `cart_items`, `orders` (`slot_id` = NULL cho đơn mới, `ship_fee_snapshot`), `order_items`, `payment_transactions`, `stock_documents` (`reserve`, `release`), `stock_document_lines`, `app_settings` (`store_open_time`, `store_close_time`). Đọc: `v_current_prices`, `v_zone_effective`, `delivery_slots` (sức chứa và khóa), `orders` (đếm đơn theo ngày), `product_variants`, `weight_units`, `combo_items` (khối lượng), `app_settings` (`free_ship_threshold`, `max_orders_per_slot`, `order_hold_minutes`), `v_stock_by_lot_variant`, `v_order_totals`.
- `order_status_history` do trigger tự ghi. Không đổi schema.
- DB `crms_swp` không có trigger chặn cạnh chuyển trạng thái. Mỗi hàm đổi trạng thái tự cố định trạng thái đi và đến: `UPDATE orders SET status_code = ?, status_reason = ?, status_changed_by = ? WHERE id = ? AND status_code = ?`; 0 dòng thì trả 409.
- `orders` và `order_items` không sửa được sau khi ghi (trigger): mọi số tiền phải đúng ngay lúc INSERT.
- Cấu hình trong `application.yml` (chưa có key `app_settings`): `freshfruit.ship.nguong-lo-kg` = 10, `freshfruit.ship.phu-phi-lo` = 20000.

## 5. Gọi sang người khác

- Hiếu: sau khi đăng nhập thành công gọi `GioHangService.sauDangNhap(guestToken, userId, tuThanhToan)`; giữ đích đến `/thanh-toan` qua các bước đăng ký và OTP. Chưa làm (15/12).
- Khánh: `VoucherService.kiemTra`, `khoaChoDatHang`; `DiemThuongService.tinhDiem`, `truDiemKhiDat`, `hoanDiemKhiHuy`, `tichDiemChoDon`.
- Tấn: `GET /api/ho-so/tuy-chon-giao-hang` vẫn trả `khung_gio`, `dung_khung_gio`; không sửa endpoint này, trang thanh toán bỏ qua các trường đó và lấy ngày từ `GET /api/dat-hang/ngay-giao`.
- Phiếu `reserve`, `release` đang ghi trực tiếp trong `DonHangRepository` thay cho hàm của Tấn (xem Q4).

## 6. Trường hợp biên

- Bấm đặt hai lần: cùng khóa nên chỉ một đơn.
- Hai khách cùng đặt món cuối hoặc chỗ cuối của một ngày: đơn sau chờ khóa các dòng `delivery_slots` rồi bị từ chối (409 `DELIVERY_DATE_FULL` hoặc hết tồn).
- Khách chọn "hôm nay" lúc còn hơn 2 giờ trước giờ đóng cửa nhưng bấm đặt khi đã còn dưới 2 giờ: server kiểm lại lúc đặt, từ chối (400 `ngay_giao`), trang tải lại danh sách ngày.
- Ngày đang chọn hết chỗ giữa lúc tính tạm và đặt: 409 `DELIVERY_DATE_FULL`, trang tải lại danh sách ngày.
- Đơn cũ đặt trước khi bỏ khung giờ vẫn có `slot_id`: vẫn tính vào số đơn của ngày giao, chi tiết đơn vẫn hiện khung giờ.
- Giỏ đổi giữa lúc tính tạm và đặt (vd thêm hàng làm đơn vượt 10 kg): phí lúc đặt tính theo giỏ lúc đặt. Nút Đặt hàng gọi tính tạm trước để số khách thấy khớp số được ghi.
- Giá đổi giữa lúc xem giỏ và đặt: đơn chốt giá hiện hành lúc đặt.
- Hai người cùng duyệt một đơn: người sau nhận 409.
- Khách trả tiền đúng lúc job hủy đơn: bên nào khóa đơn trước thắng; bên sau thấy trạng thái đã đổi (thanh toán sau thì ghi `paid_after_cancel`).
- Cổng báo thành công khi đơn đã qua bước chờ thanh toán bằng đường khác (vd `pending_confirm`, `confirmed`): tạm thời trả 409, không ghi giao dịch, không đổi đơn (`PaymentResult.HanhDong.KHONG_HOP_LE`). Gần như không xảy ra vì mỗi đơn chỉ có một link `created` còn hạn. Cần chốt trước khi nối cổng thật.
- Đơn khách đã tự hủy rồi cổng báo thất bại: không báo "thanh toán lại".
- Đếm ngược trên trình duyệt về 0 trước khi job chạy: nút "Tiếp tục thanh toán" ẩn; nếu khách vẫn gọi API thì server từ chối vì hết hạn.
- Job hủy đơn quá hạn không có người dùng, mà `stock_documents.created_by` bắt buộc: phiếu `release` ghi `created_by` = khách của đơn (giống phiếu `reserve` lúc đặt); `orders.status_changed_by` = NULL (hệ thống).
- Job hủy đơn không chuyển giao dịch `created` của đơn sang `expired`. Tiền về sau khi hủy vẫn đi qua hàm xử lý kết quả và được ghi `success` + `paid_after_cancel`.
- Shop tắt hết khung giờ: sức chứa ngày = `max_orders_per_slot`, vẫn nhận đơn. Khi đó không còn dòng `delivery_slots` để khóa, hai đơn cùng lúc có thể vượt sức chứa 1 đơn (chấp nhận, ghi `shortcut:` trong code).
- Danh sách "Đơn của tôi" không phân trang: tải hết đơn của khách một lần, lọc và tìm ở trình duyệt.

## 7. Ngoài phạm vi

Cổng thanh toán thật (chữ ký, IPN công khai), hoàn tiền và `refunded_outside`, ẩn COD khi giao thất bại nhiều lần, `delivery_failed` (phía giao hàng), mua lại đơn cũ, phân trang "Đơn của tôi", màn chủ shop xử lý giao dịch ngoại lệ (bỏ 15/12; giao dịch vẫn ghi `late_payment`, `paid_after_cancel`, shop xử lý ngoài hệ thống). Làm nếu còn thời gian: job tự hoàn tất đơn sau `auto_complete_after_hours`.

## 8. Câu hỏi còn mở

- Q1: Hiếu đồng ý điểm gọi `sauDangNhap` và cách giữ đích đến qua đăng ký, OTP? Người trả lời: Hiếu.
- Q2: Đã trả lời. `DiemThuongService.tichDiemChoDon` chống tích trùng theo đơn (mỗi đơn một dòng `earn`).
- Q3: Đã trả lời. `GiaoHangService` đặt `payment_status` = `paid` cho đơn COD khi giao thành công (`DonHangLuongTest`).
- Q4: Giữ việc ghi phiếu `reserve`, `release` trong `DonHangRepository` như hiện tại, hay chuyển sang hàm của kho? Người trả lời: Tấn.
- Q5: Chữ "VNPay" còn ở `static/js/shared/don-hang-ui.js` (Tấn, Khánh) và các màn shop-owner `order/don-hang.html`, `payment/ngoai-le-thanh-toan.html`, `static/js/shop-owner/don-hang.js` (Tấn, Hiếu). Đổi thành "FreshFruit Pay (mô phỏng)"? Người trả lời: Tấn.
- Q6: `STATUS` trong `static/js/demo/cua-hang.js` (Ngọc, Hiếu): `pending_confirm` trùng màu với `pending_payment`, thiếu `delivery_failed`. Người trả lời: Ngọc.
- Q7: API vận đơn của Ngọc còn lọc theo khung giờ; đơn mới không còn khung giờ. Người trả lời: Ngọc.
