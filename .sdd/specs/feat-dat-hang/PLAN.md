Status: Implemented

# PLAN: Giỏ hàng, đặt đơn, thanh toán VNPay (feat-dat-hang)

Spec: [SPEC.md](SPEC.md). Việc chia nhỏ: [TASKS.md](TASKS.md).

## 1. ARCHITECTURAL APPROACH

- **Controller → Service → Repository**: controller chỉ nhận request và kiểm `@Valid`, service giữ luật nghiệp vụ, repository chỉ chạy SQL. Lý do: mỗi tầng test riêng được (MockMvc cho quyền, mock repository cho luật).
- **SQL có tham số qua `JdbcClient`** (`?`, không nối chuỗi). Lý do: chống SQL injection và đọc thẳng được câu SQL thật.
- **Trigger DB giữ luật dữ liệu**: `orders`, `order_items` không sửa được sau khi ghi; `order_status_history` do trigger ghi. Lý do: luật nằm ở một chỗ, app không tự tính lại.
- **App ghi sổ kho**: đặt đơn ghi phiếu `reserve`, hủy/từ chối/quá hạn ghi phiếu `release` (`OrderService.reserve`, `release` → `OrderRepository.insertDoc`, `insertDocLine`) trong cùng transaction với đơn. Lý do: tồn kho tính từ sổ, không có cột tồn để lệch.
- **Đổi trạng thái bằng UPDATE có điều kiện** (`WHERE status_code = trạng thái cũ`), 0 dòng thì 409. Lý do: hai người thao tác cùng lúc chỉ một người thắng.
- **Khóa chống trùng (`khoa_chong_trung`)** + UNIQUE `uq_orders_idem`: gửi lại cùng khóa trả đơn cũ; hai lần chạy song song thì lần sau đụng UNIQUE, `OrderController.place` bắt `DuplicateKeyException` và trả đơn của chính khách (`OrderService.donTheoKhoa`). Lý do: bấm Đặt hai lần hoặc mạng gửi lại không tạo hai đơn.
- **Thứ tự khóa khi đặt đơn: giỏ → voucher → người dùng (điểm) → lô**. Khóa giỏ (`CartRepository.khoaGio`, `FOR UPDATE OF c` theo email) là câu đầu tiên của `place`. Lý do: cùng thứ tự thì không deadlock; khóa trước mọi câu đọc vì MySQL REPEATABLE READ chụp ảnh dữ liệu ở câu đọc đầu tiên.
- **VNPay chỉ tin chữ ký**: IPN và trang trả về công khai, kiểm HMAC-SHA512 (`CongVnpay`) trước khi làm gì; một hàm quyết định thuần (`PaymentResult.quyetDinh`) cho mọi kết quả. Lý do: test đủ nhánh không cần DB, và không ai giả được "đã trả".

## 2. COMPONENTS

| Component | Trách nhiệm | File |
|---|---|---|
| CartService | Thêm SKU/combo, đổi số lượng, đổi gói, kiểm tồn và tối đa 99, gộp giỏ sau đăng nhập | `service/cart/CartService.java`, `service/cart/CartMerge.java`, `service/cart/DoiQuyCach.java` |
| CartRepository | SQL giỏ, khóa giỏ khi đặt (`khoaGio`) | `repository/cart/CartRepository.java` |
| CartController | API `/api/gio-hang/**` | `controller/cart/CartController.java` |
| OrderService | Tính tạm, đặt đơn, hủy, quá hạn, mua lại, duyệt/từ chối, ghi phiếu giữ/nhả | `service/order/OrderService.java`, `service/delivery/ShippingFee.java` |
| OrderRepository | SQL đơn, dòng đơn, phiếu kho, khóa lô (`lotsFor`) | `repository/order/OrderRepository.java` |
| OrderController | API `/api/dat-hang/**`, `/api/don-hang/**`; bắt gửi trùng khóa | `controller/order/OrderController.java` |
| OverdueOrderCancelJob | Mỗi phút hủy đơn online quá hạn | `service/order/OverdueOrderCancelJob.java` |
| PaymentService | Tạo giao dịch, URL VNPay, xử lý IPN/trang trả về, đổi sang COD | `service/payment/PaymentService.java`, `service/payment/CongVnpay.java` |
| PaymentResult | Quyết định thuần theo trạng thái đơn, giao dịch, kết quả cổng | `service/payment/PaymentResult.java` |
| PaymentRepository | Khóa đơn/giao dịch, ghi kết quả có điều kiện, `signature_valid` | `repository/payment/PaymentRepository.java` |
| PaymentController | API `/api/thanh-toan/**`, trang `/thanh-toan/vnpay-tra-ve` | `controller/payment/PaymentController.java` |
| VoucherService | Kiểm và khóa voucher khi đặt (`kiemTra`, `khoaChoDatHang`); lượt dùng chỉ đếm đơn có cờ `counts_voucher_usage` (`fn_meta_flag`). Code của develop (Khánh), F4/F5 chỉ gọi | `service/promotion/VoucherService.java`, `repository/promotion/VoucherRepository.java` |
| RewardPointService | Tính, trừ, hoàn, tích điểm | `service/reward/RewardPointService.java` |
| SecurityConfig | Luật công khai cho giỏ khách và VNPay; chỉ CUSTOMER gọi đặt đơn, đơn, thanh toán | `config/SecurityConfig.java` |
| Giao diện giỏ | Trang giỏ, +/-, đổi gói, gộp giỏ | `templates/customer/cart/gio-hang.html`, `static/js/customer/gio-hang.js` |
| Giao diện thanh toán | Tính tạm, đặt đơn, kết quả VNPay | `templates/customer/checkout/thanh-toan.html`, `dat-hang-thanh-cong.html`, `static/js/customer/thanh-toan.js`, `templates/customer/payment/ket-qua-thanh-toan.html`, `static/js/customer/ket-qua-thanh-toan.js` |
| Giao diện đơn của tôi | Danh sách, chi tiết, hủy, mua lại, tiếp tục thanh toán | `templates/customer/order/don-hang.html`, `don-hang-chi-tiet.html`, `static/js/customer/don-hang.js` |
| Gọi API có CSRF | `postJson()` dùng chung | `static/js/main.js` |

## 3. DATA FLOW

- **Thêm giỏ**: `gio-hang.js` → `POST /api/gio-hang/dong` → `CartController` (`@Valid`, 1–99) → `CartService.add` (`checkMax`, `checkStock`) → `CartRepository.upsert`.
- **Đặt đơn**: `thanh-toan.js` → `POST /api/don-hang` → `OrderController.place` → `OrderService.place`: `khoaGio` → khóa chống trùng → voucher → giỏ → tính tiền → `insertOrder`, `insertItem` → trừ điểm → `reserve` (khóa lô, phiếu `reserve`) → xóa giỏ → thông báo.
- **Thanh toán VNPay (IPN)**: VNPay → `GET /api/thanh-toan/vnpay-ipn` → `PaymentService.vnpayBaoKetQua`: chữ ký → khóa giao dịch → số tiền → `PaymentResult.quyetDinh` → `PaymentRepository.ghiKetQua` (`signature_valid = 1`) → `OrderRepository.xacNhanDaThanhToan` → báo shop.
- **Đổi sang COD**: `thanh-toan.js` → `POST /api/thanh-toan/doi-sang-cod` → `PaymentService.doiSangCod` → `dongGiaoDichMo` (giao dịch `expired`) → `OrderRepository.doiSangCod` → báo shop. Tiền VNPay về sau đó: `KHONG_HOP_LE` → ghi `success` + `late_payment`, không đổi đơn.
- **Hủy quá hạn**: `OverdueOrderCancelJob.chay` (mỗi phút) → `OrderService.donQuaHan` → `huyQuaHan` → `OrderRepository.cancelOverdue` → `release` (phiếu `release`) → hoàn điểm → báo khách.

## 4. DEPENDENCIES

1. DB có sẵn: bảng, view `v_current_prices`, `v_order_totals`, trigger (không đổi schema).
2. Repository (`CartRepository`, `OrderRepository`, `PaymentRepository`) dựa trên DB.
3. `VoucherService`, `RewardPointService` (Khánh) và `ShippingFee` dựa trên repository; `OrderService` gọi chúng.
4. `CartService` dựa trên `CartRepository`; `OrderService` đọc giỏ qua `CartRepository`.
5. `PaymentService` dựa trên `PaymentRepository`, `OrderRepository`, `OrderService` (thông báo), `CongVnpay`, `PaymentResult`.
6. Controller dựa trên service; `SecurityConfig` đứng trước mọi controller.
7. JS/template dựa trên API và `postJson()` trong `main.js`.

## 5. RISKS & MITIGATIONS

| Rủi ro | Khả năng | Impact | Cách giảm |
|---|---|---|---|
| Đặt trùng từ 2 tab (cùng giỏ, khác khóa) | Trung bình | Cao: 2 đơn, giữ hàng 2 lần | `khoaGio` là câu đầu tiên của `place`; tab sau chờ rồi thấy giỏ trống (409). Test thứ tự khóa trong `MyOrdersTest`; chưa có test DB đồng thời, cần bấm thử 2 tab |
| Gửi lại cùng khóa song song | Trung bình | Cao: đơn trùng | UNIQUE `uq_orders_idem` + bắt `DuplicateKeyException`, chỉ trả đơn của chính khách (`OrderPlaceRetryTest`) |
| VNPay báo đã trả sau khi đổi COD | Thấp | Cao: mất dấu tiền | Ghi `success` + `late_payment`, không đổi đơn; báo lại thì `02` (`PaymentServiceTest`) |
| Hai khách khác nhau cùng lấy lượt voucher cuối (REPEATABLE READ đọc ảnh cũ sau khi chờ khóa) | Thấp | Trung bình: voucher dùng quá `total_quantity` | `place` chạy READ_COMMITTED, giữ thứ tự khóa giỏ → voucher → người dùng → lô; chưa có test đồng thời chứng minh |
| Voucher bị giữ lượt sau khi hủy, từ chối hoặc giao thất bại | Trung bình | Trung bình: khách không dùng lại được voucher | Develop đếm lượt theo cờ `counts_voucher_usage` trong `lookup_values` (DB local: `cancelled`, `rejected`, `delivery_failed` = false). DB thiếu cờ thì `fn_meta_flag` trả 0 và đơn không tính lượt. `VoucherReuseDbTest` kiểm hủy và từ chối |
| Hết hàng đồng thời (2 khách mua món cuối) | Trung bình | Cao: bán quá tồn | `lotsFor` khóa lô `FOR UPDATE` trước khi đọc tồn; đơn sau 409 |
| Vượt 99 mỗi dòng giỏ | Cao | Thấp | `@Min(1) @Max(99)` ở DTO + `CartService.checkMax` cho mọi đường cộng dồn (`CartStockTest`, `CartDoiGoiTest`) |
| Vai khác CUSTOMER gọi API đặt đơn | Thấp | Trung bình | `hasRole("CUSTOMER")` cho `/api/dat-hang/**`, `/api/don-hang/**`, `/api/thanh-toan/**`, sau luật VNPay công khai (`OrderApiPermissionTest`) |
| Tính tiền đã thu từ giao dịch chưa kiểm chữ ký | Thấp | Cao: hoàn tiền sai | `signature_valid = 1` chỉ ghi sau `dungChuKy`; giả lập để NULL (`PaymentServiceTest`, `HoanTienGiaLapDbTest`) |

## 6. QUESTIONS FOR HUMAN

- `ApiExceptionHandler` dùng chung cả dự án chưa dịch lỗi từ trigger DB sang câu dễ hiểu; khách thấy câu báo chung. Ai sửa, sửa thế nào?
- Dữ liệu VNPay cũ còn `signature_valid` NULL: hoàn tiền và báo cáo không tính là đã thu (trừ dòng giả lập cũ). Có cần sửa dữ liệu cũ không, ai quyết?
- `OrderFlowTest` hỏng ở `DeliveryService.reschedule` (code giao hàng, Ngọc), không phải code đặt đơn. Cần báo Ngọc.
