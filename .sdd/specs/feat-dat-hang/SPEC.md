# Feature: Giỏ hàng, đặt đơn, thanh toán online VNPay, duyệt đơn

Status: Draft (sửa 15/12/2026: ngày giao, phí ship lẻ/lô, đơn của tôi; sửa tiếp 15/12/2026: VNPay thật, ngày giao tự chọn, hạn trả 5 phút, câu báo đóng cửa, giỏ gõ số lượng; chờ duyệt lại) | Author: Long | Reviewer: Tấn | Màn: giỏ hàng, thanh toán, trang thanh toán VNPay, kết quả thanh toán, đặt thành công, đơn của tôi, chi tiết đơn, duyệt đơn, cấu hình giờ mở cửa (sửa 15/12/2026 tối: bỏ giờ mở cửa và ngày giao, thêm Mua lại, đơn quá hạn hủy ngay khi khách mở trang)

## 1. Bối cảnh

Khách (kể cả chưa đăng nhập) chọn hàng vào giỏ. Muốn đặt đơn phải đăng nhập; giỏ khách được chuyển hoặc gộp vào giỏ tài khoản. Khách chọn địa chỉ, voucher, điểm và trả COD hoặc online; khách **không chọn ngày giao** hay khung giờ, cửa hàng sắp xếp giao sau khi duyệt (mục 2.4). Thanh toán online qua **VNPay** (sandbox khi dev); kết quả từ IPN và ReturnUrl đều đi qua một hàm xử lý duy nhất, có kiểm chữ ký. Chủ shop duyệt hoặc từ chối đơn. Đặt đơn giữ tồn theo lô có hạn dùng gần nhất.

## 2. Acceptance Criteria

### 2.1 Giỏ hàng
- WHEN khách thêm SKU hoặc combo vào giỏ THE SYSTEM SHALL lưu `cart_items` với `unit_price_when_added` = giá hiện hành, cộng dồn nếu đã có (tối đa 99).
- IF SKU ngừng bán hoặc chưa có giá THEN THE SYSTEM SHALL trả HTTP 409.
- WHEN mở giỏ THE SYSTEM SHALL trả giá lúc thêm, giá hiện tại, tồn khả dụng và báo dòng đổi giá hoặc ngừng bán; WHEN khách chấp nhận giá mới THE SYSTEM SHALL cập nhật `unit_price_when_added` về giá hiện tại.
- IF thêm vào giỏ hoặc đổi số lượng làm dòng vượt tồn khả dụng THEN THE SYSTEM SHALL trả HTTP 409 ("Sản phẩm tạm hết hàng." hoặc "Chỉ còn N sản phẩm trong kho.") và không ghi giỏ (`CartService.checkStock`). Giỏ không giữ hàng; tồn được kiểm lại và giữ lúc đặt đơn.
- WHEN khách gõ số lượng hoặc bấm +/- THE SYSTEM SHALL nhận số nguyên 1–99; số khác thì báo và trả về số cũ.
- WHEN khách bấm xóa một dòng THE SYSTEM SHALL hỏi xác nhận trước khi xóa.
- WHEN mở giỏ mà một dòng SKU có biến thể khác cùng sản phẩm nặng hơn, đơn giá không cao hơn (vd đang khuyến mãi gói 12 kg 200.000 đ, gói 10 kg 210.000 đ), đủ tồn và tổng tiền sau đổi (tính cả phụ phí lô, mục 2.8) không cao hơn THE SYSTEM SHALL hỏi "Có sản phẩm cùng loại gói 12 kg đang giảm còn 200.000 đ. Quý khách có muốn mua thêm hay đổi sang gói 12 kg không?" (không khuyến mãi thì "chỉ 200.000 đ"), chọn gói nặng nhất, với 3 lựa chọn Mua thêm, Đổi, Từ chối (thêm 17/12, Long theo góp ý leader).
- WHEN khách bấm "Mua thêm" THE SYSTEM SHALL thêm 1 gói mới vào giỏ như thêm hàng thường, giữ nguyên dòng cũ.
- WHEN khách bấm "Đổi" THE SYSTEM SHALL xét lại điều kiện trên rồi bỏ dòng cũ, cộng cùng số gói vào dòng gói mới theo giá hiện hành; IF không còn lợi (hết khuyến mãi, hết tồn) THEN THE SYSTEM SHALL trả 409 và trang giỏ tải lại. WHEN khách bấm "Từ chối" THE SYSTEM SHALL giữ nguyên giỏ và ẩn câu hỏi của dòng đó tới hết phiên.
- Mỗi biến thể là một dòng giỏ riêng (gói 10 kg và gói 12 kg là hai dòng); thêm lại biến thể đã có thì cộng số lượng vào dòng đó.

### 2.2 Giỏ khách và gộp giỏ
- WHEN khách chưa đăng nhập thêm hàng THE SYSTEM SHALL tạo giỏ theo `carts.guest_token` (cookie `ff_guest`, hạn 7 ngày, `HttpOnly`).
- WHEN khách chưa đăng nhập bấm thanh toán THE SYSTEM SHALL chuyển tới đăng nhập, rồi sau khi đăng nhập thành công gộp giỏ khách vào giỏ tài khoản và mở trang thanh toán.
- WHEN đăng nhập thành công mà giỏ khách có hàng và giỏ tài khoản trống (gồm tài khoản vừa đăng ký) THE SYSTEM SHALL chuyển giỏ khách sang tài khoản, không hỏi.
- WHEN đăng nhập không đi từ nút thanh toán, giỏ khách và giỏ tài khoản đều có hàng THE SYSTEM SHALL hỏi khách "Gộp vào giỏ của bạn" hay "Bỏ giỏ tạm".
- WHEN gộp THE SYSTEM SHALL cộng số lượng dòng trùng (tối đa 99), thêm dòng khác, rồi xóa giỏ khách và cookie. WHEN bỏ THE SYSTEM SHALL xóa giỏ khách và cookie, giữ nguyên giỏ tài khoản.
- IF khách đóng hộp thoại mà không chọn THEN THE SYSTEM SHALL giữ giỏ khách và hỏi lại khi mở trang giỏ hàng.
- IF khách bắt đầu từ nút thanh toán rồi rẽ sang đăng ký THEN THE SYSTEM SHALL đưa khách về trang thanh toán sau khi kích hoạt và đăng nhập.

### 2.3 Giờ mở cửa (bỏ 15/12, Long)
- Cửa hàng nhận đơn mọi lúc: không còn giờ mở, đóng cửa, không còn mã `STORE_CLOSED`, không còn trang "Giờ mở cửa" của chủ shop. `app_settings.store_open_time`, `store_close_time` không còn đọc.

### 2.4 Tính tạm và đặt đơn
- WHEN khách tính tạm THE SYSTEM SHALL trả tạm tính, phí ship (mục 2.8) kèm `loai_don`, `phi_co_ban`, `phu_phi_lo`, `giai_thich`, giảm voucher, giảm điểm và tổng, không ghi gì. Trang thanh toán gọi lại mỗi khi khách đổi địa chỉ, voucher, điểm hoặc giỏ.
- WHEN khách đặt đơn với giỏ khác rỗng, địa chỉ của mình THE SYSTEM SHALL trong một transaction: tạo đơn, ghi dòng đơn, trừ điểm, ghi phiếu `reserve` theo lô hạn gần nhất, xóa giỏ.
- THE SYSTEM SHALL ghi đơn COD ở `pending_confirm`; đơn online ở `pending_payment` với `payment_due_at` = giờ đặt + `freshfruit.thanh-toan.han-phut` (mặc định 5 phút; không còn đọc `app_settings.order_hold_minutes`).
- THE SYSTEM SHALL tính lại phí ship theo giỏ lúc đặt và ghi vào `orders.ship_fee_snapshot`.
- THE SYSTEM SHALL chia tổng giảm (voucher + điểm) xuống từng dòng theo tỷ lệ thành tiền (làm tròn xuống tới đồng), phần lẻ còn lại rải lần lượt từ dòng đầu vào dòng còn chỗ (`OrderService.chiaGiam`); ghi vào `order_items.net_paid_snapshot` = thành tiền − phần được chia, `discount_snapshot` = 0. Tổng `net_paid_snapshot` các dòng = tạm tính − giảm voucher − giảm điểm.
- **Ngày giao** (bỏ 15/12, Long): khách không chọn và trang không hiện ngày giao; cửa hàng sắp xếp giao sau khi duyệt. `orders.delivery_date` (NOT NULL) ghi ngày đặt theo giờ Việt Nam, `slot_id` = NULL; không còn sức chứa ngày, không còn `DELIVERY_DATE_FULL`. Lô xuất theo FEFO, chỉ lấy lô còn hạn tới ngày đặt.
- IF tồn khả dụng không đủ cho một dòng THEN THE SYSTEM SHALL không tạo đơn và báo tên sản phẩm (HTTP 409).
- WHEN gửi lại cùng `khoa_chong_trung` THE SYSTEM SHALL trả đơn đã tạo, không tạo thêm.
- THE SYSTEM SHALL khóa theo thứ tự giỏ của khách → voucher → người dùng (điểm) → lô hàng để hai đơn cùng lúc không dùng lố lượt voucher, điểm hay tồn, và hai tab cùng đặt từ một giỏ thì tab sau thấy giỏ trống (409 "Giỏ hàng đang trống."). Khóa giỏ đi đầu để giữ thứ tự khóa; READ_COMMITTED (xem place) lo việc đọc dữ liệu mới.
- THE SYSTEM SHALL chạy đặt đơn ở mức cô lập READ COMMITTED (`OrderService.place`): kết nối mặc định là REPEATABLE READ, đọc theo ảnh chụp ở câu đọc đầu nên sau khi chờ khóa voucher, hai khách khác nhau vẫn thấy lượt cũ và cùng lấy lượt voucher cuối.

### 2.5 Thanh toán online qua VNPay
- WHEN khách bấm thanh toán cho đơn `pending_payment` còn hạn THE SYSTEM SHALL tạo `payment_transactions` (`gateway_code` = `vnpay`, mã tự sinh, `status` = `created`, `amount` = tổng đơn, `expires_at` = `payment_due_at`) và mở trang "Thanh toán VNPay".
- WHEN khách bấm "Thanh toán qua VNPay" THE SYSTEM SHALL tạo URL VNPay 2.1.0 ký HMAC-SHA512 bằng `VNPAY_HASH_SECRET` (`vnp_Amount` = tổng × 100, `vnp_TxnRef` = mã giao dịch bỏ dấu `-`, `vnp_ExpireDate` = `payment_due_at` giờ VN) rồi chuyển khách sang VNPay. IF chưa cấu hình `VNPAY_TMN_CODE` hoặc `VNPAY_HASH_SECRET` THEN THE SYSTEM SHALL trả 409 kèm câu cho khách.
- Mã TMN và HashSecret chỉ để trong biến môi trường hoặc `application-local.yml`, không commit.
- WHEN VNPay gọi IPN (`GET /api/thanh-toan/vnpay-ipn`) hoặc đưa khách về ReturnUrl (`GET /thanh-toan/vnpay-tra-ve`) THE SYSTEM SHALL kiểm chữ ký, mã giao dịch, số tiền rồi qua cùng hàm xử lý kết quả. IPN trả `RspCode` theo VNPay (`97` sai chữ ký, `01` không thấy, `04` sai tiền, `02` đã xử lý, `00` xong, `99` lỗi).
- WHEN VNPay báo thành công (`vnp_ResponseCode` = `00` và `vnp_TransactionStatus` = `00`) THE SYSTEM SHALL: giao dịch `success`, đơn `pending_payment → pending_confirm`, `payment_status` = `paid`.
- WHEN VNPay báo thất bại THE SYSTEM SHALL đặt giao dịch `failed`, đơn giữ nguyên chờ tới hạn; khách tạo link mới bằng nút "Tiếp tục thanh toán" khi còn hạn.
- IF thanh toán thành công tới khi đơn đã hủy hoặc quá hạn THEN THE SYSTEM SHALL ghi giao dịch `success` với `exception_code` = `paid_after_cancel` (đơn đã hủy) hoặc `late_payment` (quá hạn), không mở lại đơn.
- WHEN cùng một kết quả được báo lại THE SYSTEM SHALL không xử lý lần hai.
- THE SYSTEM SHALL cho trang kết quả chỉ đọc trạng thái, không ghi DB.
- WHILE đơn `pending_payment` còn hạn THE SYSTEM SHALL hiện đếm ngược tới `payment_due_at` ở trang thanh toán VNPay, trang kết quả, danh sách và chi tiết "Đơn của tôi". Đếm ngược chạy ở trình duyệt; server vẫn quyết định hết hạn.

### 2.6 Hủy đơn quá hạn
- WHEN đơn online quá `payment_due_at` vẫn `pending_payment` THE SYSTEM SHALL (job mỗi phút) chuyển `cancelled` với lý do "Thanh toán quá hạn" (`OrderRepository.LY_DO_QUA_HAN`), nhả hàng, hoàn điểm, `payment_status` = `expired`, và báo khách cùng câu đó. Không báo shop.
- WHEN khách mở danh sách hoặc chi tiết đơn THE SYSTEM SHALL hủy ngay (như job) các đơn online quá hạn của khách, để không còn đơn "Chờ thanh toán" không trả được; trang đang mở mà hết giờ thì tự tải lại.

### 2.7 Đơn của tôi và duyệt đơn
- WHEN khách mở "Đơn của tôi" THE SYSTEM SHALL liệt kê đơn của khách (mới nhất trước), mỗi dòng có mã đơn, ngày đặt, các món (`mon`), tổng tiền, phương thức thanh toán, badge trạng thái, lý do khi đã hủy; lọc theo trạng thái (chỉ hiện trạng thái khách đang có đơn, kèm số đơn) và tìm theo mã đơn ở trình duyệt, không phân trang.
- WHEN khách bấm "Mua lại" ở đơn `cancelled`, `rejected`, `delivery_failed`, `delivered` hoặc `completed` THE SYSTEM SHALL cho các món của đơn vào giỏ tài khoản theo giá hiện tại (cộng dồn, tối đa 99, không quá tồn khả dụng), bỏ qua món ngừng bán hoặc hết hàng và báo khách, rồi mở thẳng trang thanh toán; nếu giỏ còn dòng ngừng bán, vượt tồn hay cần hỏi gộp giỏ thì mở trang giỏ để khách sửa trước (`POST /api/don-hang/{id}/mua-lai`). Đơn đang xử lý trả 409.
- Danh sách Đơn hàng của tôi chỉ gồm đơn của chính tài khoản; không gom đơn của tài khoản khác theo SĐT (bỏ 16/12, Long).
- WHEN khách mở chi tiết đơn THE SYSTEM SHALL hiện danh sách món (dòng combo kèm các món thành phần, không hiện ô SKU trống), tạm tính, phí ship, giảm voucher, giảm điểm, tổng, người nhận, địa chỉ, phương thức và trạng thái thanh toán, lịch sử trạng thái.
- WHILE đơn online `pending_payment` còn hạn THE SYSTEM SHALL hiện nút "Tiếp tục thanh toán" kèm đếm ngược ở cả danh sách và chi tiết; hết hạn thì ẩn nút.
- WHEN khách hủy đơn `pending_payment` hoặc `pending_confirm` THE SYSTEM SHALL chuyển `cancelled`, ghi lý do, nhả hàng, hoàn điểm. IF đơn đã `confirmed` trở đi THEN THE SYSTEM SHALL từ chối (HTTP 409).
- WHEN chủ shop duyệt đơn `pending_confirm` THE SYSTEM SHALL chuyển `confirmed`. WHEN từ chối THE SYSTEM SHALL bắt buộc lý do, chuyển `rejected`, nhả hàng, hoàn điểm.
- THE SYSTEM SHALL chỉ tính vào lượt dùng voucher (tổng lượt và lượt mỗi khách) các đơn có trạng thái mang cờ `counts_voucher_usage` = true trong `lookup_values.meta` (`fn_meta_flag`, hằng `VoucherRepository.TINH_LUOT`). Code đếm lượt là của develop (voucher, Khánh); F4/F5 chỉ gọi `VoucherService.kiemTra`, `khoaChoDatHang`. Theo DB local: tính lượt `pending_payment`, `pending_confirm`, `confirmed`, `picking`, `shipped_out`, `delivering`, `delivered`, `completed`; không tính `cancelled`, `rejected`, `delivery_failed`, nên khách dùng lại được voucher của các đơn này.
- WHEN khách xác nhận đã nhận đơn `delivered` THE SYSTEM SHALL chuyển `completed` và tích điểm một lần cho đơn.
- THE SYSTEM SHALL chỉ cho khách xem và thao tác đơn của chính mình (HTTP 404 với đơn của người khác).

### 2.8 Phí giao hàng
- THE SYSTEM SHALL coi đơn là **đơn lô** (`loai_don` = `lo`) khi tổng khối lượng hàng trong đơn ≥ `freshfruit.ship.nguong-lo-kg` (30 kg, trong `application.yml`); còn lại là **đơn lẻ** (`le`). Khối lượng một dòng = số lượng × `product_variants.quantity` × `weight_units.factor_to_kg` (g quy về kg); dòng combo tính theo các biến thể thành phần × số lượng combo.
- THE SYSTEM SHALL tính `phi_co_ban` = 15.000 đ cố định cho mọi đơn, mọi vùng (`ShippingFee.PHI_CO_DINH`; 17/12, Long). Không có miễn phí giao hàng: `ship_fee`, `free_ship_threshold` của vùng và `app_settings.free_ship_threshold` không còn đọc, để khuyến mãi không làm đơn đắt hơn vì tụt dưới ngưỡng.
- THE SYSTEM SHALL tính `phu_phi_lo` = `freshfruit.ship.phu-phi-lo` (20.000 đ, trong `application.yml`) nếu là đơn lô, ngược lại 0.
- THE SYSTEM SHALL lấy phí ship = `phi_co_ban` + `phu_phi_lo`.
- THE SYSTEM SHALL trả `giai_thich` một câu, ví dụ "Đơn lẻ: phí giao hàng 15.000 đ." hoặc "Đơn từ 30 kg: phí giao hàng 15.000 đ + phụ phí hàng lô 20.000 đ".
- Phụ phí và ngưỡng kg để trong `application.yml` vì `app_settings` chưa có key; không INSERT vào DB.

### 2.9 Thông báo đơn hàng
- COD: lúc đặt báo khách "chờ xác nhận" và báo shop "đơn mới".
- Online: lúc đặt chỉ báo khách hạn thanh toán (giờ Việt Nam). Thanh toán thành công mới báo khách "chờ xác nhận" và báo shop "đơn mới". Thất bại khi đơn còn `pending_payment` và còn hạn: chỉ báo khách "thanh toán lại trước <hạn>". Job hủy quá hạn: chỉ báo khách.
- Khách tự hủy: chỉ báo shop khi hủy từ `pending_confirm` (đơn online chưa trả thì shop chưa từng được báo).

## 3. API

Ghi ở `docs/api/CRMS-API.md`, mục "Giỏ hàng, đặt hàng, thanh toán". Duyệt, từ chối: chỉ chủ shop. Endpoint mới: `POST /api/don-hang/{id}/mua-lai`. Đã bỏ (15/12): `GET /api/dat-hang/ngay-giao`, `GET/PUT /api/quan-tri/cau-hinh/gio-mo-cua`. Bỏ `GET /api/dat-hang/khung-gio` (chưa từng làm).

## 4. Dữ liệu

- Ghi: `carts`, `cart_items`, `orders` (`slot_id` = NULL cho đơn mới, `ship_fee_snapshot`), `order_items`, `payment_transactions`, `stock_documents` (`reserve`, `release`), `stock_document_lines`. Đọc: `v_current_prices`, `v_zone_effective`, `product_variants`, `weight_units`, `combo_items` (khối lượng). Không còn đọc `app_settings.free_ship_threshold` (mục 2.8) và `order_hold_minutes` (hạn trả lấy từ `freshfruit.thanh-toan.han-phut`). Đọc tiếp: `v_stock_by_lot_variant`, `v_order_totals`.
- `order_status_history` do trigger tự ghi. Không đổi schema.
- DB `crms_swp` không có trigger chặn cạnh chuyển trạng thái. Mỗi hàm đổi trạng thái tự cố định trạng thái đi và đến: `UPDATE orders SET status_code = ?, status_reason = ?, status_changed_by = ? WHERE id = ? AND status_code = ?`; 0 dòng thì trả 409.
- `orders` và `order_items` không sửa được sau khi ghi (trigger): mọi số tiền phải đúng ngay lúc INSERT.
- Cấu hình trong `application.yml` (chưa có key `app_settings`): `freshfruit.ship.nguong-lo-kg` = 30, `freshfruit.ship.phu-phi-lo` = 20000.

## 5. Gọi sang người khác

- Hiếu: sau khi đăng nhập thành công gọi `CartService.sauDangNhap(guestToken, userId, tuThanhToan)`: đã làm, `SecurityConfig.dangNhapThanhCong` gọi. Giữ đích đến `/thanh-toan` qua các bước đăng ký và OTP: xem Q1.
- Khánh: `VoucherService.kiemTra`, `khoaChoDatHang`; `RewardPointService.tinhDiem`, `truDiemKhiDat`, `hoanDiemKhiHuy`, `tichDiemChoDon`.
- Tấn: `GET /api/ho-so/tuy-chon-giao-hang` vẫn trả `khung_gio`, `dung_khung_gio`; không sửa endpoint này, trang thanh toán bỏ qua các trường đó.
- Phiếu `reserve`, `release` đang ghi trực tiếp trong `OrderRepository` thay cho hàm của Tấn (xem Q4).

## 6. Trường hợp biên

- Bấm đặt hai lần: cùng khóa nên chỉ một đơn.
- Hai khách cùng đặt món cuối: đơn sau chờ khóa lô rồi bị từ chối (409 hết tồn).
- Voucher mỗi khách 1 lượt, khách hủy đơn, shop từ chối hoặc giao thất bại rồi đặt lại: dùng lại được, vì trạng thái đó có `counts_voucher_usage` = false. Đơn vẫn giữ `voucher_id` và `voucher_discount` (đơn không sửa được), chỉ câu đếm bỏ qua nó. Đổi cờ trong `lookup_values` là đổi hành vi, không cần sửa code.
- Đơn cũ đặt trước khi bỏ khung giờ vẫn có `slot_id`, `delivery_date` theo ngày khách chọn: giữ nguyên, các màn giao hàng của nhóm vẫn đọc được.
- Khách vừa trả tiền đúng lúc trang hủy đơn quá hạn: UPDATE có điều kiện nên chỉ một bên thắng, như job.
- Giỏ đổi giữa lúc tính tạm và đặt (vd thêm hàng làm đơn vượt 30 kg): phí lúc đặt tính theo giỏ lúc đặt. Nút Đặt hàng gọi tính tạm trước để số khách thấy khớp số được ghi.
- Giá đổi giữa lúc xem giỏ và đặt: đơn chốt giá hiện hành lúc đặt.
- Hai người cùng duyệt một đơn: người sau nhận 409.
- Khách trả tiền đúng lúc job hủy đơn: bên nào khóa đơn trước thắng; bên sau thấy trạng thái đã đổi (thanh toán sau thì ghi `paid_after_cancel`).
- Cổng báo thành công khi đơn đã qua bước chờ thanh toán bằng đường khác (vd khách đã trả VNPay rồi bấm "Đổi sang COD", đơn đã `pending_confirm`): ghi giao dịch `success` + `exception_code` = `late_payment` như tiền về muộn, không đổi đơn, IPN trả `00` (`PaymentResult.HanhDong.KHONG_HOP_LE`). Shop đối soát ngoài hệ thống.
- IPN và trang trả về VNPay đã kiểm chữ ký đúng ghi `payment_transactions.signature_valid` = 1 (mọi kết quả, kể cả `late_payment`, `paid_after_cancel`, `failed`); giả lập thất bại (`giaLap`, không có chữ ký) để NULL; chữ ký sai không ghi gì (RspCode `97`). Vì vậy hoàn tiền và báo cáo doanh thu tính tiền đã thu của giao dịch VNPay thật (`success`, không có `exception_code`, `signature_valid` = 1).
- Đơn khách đã tự hủy rồi cổng báo thất bại: không báo "thanh toán lại".
- Đếm ngược trên trình duyệt về 0 trước khi job chạy: nút "Tiếp tục thanh toán" ẩn; nếu khách vẫn gọi API thì server từ chối vì hết hạn.
- Job hủy đơn quá hạn không có người dùng, mà `stock_documents.created_by` bắt buộc: phiếu `release` ghi `created_by` = khách của đơn (giống phiếu `reserve` lúc đặt); `orders.status_changed_by` = NULL (hệ thống).
- Job hủy đơn không chuyển giao dịch `created` của đơn sang `expired`. Tiền về sau khi hủy vẫn đi qua hàm xử lý kết quả và được ghi `success` + `paid_after_cancel`.
- Shop tắt hết khung giờ: sức chứa ngày = `max_orders_per_slot`, vẫn nhận đơn. Khi đó không còn dòng `delivery_slots` để khóa, hai đơn cùng lúc có thể vượt sức chứa 1 đơn (chấp nhận, ghi `shortcut:` trong code).
- Danh sách "Đơn của tôi" không phân trang: tải hết đơn của khách một lần, lọc và tìm ở trình duyệt.

## 7. Ngoài phạm vi

Đã làm, không còn ngoài phạm vi: cổng VNPay thật (ký HMAC-SHA512, IPN và trang trả về công khai, kiểm chữ ký; mục 2.5) và hoàn tiền thủ công (chủ shop duyệt, chuyển khoản ngoài hệ thống rồi nhập chứng từ, đơn thành `refunded_outside`; `RefundService`, `/api/quan-tri/hoan-tien`, không mô tả trong spec này).

Ngoài phạm vi: ẩn COD khi giao thất bại nhiều lần, `delivery_failed` (phía giao hàng), phân trang "Đơn của tôi", màn chủ shop xử lý giao dịch ngoại lệ (bỏ 15/12; giao dịch vẫn ghi `late_payment`, `paid_after_cancel`, shop xử lý ngoài hệ thống). Làm nếu còn thời gian: job tự hoàn tất đơn sau `auto_complete_after_hours`.

## 8. Câu hỏi còn mở

- Q1: Hiếu đồng ý điểm gọi `sauDangNhap` và cách giữ đích đến qua đăng ký, OTP? Người trả lời: Hiếu.
- Q2: Đã trả lời. `RewardPointService.tichDiemChoDon` chống tích trùng theo đơn (mỗi đơn một dòng `earn`).
- Q3: Đã trả lời. `GiaoHangService` đặt `payment_status` = `paid` cho đơn COD khi giao thành công (`DonHangLuongTest`).
- Q4: Giữ việc ghi phiếu `reserve`, `release` trong `OrderRepository` như hiện tại, hay chuyển sang hàm của kho? Người trả lời: Tấn.
- Q5: Đã chốt 15/12/2026: dùng VNPay thật, giao diện ghi "Thanh toán VNPay". Chữ "FreshFruit Pay" không còn ở màn của Long. Cần Tấn, Khánh, Hiếu xem lại chữ ở `static/js/shared/don-hang-ui.js` và các màn shop-owner của mình nếu còn ghi "mô phỏng".
- Q6: `STATUS` trong `static/js/demo/cua-hang.js` (Ngọc, Hiếu): `pending_confirm` trùng màu với `pending_payment`, thiếu `delivery_failed`. Người trả lời: Ngọc.
- Q7: API vận đơn của Ngọc còn lọc theo khung giờ; đơn mới không còn khung giờ. Người trả lời: Ngọc.
