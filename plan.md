# plan.md — Việc đang làm

## Chia lại package Java theo luồng (21/12/2026, TanPTH)
- [x] Giữ chia theo tầng, chia folder con theo luồng trong 5 tầng `controller`, `service`, `repository`, `entity`, `dto` (209 class main, 103 file test). `config/` và `util/` giữ nguyên. Danh sách luồng: `AGENTS.md` mục 2.
- [x] Class và member trước đây cùng package nay gọi chéo luồng nên thêm `public`: `ShippingFee`, `DeliveryAddressCatalog`, `StorefrontStock`, `StockCostReconciliation`, vài controller, `CongVnpay`, `CartRepository`, `VoucherService`, `OrderService.LOI_COD_VUOT/hanIso`, `OrderFlowTest`.
- [x] `mvn clean verify`: biên dịch sạch; 12 test DB lỗi, cả 12 cũng lỗi ở code gốc (DB dùng chung, số lỗi đổi theo lần chạy). Chưa chứng minh được 100%.
- [ ] Chạy lại `mvn verify` khi DB ổn định, rồi mở PR. Chưa commit. `tools/demo/DemoData.java` đã sửa import nhưng chưa biên dịch.
- [ ] Các luồng đoán, nhóm xác nhận: `DoiQuyCach` ở `cart`, `ShippingFee` ở `delivery`, `SalesSettingsRepository` ở `shop`, `ReturnToStock*` ở `inventory`.
- Các mục bên dưới còn ghi đường dẫn cũ (ví dụ `service/PaymentService`); đối chiếu tên class, folder luồng nằm sau tầng.

## Điểm thưởng: trả điểm khi hoàn đơn, chặn hạng ảo (18/12/2026, Khánh)
- [x] Chủ shop cộng điểm cho khách đang âm: `RewardPointService.dieuChinhDiem` chỉ chặn khi trừ làm số dư âm.
- [x] Giao thất bại (`delivery_failed`) hoặc hoàn hết tiền (`refunded_outside`): `thuHoiDiemKhiHoanTat` trả lại điểm đã dùng qua `hoanDiemKhiHuy`; hoàn một phần giữ nguyên. Thu hồi earn và trả điểm chạy độc lập, mỗi phần chống trùng riêng.
- [x] Chặn hạng ảo: `RewardPointRepository.diemXetHang` trừ các `adjust` âm có `order_id` (điểm thu hồi do hoàn đơn).
- [x] Sửa SPEC `feat-loyalty-tiers`, `docs/api/CRMS-API.md`; test `RewardPointServiceTest`; `mvn verify -DexcludedGroups=db` qua, JS 126/126.
- [ ] Chạy `RewardPointRepositoryDbTest` (test DB mới, tự hoàn tác) khi mạng vào được Railway; lần này cổng DB bị chặn nên chưa chạy. Chưa chạy `/ponytail-review branch`.

## Long: sửa lỗi review F4/F5 giỏ hàng, đặt đơn, thanh toán (17/12/2026)
- [x] Voucher: dùng cách đếm lượt của develop (`VoucherRepository.TINH_LUOT`, `fn_meta_flag(..., 'counts_voucher_usage')`); bản sửa 8 câu đếm của Long đã bỏ khi merge. DB local: `cancelled`, `rejected`, `delivery_failed` không tính lượt. Test `VoucherReuseDbTest`. Đã sửa SPEC 2.7, mục 6, PLAN, TASKS T028, `docs/srs-f4f5/sections.md` theo.
- [x] VNPay báo đã trả khi đơn đã qua bước chờ trả (vd khách đổi sang COD): ghi giao dịch `success` + `late_payment`, không đổi đơn (`PaymentService.xuLy`). Trước đây không ghi gì nên mất dấu tiền.
- [x] IPN/trang trả về VNPay đã kiểm chữ ký ghi `signature_valid = 1` (`PaymentRepository.ghiKetQua`); giả lập để NULL. Hoàn tiền và báo cáo doanh thu nay tính tiền VNPay thật. `HoanTienGiaLapDbTest` chuyển sang IPN có chữ ký như `OrderFlowTest`.
- [x] Mỗi dòng giỏ tối đa 99: `@Max(99)` ở `CartItemRequest`, `AddComboToCartRequest`; `CartService.checkMax` ở thêm, thêm combo, đổi số lượng, đổi gói (409).
- [x] Chỉ vai CUSTOMER gọi `/api/dat-hang/**`, `/api/don-hang/**`, `/api/thanh-toan/**` (sau luật VNPay công khai, `SecurityConfig`).
- [x] Gửi lại cùng khóa chống trùng chạy song song: `OrderController.place` bắt `DuplicateKeyException` ngoài transaction, trả đơn của chính khách (`OrderService.donTheoKhoa`); khóa của người khác giữ 409.
- [x] Đặt đơn khóa giỏ trước (`CartRepository.khoaGio`, thứ tự giỏ → voucher → người dùng → lô): hai tab cùng đặt thì tab sau thấy giỏ trống. Bỏ `@Transactional` thừa ở `muaLai`.
- [x] SPEC feat-dat-hang sửa chữ cho khớp code (giỏ chặn vượt tồn, chia phần lẻ, lý do quá hạn, ngày giao, phí ship, tên class, thứ tự khóa, mục 6, mục 7).
- [x] Test qua: PaymentServiceTest, PaymentResultTest, HoanTienGiaLapDbTest, CartStockTest, CartMergeTest, CartDoiGoiTest, MyOrdersTest, OrderApiPermissionTest, OrderPlaceRetryTest (mới), OrderMultiLotTest, LoginCartMergeTest, QuyenApiThanhToanTest, Refund*, KhieuNaiLuongTest.
- [ ] `OrderFlowTest` còn hỏng ở `delivery.start()` (code giao hàng, Ngọc); phần giỏ, đặt đơn, gửi lại cùng khóa qua. `RevenueReportDbTest` hỏng từ trước: test gọi `giaLap("thanh_cong")` mà `giaLap` chỉ nhận `that_bai` (`PaymentService.giaLap`), không phải do thiếu dữ liệu Railway.
- [ ] Báo người phụ trách báo cáo doanh thu chuyển `RevenueReportDbTest` sang IPN có chữ ký như `ipnDaTra` trong `HoanTienGiaLapDbTest`.
- [x] Sửa theo review lượt cuối: `khoaGio` khóa theo email và là câu đầu tiên của `place` (REPEATABLE READ chụp ảnh ở câu đọc đầu tiên, đọc user trước khóa thì tab sau vẫn thấy giỏ cũ); test đổi gói vượt 99; bỏ luật thừa `GET /api/don-hang/*/hoan-tien` ở `SecurityConfig`.
- [ ] Bấm thử 2 tab cùng đặt từ một giỏ trên localhost: tab sau phải báo "Giỏ hàng đang trống." (chưa có test DB đồng thời vì test DB tự hoàn tác).
- [ ] Bỏ qua: lỗi trigger vẫn báo câu chung vì `ApiExceptionHandler` dùng chung cả dự án. Chưa test đồng thời thật trên DB, chưa thử trình duyệt, chưa chạy `/ponytail-review branch`.

## Thu hồi điểm khi hoàn hàng/hoàn tiền (17/12/2026)
- [x] Thu hồi toàn bộ `earn` của đơn bằng `adjust` âm khi kho nhận hàng hoàn hoặc shop hoàn tất chuyển tiền; hoàn một phần cũng thu hồi toàn bộ, cho số dư âm, giữ nguyên điểm xét hạng và chặn dùng điểm khi số dư âm.
- [x] Không tích `earn` nếu đơn đã có khoản hoàn tiền hoàn tất; cập nhật giao diện điểm và tài liệu. Unit Java 37/37, JS 9/9, cú pháp JS và `git diff --check` đạt.
- [x] Sửa fixture `complaintCase` trong `RefundServiceTest` để truyền `RewardPointService` mới vào constructor; `mvn -o -Dtest=RefundServiceTest test` biên dịch 99 test source và chạy 7/7 test thành công.
- [ ] `RefundFlowTest` chưa chạy được trên `crms_new2`: DB local thiếu lookup `shipments.returning` và event `compensation`; không tự sửa lookup/schema DB.
## Sửa các lỗi nghiệp vụ voucher còn lại (17/12/2026, Khánh)
- [x] Kho voucher hiện ngày hết hạn theo giờ Việt Nam (`kho-voucher.js`), không cắt ngày UTC.
- [x] Chủ shop xem và sửa được `so_lan_toi_da_moi_khach` (DTO, PATCH, form sửa); `setMaxUsesPerCustomer` ghi đè khi đã có.
- [x] Lưu lý do cấp voucher bồi thường vào `app_settings` (`voucher_compensation_reason_{id}`), trả `ly_do_boi_thuong` và hiện trên màn chủ shop.
- [x] Voucher riêng xác định bằng `vouchers.recipient_user_id` (ghi khi tạo); voucher bồi thường cũ chưa có cột này vẫn nhận người nhận từ `customer_vouchers`. Voucher công khai đã có người lưu không còn hiện "Riêng"; voucher công khai số lượng 1 không bị người lưu đầu tiên chiếm. Không sửa voucher riêng sang số lượng khác 1. DB hiện không có voucher riêng cũ cần chuyển dữ liệu.
- [x] Test: VoucherRepositoryDbTest 8, ShopVoucherServiceTest 21 (thêm 2), JS 114. `mvn verify` 516 test, chỉ còn 13 lỗi có sẵn ở 5 lớp hoàn tiền/báo cáo/tồn kho. Đã ghi `docs/api/CRMS-API.md`.

## Sửa voucher phía khách: trạng thái theo giờ và lượt mỗi khách (17/12/2026, Khánh)
- [x] `VoucherRepository.congKhai`, `khoCuaKhach` trả `status_code` tính theo giờ (cùng thứ tự với `ShopVoucherDto.tu`): voucher đặt lịch đã tới giờ hiện là `active`, voucher quá hạn hiện là `ended`.
- [x] Hai truy vấn trên trả thêm `con_luot_cua_toi` (khách chưa dùng hết `so_lan_toi_da_moi_khach`).
- [x] `kho-voucher.js`, `thanh-toan.js`: chỉ coi là dùng được khi `con_luot_cua_toi`; kho ghi rõ "Bạn đã dùng hết lượt".
- [x] Mở rộng `VoucherRepositoryDbTest` (5 test, 3 test mới fail trên code cũ); test voucher Java 46/46, JS 114/114. Ghi `docs/api/CRMS-API.md`.

## Dọn sau review voucher (17/12/2026, Khánh)
- [x] Gom điều kiện `counts_voucher_usage` (9 chỗ) thành hằng `VoucherRepository.TINH_LUOT`. Không đổi kết quả SQL.
- [x] Sửa dòng giải thích trong modal thống kê (`static/js/shop-owner/voucher.js`): không tính đơn hủy, bị từ chối, giao thất bại.

## Sửa lỗi voucher: lịch phát và đơn hủy (17/12/2026, Khánh)
- [x] Voucher `scheduled` đã tới giờ bắt đầu: khách thấy, lưu và dùng được (VoucherRepository.congKhai, apDungDuoc). Không thêm job, không sửa schema.
- [x] Lượt đã dùng và tổng giảm chỉ đếm đơn có cờ `counts_voucher_usage` (giống view `v_voucher_usage`): đơn hủy, bị từ chối, giao thất bại trả lại lượt.
- [x] Test DB `VoucherRepositoryDbTest` (tự hoàn tác) cho cả hai lỗi, đã xác nhận fail khi bỏ phần sửa. `mvn verify`: 509 test, 13 lỗi ở 5 lớp (StockCostReconciliationDbTest, HoanTienGiaLapDbTest, RefundFlowTest, RevenueReportDbTest, StorefrontProductDbTest) có sẵn trên develop do dữ liệu/cấu hình DB máy Khánh, không liên quan voucher.
- [x] Chạy `/ponytail-review branch`: Ship, 2 góp ý nhỏ đã xử lý ở mục trên.

## Thông báo khách hàng và chọn nhanh khuyến mãi trên Hieu (17/12/2026, Hiếu)
- [x] Đưa chuông và số chưa đọc sang trái Tài khoản. Thu gọn danh sách và chi tiết trên giao diện khách, giữ thao tác đọc và các liên kết liên quan.
- [x] Thêm chọn tất cả biến thể đủ điều kiện hoặc chỉ các biến thể đang hiện. Giữ giảm riêng và lọc lại khi đổi giờ.
- [x] Rà soát trên Hieu. Maven verify ngoài nhóm db qua 444 test, Node qua 137 test ở hai múi giờ. Thử Chrome với dữ liệu giả từ 320 đến 1366 px, gồm thông báo dài, đánh dấu đọc và chọn biến thể hàng loạt.

## Khuyến mãi chung theo sự kiện trên Hieu (17/12/2026, Hiếu)
- [x] Đồng bộ đặc tả và API. Dùng app_settings cho từng cặp sự kiện và biến thể, giữ nguyên lịch cũ và schema.
- [x] Tạo và sửa theo nhóm trong một giao dịch, kiểm tra trùng lịch theo sản phẩm, dùng cùng giá với cửa hàng và giỏ. Cập nhật form chọn quả và màn danh sách sự kiện. Kiểm thử quyền, giá, tồn và thời gian.
- [x] Rà soát thay đổi trên Hieu. Maven verify theo CI qua 444 test ngoài nhóm db. Chạy riêng 2 test MySQL chỉ đọc của PromotionScopeDbTest. Node qua 133 test ở hai múi giờ. Chrome dùng dữ liệu giả kiểm tra tạo, sửa giờ và bố cục từ 320 px. Chưa ghi thử vào MySQL thật.

## Gộp PR #50 từ origin/develop vào Hieu (17/12/2026, Hiếu)
- [x] Gộp `89f9998` vào `3d02457`. Giữ lịch sử plan của hai bên, đặt mục Sắp diễn ra sau Sản phẩm khuyến mãi trên trang chủ mới. Giữ nguyên controller của Hiếu và nhận các route đánh giá từ develop.
- [x] Giữ 8 file giao diện và test giỏ hàng, thanh toán, voucher từ Hieu vì PR #50 đưa chúng về bản `35f006d`. Chạy lại test cũ phát hiện và xác nhận đã khắc phục 4 lỗi về vượt tồn, trần COD, đổi phương thức và giới hạn điểm.
- [x] Rà soát ponytail-review branch, kiểm tra route và ID trang chủ. Maven verify JDK 25 ngoài nhóm db qua 432 test. Node qua 130 test tại Asia/Ho_Chi_Minh và America/Los_Angeles. Chưa thử DB thật hoặc trình duyệt.

## Gộp origin/develop vào Hieu (17/12/2026, Hiếu)
- [x] Gộp `origin/develop` (`db21813`) vào `Hieu` (`0c8559e`). Giữ lịch sử hai nhánh trong plan và giữ tự cập nhật giá trong khuyen-mai.js. Hai controller của Hiếu giữ nguyên. Danh sách và thao tác lưu khuyến mãi cùng loại lô tạm dừng bán theo develop.
- [x] Rà soát ponytail-review branch. Maven verify với JDK 25 loại nhóm db qua 413 test, Node qua 113 test ở cả múi giờ máy và America/Los_Angeles. Chưa thử trên DB thật hoặc trình duyệt. Truy vấn tồn kho mới cần cột `lots.sales_paused` theo hướng dẫn import của nhóm.

## Tồn kho khi đặt khuyến mãi trên Hieu (17/12/2026, Hiếu)
- [x] Dùng cùng điều kiện lô đủ bán cho danh sách và lúc lưu. Chặn tạo, sửa khi không có hàng, vẫn cho xóa lịch tương lai hoặc kết thúc lịch đang chạy.
- [x] Bỏ chọn sự kiện khỏi form và yêu cầu lưu. Giữ dữ liệu các lịch cũ và màn Chiến dịch riêng.
- [x] Rà soát ponytail-review branch. Maven verify loại nhóm DB qua 375 test, kiểm tra riêng phạm vi shop trên MySQL bằng SELECT qua 1 test và Node qua 93 test. Chưa thử ghi trên MySQL hoặc mở trình duyệt thật.

## Tên và quyền gỡ khuyến mãi theo quy cách (17/12/2026, Hiếu)
- [x] Đối chiếu màn Shop Owner, quyền ghi, giá theo SKU và schema hiện có. Chốt giảm theo đồng, thêm tên, chỉ xóa trước giờ bắt đầu, lịch đang chạy chỉ được kết thúc sớm và giữ lịch sử.
- [x] Soạn [đặc tả](.sdd/specs/feat-product-promotions/SPEC.md) và [API](docs/api/product-promotions.md). Theo yêu cầu của Hiếu, triển khai trực tiếp trên `Hieu` theo [kế hoạch](.sdd/specs/feat-product-promotions/PLAN.md), giữ nguyên schema.
- [x] Thêm tên và tìm kiếm, nút xác nhận theo thời gian, kiểm tra shop của tài khoản, khóa và đối chiếu phiên bản lịch. Khi tạo lịch kế tiếp, giữ bản cũ trong `app_settings`. Không đổi giá đã ghi vào đơn.
- [x] Rà soát ponytail-review branch. JDK 25 chạy `mvn -o verify -DexcludedGroups=db` qua 373 test. Chạy riêng `PromotionScopeDbTest` trên MySQL chỉ SELECT và 92 test Node đều qua. Chưa kiểm thử ghi vào MySQL hoặc thao tác trên trình duyệt thật.

## Triển khai ba thay đổi khuyến mãi trên Hieu (17/12/2026)
- [x] Trang chủ hiển thị quy cách sắp giảm, giá dự kiến và giờ bắt đầu. Đến giờ tải lại giá từ máy chủ.
- [x] Khuyến mãi của Shop Owner hiển thị hạn gần nhất, xếp trước và lọc hàng cận hạn, chọn sự kiện tùy ý. Đã kiểm tra lô đủ bán, quyền và lịch cũ.
- [x] Rà soát ponytail-review branch. Qua 369 test Java với Maven verify loại nhóm db và 92 test JavaScript. Chưa kiểm tra với MySQL hoặc trình duyệt thật. Giữ nguyên luồng voucher, đơn hàng, kho và schema.

## Mở rộng khuyến mãi theo quy cách (17/12/2026, Hiếu)
- [x] Bổ sung vào bản nháp ngày giờ bắt đầu ở trang chủ Customer. Shop Owner thấy hạn gần nhất của từng quy cách, hàng cận hạn xếp trước khi phân trang và sự kiện có sẵn để chọn hoặc bỏ trống.
- [x] Đối chiếu giá theo SKU, trang chủ, đơn hàng, lô, voucher và thông báo trên develop tại 35f006d.
- [x] Soạn đặc tả và API cho phần độc lập gồm tạm dừng, tiếp tục và báo trước ưu đãi. Kiểm tra lịch cũ, biên thời gian và quyền truy cập.
- [x] Hiếu chọn giữ nguyên DB. Khi có giới hạn suất, báo lượng còn được mua và yêu cầu khách chỉnh số lượng.
- [x] Hiếu chọn tạm dừng, tiếp tục và mục Sắp diễn ra có nút Nhắc tôi theo từng ưu đãi. Chỉ nhắc người đã bấm. Tách giới hạn suất, lịch sử, thống kê và giữ đích danh lô khỏi đợt này.
- [x] Rà soát theo mẫu đặc tả và ponytail-review branch. Đối chiếu quyền, ràng buộc giá, thời gian, tương thích lịch cũ, người nhận, chống trùng, điều kiện đủ bán của lô và lựa chọn sự kiện. Các câu hỏi cần Long, Tấn xác nhận chỉ thuộc đợt sau.
- [ ] Bản nháp tổng thể còn chờ duyệt. Phạm vi đã làm trực tiếp theo yêu cầu trên Hieu ghi ở mục trên. Tạm dừng, tiếp tục và Nhắc tôi vẫn là đề xuất.

## Chức năng đánh giá sản phẩm (16/12/2026)
- [x] Chuẩn bị migration SQL và công cụ kiểm tra/áp dụng idempotent (`tools/db/20261216-reviews-order-product.sql`, `tools/db/UpdateReviewsSchema.java`) tái sử dụng bảng `reviews`: thêm `order_id`, `product_id`, `moderated_at`, backfill an toàn từ `order_items`/`product_variants`, kiểm tra dữ liệu trùng/không tương thích trước khi đặt `UNIQUE (order_id, product_id)` và index; chưa chạy lên DB Railway dùng chung theo yêu cầu, không dùng JPA `ddl-auto=update`.
- [x] Backend (`CreateReviewRequest`, `ReviewRepository`, `ReviewService`, `ReviewController`, `OrderRepository`, `OrderService`, `SecurityConfig`, `ManagementPageController`): khách đánh giá đơn `completed` với dòng mua lẻ (chặn combo, sai chủ đơn, sao ngoài 1..5 hoặc không nguyên, nội dung > 500 ký tự sau trim, trùng `(order_id, product_id)` kể cả khác biến thể trong cùng đơn và khi đã bị Shop ẩn); API công khai phân trang 10 dòng/trang không lộ email/SĐT; API quản trị chỉ `SHOP_OWNER` phân trang/lọc và ẩn (cần lý do)/hiện lại có CSRF.
- [x] Frontend: thêm nút/nhãn và modal đánh giá ở `/don-hang-cua-toi/{id}` (`don-hang-chi-tiet.html`, `don-hang.js`), mục "Đánh giá sản phẩm" công khai ở `/san-pham/{id}` (`san-pham-chi-tiet.html`, `guest/danh-gia-san-pham.js`, quy đổi giờ `Asia/Ho_Chi_Minh`), và màn quản lý `/shop-owner/danh-gia` (`layout/admin.html`, `shop-owner/review/danh-gia.html`, `shop-owner/danh-gia.js`).
- [x] Cập nhật tài liệu API/DB (`docs/api/CRMS-API.md`, `docs/DB/database.md`, `docs/DB/HUONG-DAN-IMPORT-SCHEMA.md`) và kiểm thử đơn vị + MockMvc + Node JS không đụng DB Railway.

## Xóa toàn bộ sản phẩm theo yêu cầu (16/12/2026)
- [x] Kiểm tra chỉ đọc: 36 sản phẩm, 35 biến thể, 35 lịch sử giá; chưa có lô/kho/đơn, nhưng có 1 phiếu nhập (1 dòng hàng) và 1 combo (2 thành phần) đang tham chiếu sản phẩm. Tài khoản hiện có 24.
- [x] Sao lưu riêng C:/Users/Admin/.codex/product-delete-backup-20261216-2123/full-backup.sql: 55 bảng, 459 dòng; checksum SHA-256 và số INSERT từng bảng khớp. Tham chiếu cần xác nhận phạm vi riêng: phiếu nhập #4 PM-261216-26A414 (dòng #4, Quýt Tươi #37, 100kg, chưa kiểm), combo #1 DBS (2 thành phần). Chưa xóa dữ liệu; cần người dùng đồng ý xóa kèm chứng từ/combo trước khi xóa cứng toàn bộ sản phẩm.
- [x] Người dùng xác nhận "xóa tất cả đi" sau khi nêu rõ phiếu nhập và combo. Đã xóa đúng 215 dòng: 36 sản phẩm, 35 biến thể, 35 giá, 36 ảnh, 68 mùa, 2 thành phần combo, combo DBS, dòng phiếu nhập và phiếu PM-261216-26A414. Các bảng cart_items/campaign_products vốn trống vẫn trống, không có cấu hình sản phẩm cần xóa. Lần đầu chủ động dừng trước khi xóa vì có giao dịch khác, sau khi giao dịch kết thúc đã thực hiện thành công.
- [x] Fingerprint tất cả dữ liệu ngoài phạm vi khớp backup: giữ 24 tài khoản, 4 danh mục, nhà cung cấp/nhà màng/voucher/điểm và toàn bộ cấu hình. DDL/trigger không đổi, FK đã bật lại và kiểm tra không có orphan. Đăng nhập chủ shop trên chính localhost:8080, GET /api/quan-tri/san-pham và /api/san-pham đều HTTP 200 trả []; đã xác nhận sản phẩm thực sự bằng 0. Bản sao lưu và nhật ký xóa nằm riêng ngoài Git, không sửa code ứng dụng. Các máy khác cần tắt freshfruit.demo-accounts để không tự tạo lại hàng mẫu khi khởi động.

## Bổ sung lots.sales_paused theo xác nhận người dùng (16/12/2026)
- [x] Người dùng xác nhận "bổ sung đi"; kiểm tra cột chưa có rồi chạy tools/db/UpdateLotSalesPaused.java --apply. Railway hiện có lots.sales_paused TINYINT(1) NOT NULL DEFAULT 0. Đối chiếu trước/sau: users=23, products=35, lots=0, orders=0, không đổi số dòng và không tạo/xóa dữ liệu nghiệp vụ.
- [x] Kiểm tra trực tiếp build hiện tại trên loopback cổng 8081, tắt demo/lịch chạy: /api/trang-chu HTTP 200 trả danh_muc/san_pham/khuyen_mai, /api/san-pham HTTP 200 trả []; không còn lỗi thiếu cột/409. Cấu hình local vẫn demo-accounts=false, không đọc/in bí mật. Đã cập nhật tình trạng migration trong hướng dẫn import. Chưa thao tác bật bán/nhập kho hay đặt đơn thật; không chạy lại toàn bộ test DB.

## Sửa voucher công khai không hiện trong checkout (17/12/2026)
- [x] Bổ sung `status_code` vào response voucher công khai để checkout nhận diện voucher active; `SalesListRepositoryTest` 2/2 qua và API live trả `CVX12332` active, đủ điều kiện checkout với giỏ 28.000đ.

## Gộp develop mới sau a93e262 (16/12/2026)
- [x] Fetch các nhánh; develop có 12 commit mới tới aac487f (PR #43), main không có commit mới. Tạo nhánh dự phòng backup/ngoc-before-develop-20261216-a93e262 và bắt đầu merge vào future/ngoc.
- [x] Giải quyết hai file xung đột: giữ cả lịch sử plan và bổ sung đồng thời dependency điểm thưởng mới/khung khiếu nại vào MyOrdersTest; giữ màn xuất kho–giao hàng và hạn khiếu nại hiện tại.
- [x] Maven verify loại DB qua 399 test Java, Node qua 104 test JS với TZ=America/Los_Angeles, diff --check sạch. Cấu hình local vẫn ignored và Spring nhận demo-accounts=false. Kiểm tra chỉ đọc thấy Railway thiếu lots.sales_paused, không tự sửa DB hoặc tạo lại demo. Đã bổ sung bước migration vào hướng dẫn import; code kho/đặt hàng mới cần áp dụng tools/db/20261216-lot-sales-paused.sql trước khi dùng. Chưa kiểm thử toàn bộ DB/UI sau merge.
- [x] Bản gộp đã sẵn sàng cho merge commit và push thường lên future/ngoc; giữ nhánh dự phòng, kiểm chứng HEAD/remote trong bước xuất bản cuối.

## Gộp main và đẩy nhánh cá nhân (16/12/2026)
- [x] Fetch origin/main và origin/future/ngoc; main đã là tổ tiên của HEAD, git merge origin/main trả Already up to date, không có xung đột. Giữ toàn bộ thay đổi local, không đẩy lên main/develop.
- [x] Tự rà soát bản gộp theo ponytail: quyền sở hữu đơn, mốc khiếu nại theo server, UTC/VN, chặn phản hồi cũ/nhấn xuất trùng, luồng xuất/phân công/bàn giao riêng; sửa tiêu chí QR cũ trong spec cho khớp yêu cầu đã bỏ QR. Maven verify loại DB qua 372 test Java, 96 test JS với TZ=America/Los_Angeles, diff --check sạch. Cấu hình local vẫn ignored; bản sao lưu tài khoản nằm ngoài repo. Không chạy lại test DB trên Railway vừa dọn; SQL đã kiểm cấu trúc nhưng chưa thử phục hồi trên MySQL trống.
- [x] Đóng gói 44 file đã kiểm tra để xuất bản lên future/ngoc; cấu hình local và bản sao lưu riêng không được stage. Bước xuất bản chỉ cập nhật nhánh cá nhân bằng push thường, đối chiếu HEAD local/remote ở cuối tác vụ.

## Dọn dữ liệu Railway để test lại, giữ tài khoản (16/12/2026)
- [x] Sao lưu riêng đầy đủ cấu trúc và 1.970 dòng của 55 bảng vào C:/Users/Admin/.codex/railway-reset-backup-20261216-1918/full-backup.sql (ngoài Git, chứa dữ liệu tài khoản riêng tư). Kiểm checksum SHA-256, số INSERT từng bảng, bỏ cột generated khỏi INSERT và đặt trigger sau dữ liệu khi phục hồi. Chưa thử phục hồi vào một MySQL độc lập. Người dùng yêu cầu rõ xóa dữ liệu nghiệp vụ Railway; không xóa tài khoản, phân quyền hoặc thay logic trigger.
- [x] Dọn trống 45 bảng nghiệp vụ gồm catalog/kho/đơn/thanh toán/giao hàng/khiếu nại/canh tác; giữ users/user_roles/roles/shops/lookup_values/weight_units/plant_types/delivery_zones/delivery_slots và 19 cấu hình nền để vẫn tạo sản phẩm/địa chỉ/đơn mới được; xóa 20 marker/khuyến mãi/cấu hình gắn dữ liệu cũ. Tổng xóa 1.749 dòng, còn 221 dòng tài khoản/dữ liệu nền.
- [x] Fingerprint toàn bộ dữ liệu tài khoản và các bảng giữ nguyên khớp bản sao lưu: 23 users, 8 roles, 23 user_roles. Đối chiếu DDL không đổi (55 bảng, 18 view, 8 routine, 23 trigger), kiểm tất cả khóa ngoại không có orphan, bật lại foreign_key_checks. Không gỡ/bỏ qua logic trigger.
- [x] Thêm freshfruit.demo-accounts=false vào YAML document cuối cấu hình local (không đọc/in bí mật, file vẫn Git-ignored), xác minh Spring nhận false. Chạy server kiểm tra tạm cổng 8081: 4 tài khoản khách/chủ shop/kho/giao hàng đăng nhập và mở màn hình được; API đơn/khiếu nại/vận đơn/chờ xuất đều []; báo cáo doanh thu/giá vốn/tổn thất/lãi lỗ bằng 0. Dừng đúng server tạm và kiểm kê lại: cả 45 bảng vẫn trống. Máy khác bật demo-accounts vẫn có thể tạo lại hàng mẫu khi khởi động; không commit/push thay đổi local.

## Xuất cấu trúc Railway để chia sẻ (16/12/2026)
- [x] Đọc trực tiếp MySQL Railway 9.7.4, xuất docs/DB/freshfruit-schema-20261216.sql UTF-8 không BOM: 55 bảng, 18 view, 7 function, 1 procedure, 23 trigger; nguồn không có event. Không sửa DB nguồn, không xuất dữ liệu hoặc thông tin đăng nhập.
- [x] Kiểm đủ 104 CREATE, thứ tự phụ thuộc view và 31 cặp delimiter; giữ cột mới/khóa ngoại/CHECK, bỏ DEFINER/tên schema nguồn và bộ đếm AUTO_INCREMENT để import vào DB trống tự chọn. Có docs/DB/HUONG-DAN-IMPORT-SCHEMA.md, ghi rõ cần dữ liệu nền riêng và chưa thử import trên MySQL trống độc lập. Kiểm tra tĩnh và git diff --check qua; chưa commit/push.

## Cập nhật Git và giữ thay đổi local (16/12/2026)
- [x] Sao lưu toàn bộ thay đổi và file mới vào stash trước khi fast-forward future/ngoc từ bfea8a5 tới develop 37edfec (PR #39, 8 commit mới).
- [x] Khôi phục thay đổi local; hợp nhất plan.md, trang quản lý và menu: giữ chi tiết tồn kho/khuyến mãi/voucher mới, màn giao hàng gộp, hạn khiếu nại và việc bỏ đánh giá. Giữ stash dự phòng, không push.
- [x] Bản gộp cuối qua Maven verify loại nhóm DB: 372 test Java, 96 test JS, diff --check sạch. Ghép thêm dependency khiếu nại vào hai test checkout mới của develop. HTTP thật kiểm khuyến mãi/voucher, giao hàng gộp/link cũ, thông tin hạn khiếu nại, phép tính báo cáo và 404 các màn đánh giá đều qua. Cấu hình VNPay local vẫn được Git bỏ qua; chưa chạy toàn bộ nhóm DB hoặc kiểm trực quan mobile, không commit/push các thay đổi local.
## Sửa lỗi biên dịch MyOrdersTest (16/12/2026)
- [x] Cập nhật test checkout theo constructor `VoucherService` và record `VoucherApDung` mới. `mvn -o -Dtest=MyOrdersTest test` qua (5 test); `mvn -o verify -DexcludedGroups=db` qua (384 test).

## Hiện thời hạn khuyến mãi cố định cho khách (16/12/2026, Hiếu)
- [x] Thay đếm ngược bằng giờ và ngày kết thúc theo giờ Việt Nam trên trang chủ, danh sách và chi tiết sản phẩm. Hẹn cập nhật giá tại mốc hết hạn.
- [x] Kiểm tra hiển thị qua ngày, nhiều hạn khác nhau và giá sau khi hết hạn. Giữ nguyên luồng giỏ hàng, thanh toán và voucher.
- [x] Đã rà soát bằng ponytail-review branch. Qua 90 test JavaScript và 365 test Java với Maven verify loại nhóm DB. Chưa kiểm tra trực quan trên trình duyệt.

## Tách Khuyến mãi và Voucher cho Shop Owner (16/12/2026, Hiếu)
- [x] Tách đường dẫn, menu và giao diện. Trang Khuyến mãi hiển thị sản phẩm theo quy cách, giá và lịch giảm. Trang Voucher giữ nguyên thao tác mã giảm giá.
- [x] Chuyển form khuyến mãi từ Biến thể và giá sang trang riêng, dùng lại API hiện có. Kiểm tra phân quyền, bộ lọc, sửa và gỡ lịch.
- [x] Rà soát bằng ponytail-review branch. Logic voucher giữ nguyên. Maven verify qua 365 test Java ngoài nhóm DB, Node qua 89 test JS. Chưa kiểm tra trực tiếp bằng trình duyệt hoặc MySQL.

## Hồ sơ, địa chỉ, mô tả và giá khuyến mãi (16/12/2026, Hiếu)
- [x] Thu gọn hồ sơ, xếp form địa chỉ dùng chung theo tỉnh/thành phố, phường/xã, số nhà và đường. Đưa mô tả lên gần tên sản phẩm.
- [x] 354 test Java ngoài nhóm DB, 82 test JS qua. Đã rà soát form ở hồ sơ và thanh toán, mô tả ở chi tiết.
- [x] Hiếu yêu cầu triển khai trực tiếp bằng code, Long đồng ý dùng giá khuyến mãi. Mỗi SKU có một cấu hình theo shop trong `app_settings` như giá vốn tối đa. Không sửa schema, giá gốc, chiến dịch hay voucher.
- [x] Chủ shop đặt số đồng giảm và lịch trên màn biến thể. Dùng cùng phép tính theo đồng hồ server cho danh sách, chi tiết, giỏ, mua lại, tính tạm và chốt giá đơn.
- [x] Hiển thị mục khuyến mãi và đếm ngược ở trang chủ. Tự cập nhật và báo khi hết hạn trong giỏ và thanh toán. Giữ quy cách được chọn khi mở trang chi tiết.
- [x] Đã rà soát nhánh bằng ponytail-review branch, kiểm tra quyền, CSRF, voucher, giá chốt đơn và thời điểm hết hạn. Maven verify loại nhóm DB qua 363 test Java, Node qua 87 test JavaScript và git diff --check không báo lỗi.
- Chưa chạy trên MySQL thật hoặc kiểm tra trực quan trên trình duyệt do công cụ trình duyệt mất kết nối. Không thay đổi DB hoặc file SQL.

## Sửa giao diện cửa hàng cho khách (16/12/2026, Hiếu)
- [x] Bỏ giờ nhận đơn ở trang chủ, API và chân trang. Test mô phỏng tính tiền và đặt COD lúc 23 giờ 30 theo giờ Việt Nam đã qua.
- [x] Sửa ảnh chi tiết sản phẩm và combo, giữ ô “Chưa có ảnh” nếu thiếu ảnh. Hiển thị một dòng hàng tồn kho theo SKU, ẩn hạn dùng và bỏ thông tin lặp.
- [x] Rà soát bằng ponytail-review branch. 81 test JavaScript và 353 test Java qua với Maven verify loại nhóm DB. Chưa kiểm tra trực quan do công cụ trình duyệt mất kết nối.

## Gỡ tính năng đánh giá sản phẩm (16/12/2026)
- [x] Gỡ hai route/màn khách và chủ shop, menu/nút, script demo không còn nơi dùng và test riêng của đánh giá; giữ các thay đổi giao hàng và hạn khiếu nại đang có. Dọn CSS chỉ dùng cho demo đã bỏ.
- [x] Importer không còn tạo đánh giá/phản hồi/ẩn; cập nhật lời gọi DTO xuất kho không QR để importer biên dịch với code hiện tại. Dọn mô tả API/lộ trình; tài liệu schema ghi bảng legacy không còn dùng, không xóa bảng/dữ liệu DB dùng chung và không chạy importer.
- [x] Maven verify loại nhóm DB: 351 test Java qua, 84 test JS qua; importer biên dịch qua. HTTP thực tế: hai màn và script đánh giá trả 404; đơn hàng không còn nút, khiếu nại/API và giao hàng vẫn 200. Không còn tham chiếu đánh giá sản phẩm trong src/main hoặc tools/demo. Chưa chạy toàn bộ nhóm DB/kiểm trực quan mobile; chưa commit/push.

## Thời hạn khiếu nại trên trang chi tiết đơn hàng `/don-hang-cua-toi/{id}` (16/12/2026)
- [x] Tái sử dụng nguồn tính thời hạn trong `KhieuNaiRepository`/`KhieuNaiService` (`complaint_window_hours`, mốc `delivered` đầu tiên trong `order_status_history`, giữ nguyên với `completed`, điều kiện biên `NOW(3) <= han_khieu_nai`), bổ sung khối `khieu_nai` vào `GET /api/don-hang/{id}` (`OrderService.detailForCustomer` -> `KhieuNaiService.thongTinChoDon`) trả ISO UTC có `Z`, giữ kiểm tra sở hữu 404, không ghi/đổi trạng thái khi đọc.
- [x] Hiển thị khối `Thời hạn khiếu nại` dưới `Giao hàng và thanh toán` trên `/don-hang-cua-toi/{id}` theo `Asia/Ho_Chi_Minh` (`DH.thoiDiemVn`), đồng bộ nút `Khiếu nại đơn này` theo backend, xử lý đủ trường hợp chưa giao / còn hạn / hết hạn / hủy-từ chối-giao thất bại / thiếu mốc `delivered` / hàng đã có khiếu nại, giữ danh sách và link xem khiếu nại đã gửi, tự cập nhật khi hết hạn trên trang và khi quay lại tab (`visibilitychange`).
- [x] Cập nhật `docs/api/CRMS-API.md` và bổ sung test (`KhieuNaiWindowTest`, `MyOrdersTest`, `KhieuNaiLuongTest`, `gio-viet-nam.test.cjs`, `don-hang-chi-tiet.test.cjs`): `mvn -o verify -DexcludedGroups=db` qua 350/350 test; `KhieuNaiLuongTest,OrderFlowTest` qua 11/11 test DB rollback; `node --test src/test/js/*.test.*` (`TZ=America/Los_Angeles`) qua 85/85 test; `git diff --check` và kiểm tra quy ước giao diện sạch. Chưa kiểm trực quan trên trình duyệt thật hoặc chạy toàn bộ các test `@Tag("db")` khác ngoài `KhieuNaiLuongTest` và `OrderFlowTest`; chưa commit/push.

## Gộp xuất kho vào xử lý giao hàng (16/12/2026)
- [x] Gộp hàng đợi confirmed, xem phiếu nhặt và xác nhận xuất vào /staff/giao-hang (dùng chung với màn chủ shop), giữ API/transaction xuất kho hiện tại. Xuất thành công chuyển nhóm Chờ bàn giao để phân công và xác nhận riêng.
- [x] Sắp mọi danh sách theo orders.created_at DESC, orders.id DESC; thêm nhóm chờ xuất/chờ bàn giao/đang giao/hoàn kho/hoàn tất, giữ tìm kiếm và thao tác hiện có. Hiển thị thời điểm đặt theo giờ Việt Nam; chặn tải danh sách/phiếu nhặt cũ ghi đè phản hồi mới.
- [x] /staff/xuat-kho cũ redirect /staff/giao-hang, giữ ?don= để mở phiếu nhặt; menu kho chỉ còn một mục Xuất kho và giao hàng. Giữ file cũ để tương thích lịch sử, không thay schema/CSRF/trạng thái nghiệp vụ.
- [x] Maven verify loại DB: 345 test Java qua; 80 test JS qua (thêm 3 ca gộp/sắp mới/nhấn trùng/lỗi). DeliveryQueueDbTest chỉ đọc DB: 1 test qua. Smoke HTTP bằng staff xác nhận 9 đơn chờ xuất, 34 vận đơn xếp mới trước, link cũ redirect đúng; không xuất đơn thật trong kiểm tra. Chưa kiểm trực quan trên điện thoại; chưa commit/push.

## Lấy code mới và cấu hình VNPay local (16/12/2026)
- [x] Fast-forward future/ngoc tới develop bfea8a5 (PR #36), nhận tích hợp VNPay và cập nhật canh tác; không có xung đột.
- [x] Đã thêm hai giá trị VNPay người dùng cung cấp vào application-local.yml (Git bỏ qua, không tracked), giữ cấu hình hiện có. Khởi tạo Spring riêng xác minh thuộc tính khớp yêu cầu và tự kiểm chữ ký thành công; không gọi thanh toán bên ngoài. Maven verify loại nhóm DB: 344 test Java qua; 77 test JS qua. Chưa thử giao dịch VNPay thực tế hoặc chạy toàn bộ nhóm DB; chỉ plan.md thay đổi ngoài file local.
## Voucher theo hạng thành viên (16/12/2026)
- [x] Người dùng xác nhận nội dung SPEC/API local đã được duyệt và là nguồn triển khai; file SPEC vẫn hiển thị Draft/untracked trên nhánh `agent/loyalty-tiers`.
- [x] Người dùng duyệt kế hoạch; SPEC local được xác nhận là nguồn chuẩn để triển khai.
- [x] Thêm `RewardPointService.hangThanhVien(userId)` và test mốc 0/500/1.000/2.000. `mvn -o verify -DexcludedGroups=db` qua: 361 test, 0 lỗi.
- [x] Lưu/đọc danh sách hạng, kiểm tra đầu vào, hiển thị API shop và đánh dấu voucher bồi thường qua `app_settings`; test create/update và bồi thường.
- [x] `mvn -o verify -DexcludedGroups=db` qua: 365 test, 0 lỗi.
- [x] Lọc kho/danh sách phát hành; kiểm tra hạng khi lưu và checkout, giữ quyền voucher cũ/riêng/bồi thường; `mvn -o verify -DexcludedGroups=db` qua sau task 3.
- [x] Form chủ shop chọn nhiều hạng, không chọn/đủ hạng là dùng chung, giữ cấu hình khi sửa; hiển thị phạm vi và nhãn bồi thường. Thêm 4 JS test mục tiêu.
- [x] Đối chiếu acceptance criteria; `mvn -o verify -DexcludedGroups=db` qua (372 test Java), `node --test src/test/js/*.test.cjs` qua (68 test), syntax checks và `git diff --check` đều qua. Nhóm DB chưa chạy.

## Hạng thành viên theo điểm (16/12/2026)
- [x] Cấu hình ngưỡng/hệ số bốn hạng trên màn Shop Owner; điểm xét hạng và “Đã tích lũy” lấy tổng `earn` trọn đời; khách thấy hạng, hệ số và điểm xét hạng ở trang Điểm thưởng.
- [x] Khi đơn hoàn tất, áp dụng hệ số theo hạng trước khi ghi điểm, làm tròn xuống; khóa khách trong transaction để tuần tự hóa các lần cộng điểm, không hồi tố sổ điểm.
- [x] Sửa mốc `min` lệch `step` ở hai ô tiền để các giá trị tròn (bội số 1.000đ và 100đ) được nhập; thêm assertion UI test.
- [x] Test: `mvn -o verify -DexcludedGroups=db` (360 test Java), `node --test src/test/js/*.test.cjs` (64 test JS), `node --check` cho hai script và `git diff --check` đều qua. Chưa kiểm UI trực tiếp trên trình duyệt; chưa chạy nhóm test DB.

## Long: gộp develop lần 2 vào LongDB (16/12/2026)
- [x] Nhận báo cáo doanh thu, đối soát giá vốn, sửa giá vốn `insertDocLine`, gợi ý tìm kiếm và nhãn 24/24 ở trang chủ, chân trang từ develop.
- [x] Giữ quyết định của Long: không có màn cấu hình giờ bán, không kiểm tra đóng cửa khi đặt, không ngày giao. Xóa lại `StoreHoursController`, `DeliveryDate`, `cau-hinh-ban-hang.js` và test của chúng; test 24/24 trong `StoreHoursTest` chỉ còn phần đọc giờ.

## Long: gộp develop (tên tiếng Anh) vào LongDB (16/12/2026)
- [x] Giữ tên lớp và cấu trúc mới của develop, mang thay đổi F4/F5 của Long sang: không chọn ngày giao, không đóng cửa, Mua lại, tự hủy đơn quá hạn thanh toán, VNPay, Hủy thanh toán trên trang thanh toán, nút "Xem chi tiết đơn hàng".
- [x] Giữ phần mới của develop: tự đóng gói khi giữ tồn, `salesOfProduct`, form địa chỉ dùng chung `initAddressForm`, link "Khiếu nại đơn này", CSS chuyển sang `customer.css`.
- [x] `StoreHoursService`/`StoreHours` chỉ còn đọc giờ (chân trang và trang chủ dùng); bỏ màn cấu hình giờ bán và kiểm tra đóng cửa khi đặt hàng.

## Long: sửa giỏ hàng, thanh toán, VNPay, duyệt đơn theo danh sách cập nhật (15/12/2026)
- [x] Giỏ: câu hướng dẫn mới, bỏ phí giao dự kiến và nút quay lại, gõ số lượng 1–99, hỏi trước khi xóa, khung "Thông tin đơn hàng".
- [x] Thanh toán: không chọn ngày giao, bỏ dòng tiền hàng và ghi chú phụ, "Thanh toán VNPay", hạn trả 5 phút qua `freshfruit.thanh-toan.han-phut`; quá hạn thì đơn tự hủy với lý do "Đơn đã quá hạn thanh toán, vui lòng đặt lại.".
- [x] VNPay thật 2.1.0: `CongVnpay` (ký/kiểm HMAC-SHA512), `POST /api/thanh-toan/vnpay/{ma}`, IPN, ReturnUrl; trang thanh toán có "Hủy thanh toán", bỏ nút giả lập. Khóa để trong env/`application-local.yml`, không commit.
- [x] Đơn hàng của tôi: nút Mua lại, chỉ lọc trạng thái đang có đơn, "Vui lòng thanh toán lại trước …" kèm nút "Thanh toán lại".
- [x] Duyệt đơn: bỏ câu "Đơn cũ nhất…", lọc mặc định "Mọi trạng thái", chỉ hiện trạng thái có trên trang.

## Cảnh báo giá vốn tối đa khi duyệt đơn (16/12/2026)
- [x] Giá vốn tối đa của biến thể, lưu đ/kg, nhập theo kg hoặc g tùy biến thể (`PUT /bien-the/{id}/gia-von-toi-da`, lưu `app_settings`, nút ở `shop-owner/bien-the.js`). `GET /don-hang/{id}/canh-bao-gia-von` (chỉ chủ shop) và hộp thoại Xác nhận/Không ở `shop-owner/don-hang.js` trước `/duyet`. Không đổi `approve`, không chặn bán.
- [ ] `OrderCostWarningDbTest` viết xong, biên dịch được nhưng chưa chạy được: DB thiếu migration `lots.qr_code` nullable (`OrderMultiLotTest` cũng lỗi cùng chỗ). Chưa xem trên trình duyệt. Cần báo Long (đơn hàng) và ghi vào SPEC.

## Chi tiết tồn kho theo sản phẩm (16/12/2026)
- [x] `GET /ton-kho/san-pham/{id}/chi-tiet` (`InventoryController` -> `InventoryService.productDetail` -> `InventoryRepository`), trang `/shop-owner/chi-tiet-ton-kho` và `/staff/chi-tiet-ton-kho` (`shared/chi-tiet-ton-kho.js`), nút "Chi tiết" ở thẻ sản phẩm trong `shared/ton-kho.js`. Chủ shop thấy doanh thu, giá vốn, lãi; nhân viên không. Test phân quyền (7) và test DB chỉ đọc (3) qua. Chưa xem trên trình duyệt.
- [x] Đã bỏ phần biên lãi (%) và ngưỡng lãi tối thiểu khỏi `shared/chi-tiet-ton-kho.js` theo chủ shop; còn giá vốn gói, giá vốn bình quân tồn, doanh thu, giá vốn, lãi bằng tiền.
- [x] Tắt biến thể cuối cùng đang bán thì sản phẩm tự chuyển `off_sale` (`ProductVariantService.setSelling`), test trong `CategoryRuleTest`. Bật lại biến thể không tự mở bán sản phẩm.
- [x] Chặn vai trò khác khách mua hàng: `SecurityConfig` đặt `hasRole("CUSTOMER")` cho đặt đơn, thanh toán, đơn của tôi, voucher, điểm, địa chỉ; giỏ chỉ mở cho khách chưa đăng nhập và khách hàng. Test trong `OrderApiPermissionTest`. Chưa ẩn nút Giỏ hàng/Tài khoản ở header cho vai trò khác.
- [x] Bỏ bán theo gam: `ProductVariantService` từ chối đơn vị `g` khi tạo/sửa và bỏ `g` khỏi danh sách đơn vị; dữ liệu mẫu `SampleProducts` đổi 500 g thành 0,5 kg. Biến thể gam đã có vẫn chạy. Test `CategoryRuleTest.cannotCreateVariantInGrams`.
- [x] Tự hủy hàng lô quá hạn lúc 00:05: `ExpiredLotScheduler` gọi `InventoryService.disposeExpired` (phiếu hủy cho gói chưa giữ, phiếu hao hụt cho kg thô, chủ shop đứng tên) rồi mới khóa lô. Lô chưa có giá nhập bị bỏ qua và báo chủ shop. Test `ExpiredStockDisposalTest`. Chưa chạy trên DB thật; spec `feat-kho` cần cập nhật và Tấn duyệt.
- [x] "Điều chỉnh" chỉ làm việc với kg của cả lô (`shared/ton-kho.js` gửi số kg đếm thực, `InventoryService.adjustLot` tự tính): đếm dư cộng kg thô (`adjustment`), đếm thiếu trừ kg thô (`loss`), chưa đủ thì hủy gói rảnh (`disposal`) và cộng lại kg dư; không động tới gói đang giữ cho đơn. Bỏ nút "Ghi hao hụt" ở đầu màn. Test `StockAdjustByKgTest` (mock). Chưa chạy DB thật: còn phụ thuộc cờ `lookup_values` của `adjustment`, `loss`, `disposal`.

## Gộp và đẩy code lên future/ngoc (16/12/2026)
- [x] Lưu toàn bộ thay đổi nhận đơn 24/24, báo cáo doanh thu và đối soát giá vốn tại commit 90f5c1c. Gộp develop e223d99 (12 commit mới) vào future/ngoc; chỉ xung đột plan.md, giữ ghi nhận của cả hai phía. Có stash dự phòng trước khi gộp.
- [x] Chốt bản gộp để đẩy lên future/ngoc: Maven verify loại nhóm DB qua 336 test Java, toàn bộ 68 test JS qua, không còn xung đột/diff lỗi. API thật báo cáo (lãi gộp 4.276.850đ), trang chủ 24/24, phân trang điểm thưởng và combo công khai đều qua. Giữ stash dự phòng; chưa kiểm thủ công toàn bộ giao diện hoặc chạy lại toàn bộ nhóm DB sau gộp.

## Đối soát giá vốn để báo cáo phản ánh đúng số tiền (16/12/2026)
- [x] Theo yêu cầu làm rõ của người dùng: sửa số liệu báo cáo, giữ nguyên chứng từ và trigger DB. Đã xác minh cả 32 dòng sai x1000 đều có phiếu packing trước đó cùng lô/SKU ghi giá vốn chuẩn.
- [x] StockCostReconciliation chỉ quy đổi khi khớp lỗi g/kg và có phiếu packing gốc làm bằng chứng; API công khai giá gốc/giá đối soát, vẫn cảnh báo sai lệch không xác minh được. Đồng bộ giá vốn bán, nhận hoàn và đang giao. Ghi chú đối soát thu gọn trong details, bỏ tên bảng kỹ thuật trên giao diện.
- [x] API thật kỳ 10–16/12/2026: doanh thu thuần 6.800.000đ, giá vốn 2.460.150đ, tổn thất 63.000đ, lãi gộp 4.276.850đ; nhập hoàn đạt 105.000đ, đang giao 1.057.700đ. 11 dòng issue trong báo cáo được đối soát; không còn cảnh báo giá vốn chưa xác minh. Chi tiết theo ngày/sản phẩm khớp tổng.
- [x] Maven verify loại nhóm DB: 333 test Java qua; nhóm tập trung 25 test qua gồm 4 test DB (đối soát chỉ đọc và luồng nghiệp vụ rollback), 64 test JS qua. Đối chiếu bản sao xác nhận cả 32 dòng gốc và định nghĩa trigger không thay đổi. Chưa kiểm trực quan toàn bộ giao diện; chưa commit/push.

## Sửa dữ liệu giá vốn lịch sử theo yêu cầu (16/12/2026)
- [x] Đối chiếu đúng DB railway/shop 1: 32 dòng sai x1000 (11 issue, 17 reserve, 3 release, 1 return_in), chỉ xét đơn vị g/hệ số 0.001 và giá cũ khớp chính xác công thức lỗi. Không sửa số lượng hoặc trạng thái đơn.
- [x] Công cụ bảo trì đã biên dịch và chạy --inspect thành công; giữ riêng tại C:/Users/Admin/.codex/RepairLegacyStockCosts.java. Bản sao đầy đủ 32 dòng và định nghĩa trigger tại C:/Users/Admin/.codex/revenue-data-backups/stock-cost-20261216-004841-821. Chưa chạy --apply, DB chưa thay đổi.
- [x] Người dùng làm rõ cần số liệu báo cáo hợp lý: chuyển sang đối soát có phiếu packing gốc làm bằng chứng, giữ nguyên trg_stock_document_lines_bu và dữ liệu lịch sử. Không tiếp tục phương án tạm gỡ trigger.

## Báo cáo doanh thu và lãi/lỗ gộp `/shop-owner/doanh-thu` (16/12/2026)
- [x] Rà soát & sửa nguồn giá vốn: sửa `OrderRepository.insertDocLine()` để nhân thêm `weight_units.factor_to_kg` (khớp `insertPackLine()` và `InventoryService.perUnit()`) và bỏ `COALESCE(..., 0)` tránh mặc định thiếu giá vốn thành 0; rà soát dữ liệu cũ chỉ đọc (11 dòng `issue`, 17 `reserve`, 3 `release`, 1 `return_in` của SKU 500g bị lệch x1000 và 2 lô thu hoạch `unit_cost_per_kg IS NULL`, không tự sửa DB lịch sử).
- [x] API báo cáo thật cho `SHOP_OWNER`: `RevenueReportController` (`GET /api/quan-tri/doanh-thu?tu=&den=`), `RevenueReportService`, `RevenueReportRepository`, `RevenueReportDto`; khóa quyền `hasRole("SHOP_OWNER")` trong `SecurityConfig` và khóa theo `shop_id` của tài khoản đang đăng nhập (`UserRepository.shopIdOf`).
- [x] Quy tắc tính `BigDecimal` theo `Asia/Ho_Chi_Minh`: tách truy vấn đơn giao thành công lần đầu (`order_status_history`), dòng đơn/combo (`net_paid_snapshot`), phiếu xuất (`issue`), hoàn tiền (`order_refunds` `completed` vs `approved`, không cộng trùng `complaints`), nhận hoàn (`shipment_returns` / `return_in`), hao hụt/hủy kho (`loss` theo kg, `disposal` theo gói), loại trừ `reserve`/`release`/`packing`/`expiry_lock`; phân bổ hoàn theo `complaint_items` hoặc `Chưa phân bổ`; cảnh báo `"Chưa đủ dữ liệu giá vốn"` khi thiếu hoặc nghi sai; giữ truy vết đơn, lô, phiếu kho, phiếu hoàn và tách riêng khối dòng tiền + phí ship.
- [x] Giao diện `/shop-owner/doanh-thu`: sửa `templates/shop-owner/report/doanh-thu.html` (chuyển fragment `scripts` vào trong `<body>`, giữ layout Shop Owner xanh) và viết `static/js/shop-owner/doanh-thu.js` + `static/css/admin/admin.css` (bộ lọc Hôm nay / 7 ngày / 30 ngày / Tùy chọn, 4 thẻ tổng, dòng tiền, phí ship tách riêng, ghi chú `"Chưa bao gồm chi phí vận hành và chi phí giao hàng thực tế"`, cảnh báo thiếu/nghi sai giá vốn, bảng theo ngày, theo sản phẩm/SKU/combo, bảng truy vết, trạng thái tải/rỗng/lỗi-thử lại).
- [x] Cập nhật `docs/api/CRMS-API.md`, `docs/QUY-TAC-DOANH-THU.md` và kiểm tra đầy đủ: `mvn -o verify -DexcludedGroups=db` (333/333 test Java qua, gồm 14 test `RevenueReportCalculationTest` và 7 test `RevenueReportControllerTest`), tổ hợp 7 lớp DB (`StockCostSnapshotDbTest`, `RevenueReportDbTest`, `OrderFlowTest`, `OrderMultiLotTest`, `InventoryFlowTest`, `RefundFlowTest`, `HoanTienGiaLapDbTest`: 18/18 test DB rollback qua), `node --test src/test/js/*.test.*` (63/63 test JS qua), kiểm tra quy ước giao diện và `git diff --check` sạch; chưa kiểm tra trực quan trên trình duyệt; chưa commit/push.

## Nhận đơn 24/24 theo yêu cầu (15/12/2026)
- [x] Hỗ trợ cấu hình 00:00–00:00 là nhận đơn cả ngày; cập nhật kiểm tra server, lựa chọn 24/24 ở cấu hình chủ shop và nhãn trang chủ/footer. Không đổi schema.
- [x] Giữ thời gian chuẩn bị, sức chứa ngày giao; chế độ cả ngày tính mốc giao hôm nay tới 22:00 (2 giờ trước hết ngày). Sau đó vẫn đặt đơn cho ngày khác đủ điều kiện.
- [x] Đã lưu 00:00–00:00 trên DB dùng chung qua API chủ shop có CSRF, đọc lại đúng cấu hình; /api/trang-chu trả dang_mo=true, footer trả nhãn 24/24. Khách lấy được 8 ngày giao (7 ngày chọn được tại thời điểm kiểm tra). Không tạo đơn thử hoặc sửa đơn có sẵn.
- [x] Kiểm thử giờ Việt Nam qua nửa đêm, quyền/CSRF, mốc giao trong ngày và UI cấu hình. 312 test Java không dùng DB và 61 test JS qua; chưa kiểm thủ công bằng trình duyệt hoặc chạy toàn bộ nhóm test DB; chưa commit/push.

## Áp dụng migration ảnh combo trên DB dùng chung (15/12/2026)
- [x] Người dùng yêu cầu sửa lỗi thiếu combos.image_url. Kiểm tra đúng DB railway: 4 combo, chưa có cột image_url.
- [x] Chạy UpdateComboImage bằng java.exe với devtools restart tắt: APPLIED database=railway. Sau sửa vẫn 4 combo, cột varchar(500) NULL=YES; chạy lại trả ALREADY_APPLIED. SalesListRepositoryTest + ComboServiceTest: 11 test qua. API /api/combo/cong-khai (3 combo công khai) và /api/combo/{id} đều 200. Không sửa dữ liệu combo; chỉ cập nhật ghi nhận trong plan.md, chưa commit/push tài liệu. Chưa kiểm trực quan thao tác tải ảnh combo trên trình duyệt.

## Sửa gợi ý tìm kiếm chính (16/12/2026, Hiếu)
- [x] Dùng `#headerSearchResults` trong header, gợi ý tối đa 5 sản phẩm ngẫu nhiên khi ô trống và lọc từ ký tự đầu tiên, ưu tiên tên bắt đầu bằng từ khóa. Dùng lại danh sách từ `/api/san-pham`.
- [x] Kiểm tra mở, gõ tiếng Việt, xóa, đóng và thử lại khi tải lỗi. 63 test JavaScript và 311 test Java qua (`mvn -o verify -DexcludedGroups=db`). Thử trên Chrome với header thật và dữ liệu mẫu, gõ `d` hiện Dâu tây, `da` thu hẹp kết quả, Xóa và Escape hoạt động.

## Gộp cập nhật voucher/tìm kiếm phát sinh trong lúc bàn giao (15/12/2026)
- [x] Gộp develop 1ffbf12 (PR #28), giữ thiết kế header/hero/footer, tích hợp gợi ý tìm kiếm và voucher công khai. Toàn bộ JS: 59 test qua.
- [x] Bản cuối qua Maven verify loại nhóm DB: 308 test Java, 0 lỗi; diff --check qua. Commit bản gộp để push future/ngoc theo yêu cầu.
- [x] CustomerVoucherControllerTest: 2 test qua; kiểm tra voucher DB công khai/lưu bởi nhiều khách qua. SalesListRepositoryTest còn 1 lỗi đọc combo vì DB hiện thiếu combos.image_url (migration của nhóm trong tools/db/20261215-combo-image.sql chưa áp dụng trên DB đang dùng). Không sửa schema để gộp code; cần xử lý migration trước khi dùng ảnh combo.

## Gộp develop và bàn giao giao diện (15/12/2026)
- [x] Gộp develop eb5395b, giữ địa chỉ hành chính/chi tiết combo mới, giao diện và ảnh local. Hợp nhất DTO tồn: giữ ton_kha_dung cho trang chủ, bổ sung het_hang/so_luong_con_ban/han_gan_nhat cho phần mới. Đọc tồn/hạn theo lô theo batch và ngày Việt Nam. Khôi phục toàn bộ thay đổi local từ stash dự phòng.
- [x] Maven verify loại nhóm DB: 306 test Java qua. Kiểm tra tập trung ShopControllerTest + StorefrontProductDbTest: 4 test qua, gồm 1 test đọc DB đối chiếu giá/tồn/hạn của đúng SKU. Toàn bộ .test.js/.test.cjs: 57 test qua. Gộp lại DOM test chi tiết sản phẩm theo giao diện mới, giữ quy tắc cùng loại và không lấy tồn từ SKU khác. Bản bàn giao đưa vào commit trên future/ngoc để push; giữ stash dự phòng. Chưa kiểm thủ công toàn bộ màn hoặc chạy toàn bộ nhóm DB trong lượt này.

## Rà soát và sửa frontend 8 màn hình phần Ngọc (15/12/2026)
- [x] Sửa lỗi crash `productsReady is not defined` trong `demo/khieu-nai-danh-gia.js` làm trắng trang `/danh-gia` và `/shop-owner/danh-gia`; chuẩn hóa toolbar bộ lọc và thẻ đánh giá; thêm test `src/test/js/danh-gia-demo.test.cjs`.
- [x] Chuẩn hóa `/khieu-nai` và `/shop-owner/khieu-nai` (`shared/khieu-nai.js`): bọc ô tìm kiếm `.search` để không đẩy bộ lọc xuống dòng, đủ 4 thẻ thống kê, trạng thái đang tải, bảng chuẩn `.card > .table-wrap`, `.row-between`, footer modal chuẩn và `.cell-input` cho ô số lượng trên mobile.
- [x] Chuẩn hóa `/shop-owner/giao-hang`, `/staff/giao-hang` và chi tiết vận đơn (`shared/giao-hang-quan-ly.js`, `giao-hang-chi-tiet.js`, `nhan-hoan.js`, `admin.css`, `main.css`): điền 4 thẻ thống kê vào `#ngocStats`, thêm tìm kiếm/đếm/nút `Làm mới`, chỉnh độ rộng `<select data-assign>`, `.nowrap` cột mã/COD, modal footer chuẩn, badge theo trạng thái và `.summary-list` biên bản nhận hoàn.
- [x] Chuẩn hóa `/shop-owner/hoan-tien` (`hoan-tien.html`, `hoan-tien.js`): tách `card-header`/`card-body`, thêm 4 thẻ thống kê, trạng thái đang tải/thử lại, badge trạng thái và bảng chuẩn `.card > .table-wrap`.
- [x] Tinh gọn `layout/admin.html` (bỏ link `#`, bỏ tìm kiếm giả, rút gọn tiêu đề header 1 dòng trên mobile, sửa `.header-btn` thành `inline-flex` để badge Thông báo nằm cùng hàng) và tối ưu grid thống kê 2×2 / tab trên mobile cho `/field-staff/giao-hang` (`field-staff/delivery/giao-hang.html`, `field-staff/giao-hang.js`, `customer.css`).
- [x] Kiểm tra: 42/42 test JS qua, `STYLE_CHECKS_OK`, `git diff --check` qua, `mvn -o verify -DexcludedGroups=db` (289/289 test Java qua) và kiểm tra trình duyệt trực tiếp cả 8 màn ở `1440px` và `390px` (0 lỗi console, 0 tràn ngang); chưa chạy nhóm `db` và chưa kiểm dữ liệu đánh giá có sẵn trong localStorage trên trình duyệt thật; chưa commit/push.

## Chỉnh sửa Hero trang chủ & Footer dùng chung (15/12/2026)
- [x] Hero (`guest/home/index.html`, `customer.css`, `cua-hang.js`): bỏ 2 thẻ gợi ý dưới ảnh, bỏ viền xanh đậm dày quanh ảnh và cụm thống kê dưới CTA; giữ nhãn mở/đóng cửa thật, cập nhật tiêu đề/mô tả mới, CTA phụ `Khám phá danh mục` cuộn tới `#home-categories`, cân đối hai cột desktop và một cột mobile.
- [x] Footer (`layout/customer.html`, `LoggedInAdvice.java`, `main.css`, `customer.css`, `cua-hang.js`): nền xanh đậm tương phản tốt, padding gọn, 4 cột (`FreshFruit`, `Mua sắm`, `Hỗ trợ mua hàng`, `Thông tin cửa hàng` đọc giờ mở cửa từ cấu hình), bỏ cột `Tài khoản`, giữ bản quyền + `Nguồn ảnh minh họa`; mobile 2 cột, màn rất hẹp (`<= 360px`) 1 cột.
- [x] Cập nhật test (`trang-chu-cua-hang.test.cjs`, `HomePageControllerTest`), qua 41 test JS, 289 test Java (`mvn -o verify -DexcludedGroups=db`), rà soát quy ước + `git diff --check`, và kiểm tra trình duyệt ở `360px`, `390px`, `768px`, `1440px` trên `/` và `/san-pham` (chưa chạy nhóm `db`, chưa kiểm tra khi có combo/voucher active hoặc phiên đăng nhập trên trình duyệt; chưa commit/push).

## Làm lại toàn bộ frontend trang chủ FreshFruit (15/12/2026)
- [x] Chuẩn hóa token thiết kế, tỷ lệ skeleton `4 / 3` và sửa responsive header ở tablet (`<= 1100px`) và mobile nhỏ (`<= 440px`, vừa một hàng tại `360px`/`375px`) trong `static/css/main.css`, giữ `layout/customer.html` sạch trên mọi kích thước.
- [x] Viết lại toàn bộ `templates/guest/home/index.html` và CSS trang chủ trong `static/css/customer/customer.css` (Hero + trạng thái mở cửa + chỉ số thực tế + gợi ý hôm nay, khối Danh mục & 4 mùa vụ, lưới Sản phẩm nổi bật, khối Đang vào mùa nền xanh đậm, Combo, Voucher, Hướng dẫn mua & giao hàng) tuân thủ `docs/ui/STYLE-GUIDE.md` (không icon/emoji, không hex ngoài `main.css`, không inline style/handler).
- [x] Cập nhật `static/js/demo/cua-hang.js` (`initHome`, `productCard`) và `static/js/customer/combo-cong-khai.js` nối dữ liệu thật `/api/trang-chu`, giữ xử lý lỗi/409/tồn kho `null` và bổ sung test JS trong `src/test/js/trang-chu-cua-hang.test.cjs`.
- [x] Kiểm tra: `mvn -o verify -DexcludedGroups=db` (288 test Java qua), 41 test Node.js qua, rà soát quy ước giao diện + `git diff --check` qua; kiểm tra trình duyệt trực tiếp trên `http://localhost:8080/` ở `1440px`, `768px`, `375px`, `360px` (0 lỗi console, 0 tràn ngang, lọc mùa/danh mục, chọn biến thể `Dưa hấu` và thêm giỏ hàng). Chưa chạy nhóm test `db`, chưa kiểm tra phiên khách đã đăng nhập trên trình duyệt hoặc trạng thái có dữ liệu của khối Combo/Voucher (`/api/combo/cong-khai` trả 409 và `/api/voucher/cong-khai` trả `[]` trên DB hiện tại); chưa commit/push.

## Bàn giao trang chủ và bộ ảnh catalog (15/12/2026)
- [x] Fetch origin, xác nhận future/ngoc chưa lệch remote; chuẩn bị commit toàn bộ giao diện trang chủ, tồn khả dụng và 35 ảnh local kèm nguồn/giấy phép.
- [x] Bản bàn giao qua Maven verify loại nhóm DB (288 test Java), Node (40 test JS), kiểm tra tệp riêng/khóa bí mật và diff --check. Đưa toàn bộ thay đổi vào commit bàn giao trên future/ngoc để push theo yêu cầu; chưa chạy lại nhóm DB hoặc kiểm tra đầy đủ giao diện mobile trong lượt này.

## Thu gọn vùng ảnh sản phẩm (15/12/2026)
- [x] Khung thẻ 4:3 thay vì vuông, bỏ contain/padding tạo viền trống; căn ảnh dọc cherry/lê theo vị trí quả. Giữ ảnh đầy đủ ở trang chi tiết.
- [x] Đã đồng bộ CSS cho ứng dụng đang chạy và tải lại Edge: ảnh phủ kín khung, không còn dải trống do contain/padding, lưới 3 cột ở cửa sổ hẹp. git diff --check qua; chưa kiểm trên điện thoại, chưa commit/push.

## Bộ ảnh catalog đúng loại (15/12/2026)
- [x] Thay ảnh mẫu sai/lặp của 35 sản phẩm bằng tài nguyên local có nguồn/giấy phép; chỉ ánh xạ tên sản phẩm mẫu + đường dẫn ảnh mẫu cũ, giữ ảnh upload/custom. Áp dụng API danh sách/chi tiết/quản trị; không ghi DB. Giữ thay đổi trang chủ đang có.
- [x] 12 test Java (ảnh/catalog/controller) qua; kiểm tra HTTP thật: 35/35 ảnh mới trả 200, 35 nội dung khác nhau, credits 200. Đã xem ảnh local và chỉnh contain tránh cắt quả. Không sửa DB/commit/push. Chưa kiểm trực quan toàn trang desktop/mobile; ảnh là minh họa, không xác nhận giống/xuất xứ từng lô.

## Thiết kế lại toàn bộ giao diện trang chủ FreshFruit (15/12/2026)
- [x] Backend công khai: mở rộng `GET /api/trang-chu` (`ShopController` → `HomePageDto`: hỗ trợ lọc nhóm `?danhMucId=` và `?mua=`, giờ mở cửa thực từ `StoreHoursService`, tóm tắt danh mục và tối đa 8 sản phẩm nổi bật); cập nhật `ShopProductDto` và `ProductService` trả đầy đủ danh sách biến thể (`bien_the`) và tồn khả dụng tính bằng công thức `CartRepository.CON_BAN` trong một truy vấn lô (`ProductVariantRepository.sellableByVariantIds`). Cập nhật `docs/api/CRMS-API.md` và unit/MockMvc test (`ShopControllerTest`, `CategoryRuleTest`).
- [x] Header, Hero & bố cục trang chủ (`templates/layout/customer.html`, `templates/guest/home/index.html`, `static/css/main.css`): nền chính trắng (`#ffffff`), hệ biến màu xanh (`#2e7d32`, `--color-brand-dark: #173b25`, `--color-brand-soft: #f0f6ed`, điểm nhấn ấm `--color-accent-warm: #f4c95d`), container `1360px`, bỏ viền/hộp nặng quanh các khối trang chủ để tách bằng khoảng trắng và nền xen kẽ; header giữ `Trang chủ`, `Sản phẩm`, `Combo` (hiện khi có dữ liệu từ `/api/combo/cong-khai`), `Voucher`, thanh tìm kiếm nhanh có `Xóa`/trạng thái rỗng, mobile xếp tầng gọn và đưa `Đăng nhập`/`Đăng ký` vào menu thu gọn; hero gọn với 1 CTA chính `Mua sắm ngay` và ảnh giỏ trái cây WebP cố định kích thước.
- [x] Thẻ sản phẩm, bộ lọc, tồn kho & trải nghiệm giỏ hàng (`static/js/demo/cua-hang.js`, `combo-cong-khai.js`, `voucher-cong-khai.js`): ảnh vuông `1 / 1` có `width/height` chống nhảy bố cục và fallback trung tính khi thiếu/lỗi, lưới 4 cột desktop / 3 cột tablet / 2 cột mobile (`360–768px`), thêm tab lọc nhóm sản phẩm trên trang chủ + link `Xem tất cả` đồng bộ, skeleton khi tải, hiển thị tồn theo biến thể và đơn vị `gói` (ngưỡng sắp hết `<= 5`, `ton_kha_dung == null` giữ trạng thái đang cập nhật, tồn `0` khóa nút), đa biến thể chọn quy cách đồng bộ giá/đơn vị/tồn trước khi thêm, xử lý lỗi 409 kèm tự làm mới tồn.
- [x] Kiểm tra: `mvn -o verify -DexcludedGroups=db` (284 test Java qua), 40 test Node.js (gồm 5 test trong `trang-chu-cua-hang.test.cjs`), kiểm tra HTTP trực tiếp trên `http://localhost:8080/` (`/`, `/san-pham`, `/san-pham/44`, `/gio-hang`, `/dang-nhap`, `/api/trang-chu` lọc theo danh mục/mùa, tìm kiếm có/không kết quả, biến thể nhiều quy cách `Dưa hấu`, giỏ guest + chặn 409 vượt tồn `176`, phiên khách đăng nhập `khach@freshfruit.test`). Chưa kiểm tra trực quan/ảnh chụp trình duyệt ở 1440/1024/768/390/360px do subagent `browser` gặp lỗi hết hạn mức quota (429), chưa chạy nhóm test `db` và chưa commit/push.

## Hiển thị voucher công khai và gợi ý tìm kiếm chính trang khách (15/12/2026)
- [x] `VoucherRepository.congKhai` và `apDungDuoc`: sửa điều kiện lọc voucher công khai (`v.total_quantity > 1` hoặc chưa có / có nhiều người lưu trong `customer_vouchers`) để voucher đang phát không bị biến mất sau khi có khách đầu tiên lưu và khách khác vẫn lưu/dùng được, vẫn giữ tách biệt voucher riêng (`total_quantity = 1` gắn 1 khách).
- [x] Tìm kiếm chính (`main.css`, `cua-hang.js`) và hiển thị voucher (`voucher-cong-khai.js`, `san-pham.html`): bỏ `overflow: hidden` trên `.site-header .header-search` đang cắt mất `#headerSuggestions`, bật gợi ý dropdown sản phẩm trên mọi trang khách có thanh tìm kiếm chính (ưu tiên sản phẩm bắt đầu bằng từ khóa, giữ focus khi bấm link gợi ý), bổ sung tương phản thẻ voucher trang chủ và chuẩn hóa hạn dùng UTC sang giờ Việt Nam.
- [x] Kiểm thử: `mvn -o verify -DexcludedGroups=db` qua 301 test Java (gồm `CustomerVoucherControllerTest` mới); `SalesListRepositoryTest#voucherCongKhaiVanHienSauKhiCoKhachLuuVaKhachKhacVanLuuDuoc` (test DB rollback) qua (lưu ý ca `listVoucherComboChienDichChayDuocSqlThat` trong cùng lớp lỗi ở `ComboRepository.cuaShop` do DB đang chạy thiếu cột `combos.image_url`); `node --check` và 52 test Node (`node --test src/test/js/*.test.*`) qua. Chưa kiểm tra trực quan trên trình duyệt.

## Đồng bộ và đẩy future/ngoc (15/12/2026)
- [x] Fetch, fast-forward thêm 2 commit từ develop tới 413865c; giữ bản stash dự phòng, gộp plan.md giữ cả hai phần.
- [x] Bản gộp qua Maven verify loại nhóm DB: 282 test Java; Node: 35 test JS. Không còn xung đột, kiểm tra file riêng/khóa bí mật và diff --check qua. Toàn bộ thay đổi được đưa vào commit bàn giao trên future/ngoc theo yêu cầu push; giữ stash dự phòng. Chưa chạy lại toàn bộ test DB/kiểm thử giao diện trong lượt đồng bộ này.

## Ảnh combo (15/12/2026)
- [x] Thêm cột `combos.image_url`, migration idempotent và kiểm tra schema.
- [x] Nối tải ảnh vào form combo, hiển thị ảnh trong danh sách chủ shop và trang khách.
- [x] Bổ sung test service, cập nhật API/database docs và chạy kiểm tra; bộ không `db` qua 276 test.

## Thông báo sau nhận hoàn trên trang đặt hàng (15/12/2026)
- [x] Thay lời nhắc chờ xác nhận cố định bằng nội dung theo trạng thái/thanh toán; đơn 507 có biên bản nhận 3, đạt 2, hỏng 1, chưa thu COD. Kiểm tra hiển thị mà không sửa dữ liệu đơn.
- [x] Test JS cho hướng dẫn theo trạng thái và múi giờ: 2/2 qua; node --check qua. Đã đọc API xác nhận vận đơn returned, biên bản nhận 3/đạt 2/hỏng 1, đơn delivery_failed/unpaid. Chưa kiểm trực quan hoặc đối soát riêng sổ tồn trong lượt này; chưa commit/push.

## Giờ Việt Nam cho đơn hàng (15/12/2026)
- [x] API ngay_dat/thoi_diem trả ISO UTC có Z; UI đơn hàng và thông báo cố định Asia/Ho_Chi_Minh. Không đổi dữ liệu đã lưu hay cộng giờ vào DB. Kiểm tra giờ và ngày qua nửa đêm.
- [x] 8 test Java + 20 test JS qua (TZ America/Los_Angeles). API đang chạy của đơn 497 trả ngay_dat 07:34:23.729000Z, lịch sử có Z; UI đổi thành 14:34 giờ VN. Chưa kiểm trực quan trên trình duyệt; chưa commit/push.

## Lịch sử giao hàng của nhân viên (15/12/2026)
- [x] Thêm hai nhóm Đang xử lý/Lịch sử, giữ tìm kiếm và bộ lọc; API chỉ trả vận đơn của người đăng nhập, lịch sử chỉ xem. Thống kê COD không tính đơn đã giao/hoàn kho. Kiểm tra UI và quyền API.
- [x] 22 test Java + 19 test JS qua; kiểm cú pháp và git diff --check qua. Chi tiết quay lại đúng tab lịch sử; đơn hoàn tất không có nút bắt đầu/kết quả. Chưa kiểm trực quan trên trình duyệt hoặc khởi động lại ứng dụng; chưa commit/push.

## Thiết kế lại giao diện nhân viên giao hàng (/field-staff/giao-hang) (15/12/2026)
- [x] Tách header/footer riêng cho nhân viên giao hàng (`templates/layout/delivery.html`), áp dụng cho `/field-staff/giao-hang` và `/field-staff/thong-bao` (bỏ thanh tìm sản phẩm, giỏ hàng, menu mua sắm).
- [x] Cập nhật `static/css/customer/customer.css` và `static/js/field-staff/giao-hang.js`: bổ sung 4 thẻ thống kê, thanh lọc trạng thái + tìm kiếm, nút `Làm mới`, thẻ đơn hàng 2 cột có phân cấp nút rõ ràng (`btn-neutral` Xem chi tiết, `btn-primary` Bắt đầu giao / Giao thành công, `btn-danger-outline` Giao thất bại, nút gọi `tel:` và modal footer chuẩn). Không dùng icon/emoji/mã màu cứng.
- [x] `mvn -o test -Dtest=DeliveryDemoControllerTest,ActorPathTest` và 18 test Node (`giao-hang-ui.test.cjs` + `giao-hang-chi-tiet.test.cjs`) qua; trước đó `mvn -o verify -DexcludedGroups=db` qua 279 test. Chưa kiểm tra trực quan trên trình duyệt đang chạy ở localhost:8080.

## Bo quet QR khi xuat kho (15/12/2026)
- [x] Kho xem phieu nhat va xac nhan xuat, khong nhap QR; server lay lo/so luong da giu tu DB, giu transaction, quyen va CSRF. Cap nhat API va kiem tra chong xuat lap/sai trang thai.
- [x] 6 test OrderFlowTest + OrderApiPermissionTest qua (3 test DB rollback), gom xuat khong QR, chan xuat trung, tru ton va tao van don. Node --check va git diff --check qua. Chua thu giao dien hoac khoi dong lai ung dung; chua commit/push.

## Cap nhat develop af3e3fc (15/12/2026)
- [x] Fast-forward future/ngoc them 8 commit tu origin/develop. Giu stash du phong cho code khieu nai/hoan tien chua commit; gop 5 xung dot va doi tham chieu lop theo ten moi cua upstream.
- [x] Maven test-compile thanh cong (bo qua chay test). Chua kiem thu giao dien/DB sau cap nhat; chua commit/push.

## Tồn kho: chủ shop chỉ xem (15/12/2026)
- [x] Chủ shop có màn `/shop-owner/phieu-kho` (lịch sử phiếu kho, chỉ đọc): `shared/phieu-kho.js` (chuyển từ `staff/`), template `shop-owner/inventory/phieu-kho.html`, route trong `ManagementPageController`, mục menu "Phiếu kho". Sửa nhãn cột "Batchại" thành "Loại".
- [x] Chủ shop có khối "Theo sản phẩm" ở `shared/ton-kho.js`: số biến thể, từng lô (ngày nhập, hạn sử dụng, kg nhập, kg thô còn), lấy từ `GET /bien-the` và `GET /lo`, không đổi backend. Chưa xem trên trình duyệt.
- [x] `SecurityConfig`: `POST /phieu-kho` chỉ STAFF/WAREHOUSE_STAFF; `shared/ton-kho.js` ẩn Hủy hàng, Điều chỉnh, Ghi hao hụt với chủ shop. Chưa làm bước duyệt (cần cột trạng thái trên phiếu kho). Chưa có test riêng cho luật này.

## Hạn giao hàng và hạn sử dụng từng dòng (15/12/2026)
- [x] Đầu phiếu: "Hạn giao hàng" (`han_giao`, không ở quá khứ). Mỗi dòng: "Hạn sử dụng" (`han_dung`, bắt buộc, sau hôm nay và sau hạn giao hàng). Bỏ ô Hạn kết thúc chung. Nhân viên thấy hạn sử dụng trên phiếu, giữ hoặc sửa lúc kiểm; sớm hơn thì cần lý do; lô lấy hạn đã xác nhận.

## Nhân viên xác nhận hạn dùng thật khi kiểm (15/12/2026)
- [x] `PATCH /phieu-mua/dong/{id}` nhận `han_dung`; `PurchaseReceiptService.check` kiểm (sau ngày nhập, chưa quá hạn, sớm hơn cam kết thì cần lý do) rồi `insertLot` dùng hạn thật; dòng phiếu giữ hạn cam kết. `shared/nhap-hang.js`: hộp thoại Kiểm có ô Hạn dùng thật (mặc định hạn cam kết), bảng chi tiết thêm cột Hạn dùng thật. Test: InventoryFlowTest.

## Khóa lô hết hạn tự động (15/12/2026)
- [x] `service/ExpiredLotScheduler`: `@Scheduled` 00:05 giờ Việt Nam gọi `BatchService.lockExpired` (cùng tác vụ với nút Khóa lô hết hạn ngay). Không thêm test riêng; chỉ kiểm context nạp được. Giới hạn: tắt ứng dụng đúng giờ đó thì bỏ lượt (có `shortcut:`).

## Nhập hàng: chủ shop lập phiếu và dán link hợp đồng, nhân viên chỉ kiểm (15/12/2026)
- [x] Quyền: `POST /phieu-mua`, `PUT /phieu-mua/{id}/chung-tu` chỉ chủ shop; `PATCH /phieu-mua/dong/*` chỉ nhân viên kho (`SecurityConfig`). Link: một link https ở `purchase_receipts.document_url` + `supplier_delivered_on`, không ghi `note` nữa (`PurchaseReceiptRequest`, `PurchaseReceiptRepository`, `PurchaseReceiptService`, `SupplierService.receiptsOf`). Dùng chung `util/DriveLink`.
- [x] Giao diện: `shared/nhap-hang.js` thay `staff/nhap-hang.js`, chia theo `BO.owner`: chủ shop có Lập phiếu + ô link, nhân viên chỉ xem link và nút Kiểm. Thêm `/shop-owner/nhap-hang` (template, map trong `ManagementPageController`, nav). Phiếu xong khi `chua_kiem = 0`. Sửa test, `SPEC feat-kho`, `docs/api`. Test qua: InventoryFlowTest, OrderFlowTest, CategoryRuleTest, PurchaseReceiptApiPermissionTest. Chưa xem trên trình duyệt; link cũ trong `note` không tự chuyển sang `document_url`.

## Nhà cung cấp: link hợp đồng, ngày ký, hiệu lực (15/12/2026)
- [x] DB đã có `suppliers.contract_url/contract_signed_on/contract_valid_to` (đã kiểm). `Supplier` thêm 3 trường; `UpdateSupplierRequest` thêm `hop_dong_url`, `ngay_ky`, `het_han` (null giữ nguyên, chuỗi rỗng xóa); `SupplierService.update` kiểm link `https://` và `het_han` không trước `ngay_ky`; `SupplierDto` trả 3 trường. `nha-cung-cap.js`: form Sửa có 3 ô, bảng có cột Hợp đồng. Chỉ chủ shop ghi (luật `/api/quan-tri/**`). Chưa đụng phiếu mua (`document_url`, `supplier_delivered_on`).

## Lô hàng: tìm kiếm và lọc (15/12/2026)
- [x] `shared/lo.js` (dùng cho `/shop-owner/lo` và `/staff/lo`): ô tìm theo mã lô, sản phẩm, nhà cung cấp; lọc theo sản phẩm, nguồn, trạng thái, khoảng hạn dùng; thêm cột Nhà cung cấp. Chỉ sửa JS, API `/lo` và `/san-pham` giữ nguyên. Lọc chạy trong trình duyệt trên toàn bộ lô đã tải. Chưa xem trên trình duyệt.

## Phiếu mua: link chứng từ không đổi schema (15/12/2026)
- [x] `PUT /phieu-mua/{id}/chung-tu` (`PurchaseReceiptController` → `PurchaseReceiptService.saveLinks` → `PurchaseReceiptRepository.updateNote`): link https lưu ở `purchase_receipts.note`, mỗi dòng một link, tối đa 5; `GET /phieu-mua/{id}` trả `chung_tu[]`. `nhap-hang.js` có ô nhập link. Đã bỏ phương án tải file lên (file nằm riêng từng máy, không dùng chung). Hạn chế: note là ghi chú chung, link ngoài có thể hỏng; RFC-001 là phương án cột riêng.

## Nhà cung cấp: chặn trùng tên, lịch sử mua, chặn ngừng khi chưa kiểm (15/12/2026)
- [x] `SupplierService`: trùng tên (không phân biệt hoa thường) bị 409; `hoat_dong:false` bị 409 khi còn dòng phiếu mua `passed_kg IS NULL`; `GET /nha-cung-cap/{id}/phieu-mua` (`PurchaseReceiptRepository.listBySupplier`). `nha-cung-cap.js`: nút Lịch sử mua mở hộp thoại, có cột Chứng từ (link do nhân viên nhập ở phiếu mua). Thêm: SĐT chỉ nhận số Việt Nam (0 đầu, 10 hoặc 11 chữ số), cột Số phiếu mua / Lần mua cuối, lọc trạng thái, tìm theo địa chỉ. Test: InventoryFlowTest. Ghi vào `docs/api`.

## Màn Biến thể: đặt giá ngay trong form thêm/sửa (15/12/2026)
- [x] `bien-the.js`: form có ô Giá bán, bỏ nút "Đặt giá" ở danh sách. `ProductVariantRequest.gia` tuỳ chọn, `ProductVariantService.create/update` ghi giá cùng transaction. Biến thể đã phát sinh đơn: nút Sửa chỉ hiện ô giá, gọi `POST /gia`. Chưa có test riêng cho nhánh có giá.

## Bỏ ô Loại cây khỏi màn Sản phẩm (15/12/2026)
- [x] `san-pham.js`: bỏ ô chọn, bỏ điều kiện thiếu loại cây khi bật bán, bỏ dòng Loại cây ở màn chi tiết. `ProductRequest.loai_cay_id` tuỳ chọn; `ProductService.save` giữ loại cây cũ, sản phẩm mới nhận loại đầu tiên đang dùng (cột `plant_type_id` bắt buộc trong DB). InventoryFlowTest kiểm sản phẩm không chọn loại cây vẫn lưu được. Chưa xem trên trình duyệt, chưa commit.

## Chi tiết sản phẩm: lịch sử đơn mua thay lịch sử giá (15/12/2026)
- [x] `GET /quan-tri/san-pham/{id}/don-mua` (`OrderController` → `OrderService.salesOfProduct` → `OrderRepository.salesOfProduct`): dòng SKU của đơn `delivered`/`completed`, mới nhất trước; chưa tính combo; ghi vào `docs/api`. `san-pham.js` hiện bảng này thay khối Lịch sử giá (vẫn xem được giá ở nút Lịch sử giá trong màn Biến thể và giá). OrderFlowTest kiểm đơn chưa giao không vào, đơn hoàn tất vào, đơn hủy không vào.

## Màn Biến thể và giá: danh sách toàn bộ (15/12/2026)
- [x] `GET /quan-tri/bien-the` bỏ `san_pham_id` thì trả mọi biến thể theo id tăng dần, thêm `san_pham_id`, `ten_san_pham` (`ProductVariantController` → `ProductVariantService.list`); ghi vào `docs/api`.
- [x] `bien-the.js`: một bảng duy nhất, tìm theo tên sản phẩm hoặc SKU (`BO.search` như màn Sản phẩm), lọc trạng thái, Thêm biến thể chọn sản phẩm trong form, Lịch sử giá mở hộp thoại theo SKU. OrderFlowTest, CategoryRuleTest qua; chưa xem trên trình duyệt, chưa commit.

## Bỏ thao tác đóng gói, tự đóng gói khi đặt đơn (15/12/2026)
- [x] `OrderService.reserve`: thiếu gói đã đóng thì ghi phiếu `packing` (không gắn đơn) từ kg thô của lô rồi mới `reserve`, cùng transaction; kg mỗi gói = quy cách × hệ số kg (`OrderRepository.kgPerUnit`, `insertPackLine`, `lotsFor` trả cả lô chưa đóng).
- [x] `CartRepository.sellable`: số gói còn bán được = gói rảnh + floor(kg thô ÷ kg mỗi gói) theo lô đạt còn hạn; dùng cho giỏ, combo và cột Còn bán được của biến thể.
- [x] Bỏ loại phiếu `dong_goi` (`InventoryService`, `StockSlipRequest`, nút ở `ton-kho.js`); `GET /lo` thêm `kg_con`; màn chi tiết sản phẩm hiện lô và kg còn lại.
- [x] Sửa `SPEC feat-kho` và `docs/api/CRMS-API.md`. Giới hạn: hủy đơn không trả kg thô, gói đã đóng ở lại SKU đó (có `shortcut:` trong code).
- [x] InventoryFlowTest, OrderFlowTest (thêm SKU 5 kg trừ đúng 5 kg, thiếu kg thô thì chặn) qua trên DB thật.

## Chi tiết sản phẩm + lỗi thao tác bảng (14/12/2026)
- [x] `san-pham.js`: thêm cột ID, nút Chi tiết (`?xem=<id>`) hiện ảnh, thông tin, biến thể, tồn theo lô, lịch sử giá; chỉ dùng API có sẵn, không thêm endpoint.
- [x] Ảnh chuyển vào form thêm/sửa sản phẩm, mỗi sản phẩm một ảnh: chọn 1 file, lưu xong mới tải lên; tải ảnh mới thì `ProductService.addImage` thay ảnh cũ. Bỏ màn `?anh=<id>`, nút Ảnh và khối Ảnh ở màn chi tiết. CategoryRuleTest qua.
- [x] `bo.js` `BO.on`: lỗi từ nút trong bảng hiện dải `callout danger` đầu trang thay vì chèn vào ô thao tác. `node --check` qua; chưa chạy trên trình duyệt, chưa commit.

## Đổi font giao diện sang Inter (14/12/2026)
- [x] Thêm Inter v4.1 (OFL) tại `static/css/fonts/`, khai báo `@font-face` và `--font` trong `main.css`, cập nhật `docs/ui/STYLE-GUIDE.md`.

## Sửa hoàn tiền online cho FreshFruit Pay mô phỏng (15/12/2026)
- [x] HoanTienRepository chỉ tính giao dịch success không có ngoại lệ: chữ ký hợp lệ của dữ liệu cũ, hoặc dấu xác nhận mô phỏng do ThanhToanService ghi (gateway vnpay, signature NULL, gia_lap boolean true và ket_qua thanh_cong). Giữ kiểm paid/đủ tiền, điều kiện đơn/khiếu nại, chứng từ và chống hoàn trùng.
- [x] 28 test thanh toán/hoàn tiền qua (10 DB rollback, gồm 4 test mới). Qua cổng mô phỏng thật tới hoàn đơn hủy và hoàn khiếu nại; chặn thất bại/thiếu dấu mô phỏng/chữ ký sai/ngoại lệ/thiếu tiền và gửi trùng. Maven verify loại nhóm DB qua 274 test; git diff --check qua. Tài liệu đã cập nhật, không sửa schema/commit/push. Chưa thử thao tác trực quan trên trình duyệt hoặc chạy toàn bộ nhóm DB khác.

## Lấy develop mới nhất, giữ code khiếu nại (15/12/2026)
- [x] Fetch origin và fast-forward future/ngoc thêm 23 commit tới origin/develop `38cd2ea`. Giữ bản stash dự phòng `a5d2eba`; khôi phục đầy đủ code khiếu nại chưa commit và file mới.
- [x] Gộp xung đột customer/don-hang.js: giữ nút tiếp tục thanh toán từ develop và nút khiếu nại của Ngọc. Không push hoặc sửa DB.
- [x] Maven verify loại nhóm DB: 274 test qua; Node: 31 test qua; kiểm cú pháp JS và git diff --check qua. HEAD khớp origin/develop, không còn conflict; 10 file mới khôi phục khớp stash. Code khiếu nại vẫn chưa commit, không push. Chưa chạy lại nhóm DB sau cập nhật.

## Ngọc: khiếu nại thật từ khách (15/12/2026)
- [x] Thay màn localStorage bằng API tạo/danh sách/chi tiết khiếu nại; khóa đơn và dòng, kiểm sở hữu, thời hạn cấu hình DB, số lượng, chống trùng và ảnh hàng hỏng/thối. Không sửa schema; lưu complaints + complaint_items + complaint_events cùng transaction.
- [x] Khách bổ sung/rút theo trạng thái; ảnh upload theo người dùng. Chủ shop đọc/tiếp nhận/yêu cầu bổ sung/từ chối, duyệt bồi thường dùng lại trang hoàn tiền đã có. Giữ màn đánh giá demo tách biệt.
- [x] Maven verify: 220 test Java qua; Node: 27 test qua; git diff --check qua. Test DB tạo fixture và rollback, kiểm sở hữu/ảnh/số lượng/trùng/thời hạn/lịch sử bồi thường và lỗi thông báo. HTTP thật: trang/API khách và chủ shop 200, sai quyền/CSRF 403, không tồn tại 404, form sai 400. README/API/tài liệu đã cập nhật. Chưa kiểm trực quan mobile; ảnh form hủy chưa tự dọn, danh sách giới hạn 100 yêu cầu mới nhất. Chưa commit/push; không tắt máy trong lượt này.

## Hoàn tiền thủ công và nhận hoàn tối giản (15/12/2026)
- [x] Người dùng giao quyền chốt luồng demo, code, kiểm tra và push future/ngoc, sau cùng tắt máy. Đã thêm shipment_returns/order_refunds trên DB chung, backup riêng ngoài Git trước migration; không thay dữ liệu cũ.
- [x] Kho nhận hàng returning: kiểm đúng số xuất, chỉ nhập lại hàng đạt/lô còn bán được, toàn bộ hỏng vẫn lưu biên bản; đổi returned và đơn delivery_failed cùng transaction với return_in. Chủ shop duyệt hoàn cho đơn đã thu tiền, đủ điều kiện trả hàng/hủy hoặc khiếu nại; xác nhận chuyển khoản bên ngoài có bằng chứng, chống trùng, mỗi đơn một lần.
- [x] Giao diện theo actor, khách xem trạng thái hoàn tiền; Maven verify BUILD SUCCESS 208 test; sau chỉnh lọc dòng khiếu nại chạy lại nhóm HoanTien (11 test, gồm 2 test unit mới). Node 20 test qua. HTTP thật: trang/API chủ shop 200, staff/customer 403, hoàn tiền âm 400; có 4 trường hợp demo đủ điều kiện. Không chuyển tiền thật, không nhập fixture vào DB chung, test DB rollback.
- [x] Đã soát các file stage: không có application-local.yml, .env, backup, ảnh upload hoặc mẫu token/khóa riêng; staged diff check qua. Nhánh đích future/ngoc, không force push/main/develop. Commit/push, đối chiếu remote và shutdown theo yêu cầu được thực hiện sau kiểm tra này, kết quả báo trong phản hồi cuối.

## Ngọc: giao diện giao hàng cho chủ shop & kiểm tra điều kiện nhận hàng hoàn (15/12/2026)
- [x] Task 1 — Bổ sung `/shop-owner/giao-hang`: tạo fragment `templates/shared/giao-hang.html`, JS dùng chung `static/js/shared/giao-hang-quan-ly.js`, view `templates/shop-owner/delivery/giao-hang.html`, route `GiaoHangDemoController` và mục menu `Giao hàng` trong `layout/admin.html` (`owner-`). Giữ nguyên phân quyền `/staff/**` và quyền API hiện có của `SHOP_OWNER`.
- [x] Task 1 — Kiểm thử: bổ sung test render, menu theo actor và phân quyền route `/shop-owner/giao-hang` vs `/staff/giao-hang` trong `GiaoHangDemoControllerTest`, quyền API `SHOP_OWNER` trong `DeliveryReturnToStockControllerTest`, cập nhật `giao-hang-ui.test.cjs` dùng `shared/giao-hang-quan-ly.js`.
- [x] Task 2 — Rà soát tích hợp nhận hàng hoàn (`returning → returned`, `return_in`): dừng triển khai code ghi tồn vì chưa có hàm/hợp đồng `return_in` trong `KhoService` (`shared_context.md`, `feat-kho/SPEC.md`) và schema hiện tại (`stock_documents`, `stock_document_lines`, `shipments`) chưa có cấu trúc lưu số lượng thực nhận, đạt, hỏng, chênh lệch và `returned_by`; đã ghi chi tiết phần cần Tấn/Long/nhóm chốt trong `docs/NGOC-DELIVERY-RETURN.md`. Chưa commit/push.

## Ngọc: yêu cầu hoàn kho sau giao thất bại (15/12/2026)
- [x] Backend: thêm `ReturnToStockRequest`, matcher `POST /api/quan-tri/van-don/*/hoan-kho` (`SHOP_OWNER`, `STAFF`, `WAREHOUSE_STAFF` + CSRF) trong `BaoMatConfig`; `GiaoHangRepository.requestReturn` cập nhật có điều kiện `failed -> returning` theo `lan_giao` snapshot và không có lần giao mở; `GiaoHangService.requestReturn` gửi thông báo `order_status` (`delivery_return_requested`) cho người giao trong cùng `@Transactional`; bổ sung `yeu_cau_hoan_*` trong `SHIPMENT`.
- [x] Frontend: `staff/giao-hang.js` thêm trạng thái/lọc `Chờ hoàn kho` (`returning`), chỉ hiện nút `Yêu cầu hoàn kho` cho `failed`, modal xác nhận có mã vận đơn, người giao, ô lý do có label, chặn rỗng, khóa nút khi gửi và báo lỗi rõ; `field-staff/giao-hang.js` hiện `Chờ hoàn kho`, lý do hoàn và hướng dẫn mang hàng về kho, ẩn nút bắt đầu/kết quả cho `returning`; `giao-hang-chi-tiet.js` hiển thị thời điểm, người yêu cầu và lý do hoàn kho đã escape, giữ lịch sử giao/COD.
- [x] Kiểm thử & tài liệu: thêm `DeliveryReturnToStockControllerTest`, `DeliveryReturnToStockServiceTest`, các ca test DB rollback và lỗi thông báo trong `DeliveryHandoverDbTest`, và test JS trong `giao-hang-ui.test.cjs` + `giao-hang-chi-tiet.test.cjs`; cập nhật `docs/api/CRMS-API.md`, `docs/NGOC-DELIVERY-RETURN.md` (gồm hợp đồng bàn giao cho Tấn). Chưa commit/push.

## Ngọc: xác nhận COD thực thu (15/12/2026)
- [x] Thêm cod_thu vào request hoàn tất; server so với tổng đơn từ DB, chặn thiếu/sai tiền và thiếu ảnh trước khi ghi; online/thất bại không thu COD. Kiểm CAS vận đơn để rollback nếu trạng thái đã đổi.
- [x] Form giao thành công hiển thị số phải thu, ô thực thu trống bắt buộc nhập; cập nhật caller/importer theo API mới và giữ nguyên các thay đổi đang ở máy. javac kiểm importer qua, không chạy nhập lại.
- [x] Maven verify BUILD SUCCESS: 182 test Java qua; 11 test JS qua. DB fixture kiểm tiền đúng/sai, gửi trùng, rollback khi bước đổi trạng thái đơn lỗi. API thật trả 400 cho thiếu/âm/sai COD và thiếu ảnh; so sánh trước/sau dữ liệu vận đơn không đổi. Chưa kiểm tra trực quan mobile; chưa commit/push.

## Cập nhật develop và giữ phần Ngọc đang làm (15/12/2026)
- [x] Fast-forward future/ngoc tới develop `76c6d09` (3 commit mới); lưu tạm và khôi phục cả file chưa tracked.
- [x] Gộp thông báo mới với kiểm trạng thái phân công/bàn giao; giữ nút quay lại và các hook đọc thông báo (`data-read-all`, `notificationDetail`). Điều chỉnh unit test cho NotificationService mới.
- [x] Maven verify BUILD SUCCESS: 170 test Java qua; 9 test JS giao hàng qua, không còn conflict. Khôi phục đủ 12 file từng chưa tracked; giữ các thay đổi cục bộ chưa commit/push.

## Sửa bàn giao khi phân công đã đổi (15/12/2026)
- [x] Gửi ID người giao và mốc phân công đang hiển thị từ hộp xác nhận; kiểm chúng trong cùng UPDATE bàn giao, lệch trả 409. DTO dùng Instant, so sánh DATETIME UTC và giữ độ chính xác mốc trả từ API.
- [x] Cập nhật mọi caller/test/importer theo hợp đồng mới; kiểm thiếu hoặc sai payload, A đổi B và A đổi B rồi về A; fixture DB rollback. javac biên dịch importer thành công, không chạy nhập dữ liệu.
- [x] Maven verify BUILD SUCCESS: 157 test Java; 9 test JS qua. API thật trả 400 cho thiếu/sai body, 409 cho mốc phân công cũ; vận đơn và mốc bàn giao không thay đổi. git diff --check qua. Chưa commit/push.

## Ngọc: tách xác nhận bàn giao khỏi bắt đầu giao hàng (15/12/2026)
- [x] Backend: thêm `POST /api/quan-tri/van-don/{id}/ban-giao` (`SHOP_OWNER`, `STAFF`, `WAREHOUSE_STAFF` trong `BaoMatConfig`), `UPDATE` có điều kiện `assigned -> handed_over` ghi `handed_over_at = NOW(3)` không ghi đè; sửa `GiaoHangService.start()` chỉ nhận `handed_over` hoặc `failed` có dấu bàn giao hợp lệ, bỏ `markHandedOver()`, kiểm số dòng cập nhật trước khi tạo `delivery_attempt`, giữ `shipped_out -> delivering` trong transaction.
- [x] Frontend: `staff/giao-hang.js` thêm trạng thái `Đã bàn giao`, nút `Xác nhận bàn giao` khi đủ điều kiện có modal xác nhận, khóa nút khi gửi qua `postJson()`, tải lại/báo lỗi; `field-staff/giao-hang.js` hiện `Chờ kho bàn giao` cho `assigned`, nút `Bắt đầu giao` cho `handed_over`, giữ `Giao lại` cho `failed` và ghi kết quả cho `in_transit`; giữ màn chi tiết `giao-hang-chi-tiet.js` và thay đổi nút quay lại đang có.
- [x] Kiểm thử & tài liệu: bổ sung `DeliveryHandoverControllerTest`, `DeliveryHandoverServiceTest` (gồm race 2 luồng và rollback AOP), `DeliveryHandoverDbTest` (fixture + rollback trên DB thật), cập nhật `DonHangLuongTest`, `giao-hang-chi-tiet.test.cjs` và `giao-hang-ui.test.cjs`; cập nhật `docs/api/CRMS-API.md` và `docs/NGOC-DELIVERY-HANDOVER.md`. Chưa commit hoặc push.

## Ngọc: chi tiết vận đơn và lịch sử lần giao (15/12/2026)
- [x] Thêm GET chi tiết cho kho và người giao; kiểm phân công trong SQL trước khi đọc lịch sử/dòng hàng. Tái sử dụng schema và quyền hiện có.
- [x] Thêm Xem chi tiết, giao diện đọc DB với trạng thái tải/rỗng/lỗi và Quay lại danh sách; bảo toàn thay đổi nút quay lại đang ở máy.
- [x] Maven verify BUILD SUCCESS: 140 test Java; 4 test JS qua (escape, URL ảnh, múi giờ, rỗng, lỗi/retry). DB test tạo fixture và rollback. API thật kiểm tra 5 trạng thái vận đơn, sai người/thiếu vận đơn 404, sai quyền kho 403; hai trang HTML nhúng script mới. Không đánh giá trực quan mobile trong lượt này.
- [x] Cập nhật API và docs/NGOC-DELIVERY-DETAIL.md. Chưa commit hoặc push phần mới.

## Bổ sung nút quay lại trên toàn bộ màn hình (14/12/2026)
- [x] Rà soát toàn bộ 57 template và 36 file JS: bổ sung nút/link quay lại cho màn hình xác thực (`dang-nhap`, `dang-ky`, `xac-nhan-otp`), cửa hàng & giỏ/thanh toán (`san-pham`, `san-pham-chi-tiet`, `gio-hang`, `dat-hang-thanh-cong`, `ket-qua-thanh-toan`), khách hàng (`don-hang`, `ho-so`, `diem-thuong`, `kho-voucher`, `thong-bao`, `thong-bao/chi-tiet`, `khieu-nai`, `danh-gia`), nhân viên giao hàng (`field-staff/thong-bao`, nút Hủy trong modal `field-staff/giao-hang.js`), và back-office (`shop-owner/don-hang`, `shop-owner/doanh-thu`, các trang `thong-bao` của admin/shop-owner/staff), kèm xử lý trạng thái lỗi trong `customer/don-hang.js`, `demo/cua-hang.js` và `demo/khieu-nai-danh-gia.js`.
- [x] Kiểm tra: `node --check` 4 file JS sửa, kiểm tra quy ước giao diện (không icon/inline style), bổ sung kiểm tra render MockMvc trong `TrangChuControllerTest`, `DuongDanActorTest`, `XacThucControllerTest`, `GiaoHangDemoControllerTest`; `mvn -o verify -DexcludedGroups=db` qua (117 test, 0 lỗi, 0 bỏ qua). Chưa chạy kiểm tra trực quan trên trình duyệt và chưa chạy nhóm test `db`.

## Sắp xếp header thống nhất (14/12/2026)
- [x] Gộp logo/menu/tìm kiếm/tài khoản vào một hàng desktop; bỏ dải nav xanh đậm, nhấn xanh ở logo/active/giỏ hàng, độ cao 44px; tablet/mobile tách tìm kiếm và menu thu gọn.
- [x] GiaoHangDemoControllerTest và DuongDanActorTest qua; HTTP trang chủ/sản phẩm/đăng nhập/CSS trả 200. Đăng nhập khách và giỏ hàng trả 200, trạng thái tài khoản đúng, nav không trùng. Browser host vẫn không kết nối được nên chưa xác minh trực quan/responsive. Chưa commit/push.

## Hero một ảnh đồng nhất (14/12/2026)
- [x] Thay collage bằng ảnh giỏ trái cây tạo riêng, bố cục xanh nhạt/chữ xanh đậm, CTA xanh; chỉnh responsive trong phạm vi hero.
- [x] GiaoHangDemoControllerTest và DuongDanActorTest qua; git diff --check qua. Homepage/ảnh mới trả HTTP 200, xác nhận CSS mới và không còn collage trong HTML. Chưa kiểm tra trực quan browser do công cụ không kết nối ở lượt trước; chưa commit/push.

## Tăng nhận diện xanh cho homepage (14/12/2026)
- [x] Hero xanh đậm, nav xanh, danh mục/voucher xanh nhạt, footer homepage xanh; chỉnh typography, CTA phụ, focus và khoảng cách, giữ thay đổi FE đang có.
- [x] Maven offline verify (loại nhóm db) qua; HTTP homepage/sản phẩm/đăng nhập/CSS và 3 ảnh hero trả 200, xác nhận CSS/HTML mới đang được phục vụ. Công cụ browser/native không kết nối được nên chưa kiểm tra trực quan desktop/mobile. Chưa commit/push.

## Thiết kế lại giao diện trang chủ & khung khách hàng FreshFruit (14/12/2026)
- [x] Thiết kế lại `templates/layout/customer.html` và `static/css/main.css`: header sáng 2 tầng căn lề `.container` (Logo trái, thanh tìm kiếm 44px thống nhất ở giữa, `Tài khoản` dropdown / `Đăng nhập` + `Giỏ hàng` phải; nav `Trang chủ`, `Sản phẩm`, `Voucher`), footer sáng 4 cột gọn (bỏ link `#`), vùng bấm `>= 44px` trên mobile, `top: 100%` cho menu thu gọn.
- [x] Thiết kế lại `templates/guest/home/index.html` và CSS giới hạn trong `body[data-page="home"]`: Hero sáng gọn với 1 CTA chính `Mua sắm ngay`, danh mục ngang tự cân đối kèm số lượng sản phẩm, lưới sản phẩm 4/3/2 cột đồng đều chiều cao (`4 / 3`, tên tối đa 2 dòng, giá và đơn vị không gãy hàng), khối combo tự ẩn khi trống, khối voucher có đủ trạng thái loading/rỗng/lỗi; bỏ section 3 thẻ thừa ở cuối trang.
- [x] Cập nhật `static/js/shared/ui.js`, `static/js/demo/cua-hang.js`, `static/js/customer/combo-cong-khai.js`, `static/js/customer/voucher-cong-khai.js`, `templates/customer/voucher/kho-voucher.html`: đồng bộ `aria-expanded`, fallback ảnh lỗi qua listener không dùng `onerror=`, sửa lỗi `updateCartBadge()` fetch `/api/gio-hang` trên `/dang-nhap`, giữ trạng thái loading/rỗng/lỗi kèm nút thử lại.
- [x] Kiểm tra: `node --check`, `mvn -o verify -DexcludedGroups=db` (114 test qua), và kiểm tra trình duyệt trực tiếp ở 1440px, 768px, 375px (cả khách chưa đăng nhập và `khach@freshfruit.test`), trang `/san-pham`, `/san-pham/44`, `/gio-hang`, `/dang-nhap`. Chưa commit/push.

## Cải thiện frontend homepage FreshFruit (14/12/2026)
- [x] Cập nhật `templates/guest/home/index.html`: chỉnh thứ tự script vào trong `<body>`, phân cấp hero/danh mục/sản phẩm/combo/voucher rõ ràng, bỏ cam kết chưa xác nhận, thêm trạng thái tải/rỗng/lỗi.
- [x] Cập nhật `templates/layout/customer.html` và `static/css/main.css`: bật thanh tìm kiếm header ở 375px/768px không chồng menu, thêm style giới hạn trong `body[data-page="home"]` cho hero, lưới danh mục, thẻ sản phẩm/combo đồng nhất và responsive 375px/768px/1440px.
- [x] Cập nhật `static/js/demo/cua-hang.js`, `static/js/customer/combo-cong-khai.js`, `static/js/customer/voucher-cong-khai.js`: thêm trạng thái loading/rỗng/lỗi, ảnh fallback có sẵn, nút chữ "Thêm vào giỏ", đồng bộ `money()` và badge giỏ hàng (`cart:changed`), hỗ trợ lưu voucher trực tiếp khi đã đăng nhập.
- [x] Kiểm tra thực tế: `mvn -o verify -DexcludedGroups=db` (114 test qua), `node --check`, và kiểm tra trình duyệt tại `http://localhost:8080` ở 1440px, 768px, 375px (không tràn ngang, không lỗi Console/Network). Chưa có dữ liệu combo mở bán và voucher công khai đang phát trên DB hiện tại nên 2 trạng thái có dữ liệu của khối đó chưa kiểm tra trực tiếp; chưa kiểm tra phiên đã đăng nhập trên trình duyệt. Chưa commit/push theo yêu cầu.

## Tài khoản demo theo yêu cầu Quốc Thái (14/12/2026)
- [x] Bổ sung farm_owner và tài khoản Farm Owner/Field Staff vào seed demo trong transaction; giữ quyền mặc định hiện có.
- [x] mvn verify: 120 test qua; chạy lại TaiKhoanDemoTest sau khi thêm transaction cũng qua. Kiểm role, BCrypt và seed chạy lại không tạo trùng.
- [x] HTTP đăng nhập Farm Owner về /, Field Staff về /field-staff/giao-hang; cả hai bị chặn trang Admin (403). Farm Owner chưa có module quản lý riêng trên nhánh này.

## Chạy thử với Railway (13/12/2026)
- [x] Ghi delivery_staff_id của nhân viên đã xác thực vào lần giao; test kiểm người giao được lưu.
- [x] Sửa INSERT dòng đơn SKU/combo thiếu net_paid_snapshot theo schema; test luồng xác nhận snapshot tiền thực trả.
- [x] Test đặt hàng tạo vùng/khung giờ riêng trong transaction; seed vùng Hà Nội demo idempotent theo DEMO_ACCOUNTS; kiểm tra rollback và chạy lại.
- [x] mvn verify: 119 test qua, 0 lỗi, 0 bỏ qua; HTTP đăng nhập khách và API vùng/khung giờ demo hoạt động. git diff --check qua.
- [x] Cập nhật future/ngoc bằng fast-forward từ origin/develop.
- [x] Bỏ ánh xạ packaging_code không tồn tại trong schema và giá trị gán cố định không được dùng.
- [x] Khởi động với Railway; trang chủ localhost:8080 trả HTTP 200.
- [x] Khắc phục lỗi ban đầu thiếu vùng giao, net_paid_snapshot và delivery_staff_id; không sửa schema/SQL.

Agent cập nhật sau mỗi bước.

## Kế hoạch

- [x] Tách `main.css` thành `main.css` (chung), `css/customer/customer.css`, `css/admin/admin.css`; layout nạp thêm file riêng. Chỉ chuyển rule, không đổi nội dung.
- [ ] Duyệt SPEC quản lý tài khoản Admin và amendment OTP; chưa code cho tới khi reviewer duyệt/merge.
- [x] Seed dữ liệu demo idempotent qua service: catalog, kho, vùng/slot Hà Nội và một đơn COD có vận đơn đã phân công; module chưa có backend để trống.
- [x] Demo frontend phần Ngọc theo workbook CRMS dòng 157–173: giao hàng, khiếu nại, đánh giá; tái sử dụng layout và main.css. Dữ liệu localStorage riêng, không API nghiệp vụ hay DB.
- [x] Kiểm tra trình duyệt các trang mới ở 375px/1280px; luồng phân công, bàn giao, bắt đầu giao; cảnh báo COD sai, thiếu ảnh khiếu nại và đánh giá trùng.

- [x] Dựng codebase theo SDD-ADD, cấu hình ponytail.
- [x] Viết quy ước giao diện `docs/ui/STYLE-GUIDE.md`, nạp `main.js` (postJson) trong layout.
- [ ] Mỗi thành viên chạy được `mvn spring-boot:run`, mở được trang chủ.
- [ ] Cả nhóm duyệt `.sdd/constitution.md`, `.sdd/shared_context.md`.
- [ ] Viết spec đầu tiên cho từng feature.
- [x] Viết lại giao diện back-office thành 12 trang tại `/shop-owner/**`, `/staff/**` (nhánh `rewrite-frontend`). Chỉ FE; hợp đồng API đề xuất ở `docs/api/product-inventory.md`.
- [x] Chuyển template về thư mục theo actor, giữ nguyên URL.
- [x] Tách JS demo vào `static/js/demo/` (xóa khi backend xong).
- [ ] Backend cho các API trên, phân quyền Shop Owner / Staff.

## Vướng mắc

- (ghi điều cần người quyết)


## Sửa FE theo luật mới (TanPTH)

- [x] Template: bỏ `style`, `<style>`, `<script>` nội tuyến, `on...`; icon; popup nhiều giao dịch.
- [x] JS: không sinh `style=`/`onclick=`; comment giải thích luồng.
- [x] Đổi đường dẫn API back-office theo `docs/api/CRMS-API.md`.
- Giữ nguyên URL trang và màn `admin/`; không đổi backend, database.
- [ ] Chốt API chưa có trong CRMS-API.md: gia, phieu-nhat, phieu-mua/dong, lo/{id}/tem; xem trong trình duyệt các màn /staff, /shop-owner (cần đăng nhập) và bề rộng 375px.

## Chia màn theo actor (TanPTH)

- [x] admin: tài khoản, khách hàng, cấu hình. shop-owner: tổng quan, duyệt đơn, ngoại lệ, khiếu nại, đánh giá, voucher, doanh thu. staff: giao hàng. field-staff: /field-staff/giao-hang.
- [x] Đã xóa admin/san-pham.html, danh-muc.html, kho.html, route và JS demo tương ứng.

## Đăng nhập, đăng ký (làm theo yêu cầu trực tiếp, chưa có SPEC; package `auth` của Hiếu)

- [x] Form đăng nhập / đăng ký / đăng xuất nối DB (`users`, `roles`, `user_roles`), không đổi schema.
- [x] Cả web phải đăng nhập; phân quyền URL theo vai trò.
- [x] Tài khoản mẫu do app tạo khi khởi động (`freshfruit.demo-accounts`).

## OTP đăng ký Customer (TanPTH)

- [x] Viết SPEC nháp .sdd/specs/feat-auth-otp/SPEC.md.
- [x] Trả lời câu hỏi mở, Hiếu duyệt SPEC.
- [x] PLAN, TASKS.
- [x] Duyệt PLAN, code (mvn verify qua).
- [ ] Cấu hình SMTP, thử gửi mail thật; /ponytail-review branch.

## Tách thông báo theo actor (TanPTH, package `notification` của Hiếu)

- [x] Trang riêng `/admin|/shop-owner|/staff|/field-staff/thong-bao`, dữ liệu mẫu; link menu theo khu vực đang xem.

## Backend nghiệp vụ, trừ khuyến mãi / voucher / combo (TanPTH, làm theo yêu cầu trực tiếp, chưa có SPEC)

- [x] 1. Danh mục, sản phẩm, ảnh, biến thể, giá, nhà cung cấp (package `catalog`) + dữ liệu mẫu.
- [ ] 2. Phiếu mua, lô, kho, phiếu kho (`inventory`) + màn staff, shop-owner.
- [ ] 3. Cửa hàng công khai, giỏ, checkout, đơn hàng; nối màn khách (đang chạy localStorage).
- [ ] 4. Duyệt đơn, xuất kho, vận đơn, giao hàng.
- [ ] 5. Khiếu nại, đánh giá, thông báo.
- [ ] 6. Tài khoản, địa chỉ, cấu hình, báo cáo.
- [ ] 7. Thanh toán VNPay (cần khóa sandbox).
- [ ] 8. Mùa vụ, canh tác, thu hoạch, truy xuất (chưa có màn hình).

## Bỏ dữ liệu demo sản phẩm, cửa hàng đọc DB (TanPTH, theo yêu cầu trực tiếp)

- [x] `GET /api/san-pham` công khai; trang chủ, danh sách, chi tiết, giỏ đọc từ DB.
- [x] Xóa `util/DemoCatalog`; giữ lại việc tạo loại cây mặc định.
- [x] Bỏ `PRODUCTS`, `CATEGORIES` viết cứng trong `demo/cua-hang.js`.
- [x] Ghi SQL dọn dữ liệu mẫu vào `plans/reports/`, người dùng tự chạy.
- Chưa làm: tồn kho khả dụng, chọn biến thể ở trang chi tiết (làm cùng bước kho).

## Làm sạch dữ liệu giả để test luồng (TanPTH, theo yêu cầu trực tiếp)

- [x] Bỏ dữ liệu mẫu trong JS và template; ngừng bán sản phẩm mẫu, ẩn danh mục (không xóa DB).
- [ ] Người dùng chạy SQL trong `plans/reports/cleanup-261212-0012-sample-catalog-report.md` nếu muốn xóa hẳn.

## Kho: phiếu mua, lô, tồn, phiếu kho (TanPTH, bước 2, theo yêu cầu trực tiếp, chưa có SPEC)

- [x] Phiếu mua: danh sách, chi tiết, lập phiếu, kiểm chất lượng từng dòng (lô sinh khi kiểm).
- [x] Lô: danh sách, chi tiết, giá nhập.
- [x] Tồn kho, tổng quan; phiếu kho: đóng gói, hao hụt, hủy, điều chỉnh; danh sách, chi tiết.
- Để bước 4: xuất kho, hoàn hàng (cần đơn hàng thật). Không làm: ảnh QR (cần thêm thư viện), khóa lô hết hạn tự động.

## Luồng khách -> kho -> giao hàng (TanPTH, bước 3 và 4)

- [x] Địa chỉ, vùng giao, khung giờ: DiaChiController/Service/Repository.
- [x] Giỏ hàng lưu DB: GioHangController/Service/Repository, customer/gio-hang.js.
- [x] Đặt đơn từ giỏ, giữ tồn theo lô, hủy, duyệt, từ chối, xác nhận đã nhận: DonHangController/Service/Repository, customer/thanh-toan.js, customer/don-hang.js, shop-owner/don-hang.js.
- [x] Xuất kho quét QR, vận đơn, phân công, giao, giao lại: XuatKhoService, GiaoHangService, staff/xuat-kho.js, staff/giao-hang.js, field-staff/giao-hang.js.
- [x] Test luồng DB thật: DonHangLuongTest.
- [ ] Thanh toán online VNPay (cần khóa sandbox), hoàn hàng nhập kho, hết hạn giữ hàng tự hủy, tự hoàn tất sau giao.
- [ ] Khiếu nại, đánh giá, thông báo, tài khoản, cấu hình bán hàng, báo cáo: còn dùng JS mẫu.

## Khuyến mãi, voucher, điểm, combo, chiến dịch (TanPTH, theo yêu cầu trực tiếp, chưa có SPEC)

- [x] Đợt 1 - Tài khoản Admin: lời mời đặt mật khẩu qua OTP, khóa/mở, đổi quyền, tạo Shop Owner, thu hồi phiên; màn dmin/account/tai-khoan.html + static/js/admin/tai-khoan.js.
- [x] Đợt 2 - Khách: kho voucher, điểm thưởng, tính lại tiền ở thanh toán (voucher + điểm), lịch sử mua gồm đơn guest; voucher công khai cho khách chưa đăng nhập ở trang sản phẩm.
- [x] Đợt 3 - Shop: VoucherShopService/Controller + shop-owner/voucher/khuyen-mai.html + shop-owner/khuyen-mai.js; lọc theo trạng thái tính theo giờ, sửa có điều kiện, đổi trạng thái, thống kê da_luu/da_dung/con_lai/tong_giam, cấp voucher bồi thường (SL 1 + ghi customer_vouchers).
- [x] Đợt 4 - Quy tắc điểm (CauHinhDiemService/Controller, màn dmin/config/cau-hinh-diem.html), combo (ComboService/Controller, màn shop-owner/catalog/combo.html), chiến dịch (ChienDichService/Controller, màn shop-owner/catalog/chien-dich.html). Combo đã có đơn thì chặn đổi thành phần, buộc ngừng bán và tạo bản mới.
- [x] Test: VoucherShopServiceTest (12), ComboServiceTest (7), ChienDichServiceTest (6), CauHinhDiemServiceTest (1), QuyenApiKhuyenMaiTest (8).
- [x] Đợt 5 - `mvn -o verify -DexcludedGroups=db` qua (97 test); rà mock/inline style trên các màn khuyến mãi, bổ sung mô tả docs/api cho endpoint thiếu (`/api/quan-tri/vai-tro`).
- [ ] Còn lại (thủ công): `/ponytail-review branch` trước khi mở PR - môi trường này không có lệnh ponytail chạy được.

## Sửa lỗi tải Voucher/Combo/Chiến dịch (13/12/2026)
- [x] `VoucherRepository`, `ComboRepository`, `ChienDichRepository`: thêm dấu cách khi nối `COT` vào `SELECT`/`FROM`.
- [x] `VoucherRepository`: bỏ cột `recipient_user_id` (DB hiện tại không có), dùng `customer_vouchers` để xác định voucher riêng và người nhận.
- [x] Thêm `DanhSachBanHangRepositoryTest` (tag db) chạy 3 câu SELECT thật; đã pass với DB local.
- [x] Verify full (`mvn -o verify -DexcludedGroups=db`, 102 test) và test DB riêng đã qua; API voucher/combo/chien-dich sau restart trả 200 (combo có dữ liệu), hết lỗi "Dữ liệu không được chấp nhận".

## Sửa mua combo, dùng voucher và chuyển cấu hình điểm (13/12/2026)
- [x] Voucher: `VoucherRepository.khoCuaKhach` sửa lỗi truyền 4 tham số cho 3 `?` (409 khi mở kho/checkout); `apDungDuoc` cho phép voucher công khai đã lưu dùng được dù có nhiều khách cùng lưu.
- [x] Combo: thêm `POST /api/gio-hang/dong/combo`, đọc dòng combo trong giỏ, `DonHangService` ghi `order_items.combo_id` và giữ tồn theo từng thành phần `combo_items`.
- [x] `DonHangRepository`: bỏ cột `net_paid_snapshot` không tồn tại trong DB hiện tại; tính tiền thực trả từ `quantity * unit_price_snapshot - discount_snapshot`.
- [x] Cấu hình điểm chuyển từ Admin sang Shop Owner: route `/shop-owner/cau-hinh-diem`, JS/template mới, nav shop-owner, bỏ khỏi `ADMIN_ACCOUNT_APIS`; test quyền cập nhật.
- [x] Verify: `mvn -o test -DexcludedGroups=db` qua; live test voucher wallet 200, thêm combo 200, đặt đơn COD có voucher + 2 combo thành công (đơn #6 giảm 26.000đ), `/shop-owner/cau-hinh-diem` 200, `/admin/cau-hinh-diem` 403.
- [ ] `/ponytail-review branch` trước PR (chưa có lệnh trong môi trường này).

## Hiển thị combo và luồng lấy voucher cho khách (13/12/2026)
- [x] `ComboRepository.dangBan`, `ComboService.dangBan`, `ComboKhachController`: API công khai `/api/combo/cong-khai` chỉ trả combo `active` có ít nhất một thành phần.
- [x] `templates/guest/product/san-pham.html` + `static/js/customer/combo-cong-khai.js`: khối "Combo đang mở bán" gọi API mới, tự ẩn khi không có dữ liệu; chưa có nút mua combo.
- [x] `BaoMatConfig`, `docs/api/CRMS-API.md`: thêm endpoint công khai; giải thích khách lưu voucher qua `/api/voucher/{id}/luu` và checkout chọn mã.
- [x] Restart app, test `/api/combo/cong-khai` trả đúng combo `combo nuoc1` đang `active`, `/san-pham` nhúng script mới; `mvn -o test -DexcludedGroups=db` qua.
- [x] Thêm khối combo + voucher công khai vào `templates/guest/home/index.html`; restart app để nạp template.
- [x] Tạo voucher công khai mẫu `CHAO2026` (giảm 10%, trần 30.000đ, đơn tối thiểu 100.000đ, hạn 31/12/2026) qua `POST /api/quan-tri/voucher`.
- [x] Browser QA: `/` và `/san-pham` đều render `combo nuoc1` và `CHAO2026`, không có console error / failed request. Ảnh QA tạm đã xóa.
- [ ] `/ponytail-review branch` trước PR (chưa có lệnh trong môi trường này).

## Sửa luồng gửi mail lời mời (13/12/2026)
- [x] `OtpService.newCode` chỉ thu hồi mã cũ sau khi xác nhận có mã mới, tránh mất OTP khi SMTP báo lỗi.
- [x] `TaiKhoanQuanTriServiceTest`, `XacThucControllerTest`: bổ sung/sửa test SMTP trả lỗi và hành vi chờ 60 giây; 21/21 test tập trung qua.
- [x] `static/js/admin/tai-khoan.js`: thay toast tự mất bằng modal rõ "chưa gửi được email / kiểm tra SMTP / thử lại sau 60 giây".
- [x] Cấu hình SMTP thật qua biến môi trường `MAIL_USERNAME`, `MAIL_PASSWORD`; đã thử gửi OTP thành công.

## Sửa nút thanh toán khi giỏ có combo (13/12/2026)
- [x] Nguyên nhân: `GioHangRepository.items()` lấy `ton_kha_dung` bằng tồn của `v.id`, nhưng dòng combo có `v.id = NULL` nên luôn ra 0; JS hiểu `so_luong > ton_kha_dung` và disable nút "Tiến hành thanh toán".
- [x] Sửa repository tính tồn combo = MIN(FLOOR(tồn từng thành phần / số lượng trong combo)) và vẫn trả 0 nếu combo ngừng bán/hết thành phần.
- [x] Sửa JS giỏ: phân biệt combo/dòng sản phẩm khi hiện cảnh báo; combo hết thành phần thì báo xóa, không disable vô lý; đồng bộ nút "Cập nhật giá mới".
- [x] Unit test (`mvn -o clean test -DexcludedGroups=db`) qua.
- [ ] DB test `GioHangRepositoryTest` chưa chạy được trong môi trường này: MySQL local từ chối credentials mặc định; cần chạy lại trên máy có `application-local.yml` đúng.

## Đổi luồng mời Admin sang gửi mật khẩu (13/12/2026)
- [x] `XacThucService`, `NguoiDungRepository`: tạo tài khoản `active` với mật khẩu ngẫu nhiên lưu BCrypt; gửi lại cũng sinh mật khẩu mới. Không ghi `auth_tokens` cho luồng này.
- [x] `OtpService`: bỏ `otp_reset`/`consumeInvitationCode`; giữ nguyên OTP đăng ký.
- [x] Xóa `MatKhauController`, `DatMatKhauRequest`, template `/dat-mat-khau`; bỏ matcher tương ứng trong `BaoMatConfig`.
- [x] `TaiKhoanQuanTriService`, JS Admin, docs/spec/shared_context: email chứa mật khẩu, giao diện "Gửi lại mật khẩu"; không trả mật khẩu ra JSON.
- [x] Chạy `mvn -o verify -DexcludedGroups=db` qua (101 test); thử tạo tài khoản thật qua API Admin trả 201/`active`/`daGuiLoiMoi=true`, gửi lại mật khẩu trả 200 và log không có lỗi SMTP.

## Giới hạn sử dụng voucher theo khách (13/12/2026)
- [x] Thêm giới hạn số lần mỗi khách dùng cùng một voucher tại form tạo voucher; mặc định 1.
- [x] Lưu cấu hình theo voucher trong `app_settings` (không đổi schema/SQL), kiểm tra ở checkout và khóa voucher khi đặt đơn để chặn vượt giới hạn đồng thời.
- [x] Cập nhật hợp đồng API/tài liệu và thêm test tạo voucher, lượt dùng vượt ngưỡng, khóa voucher.
- [ ] Chạy test Maven; môi trường hiện không có lệnh `mvn` và VS Code không có test controller Java.

## Chủ shop điều chỉnh điểm thành viên (13/12/2026)
- [x] Thêm tìm khách hàng và form cộng/trừ điểm trên màn quy tắc điểm; không cho số dư âm.
- [x] Ghi giao dịch `adjust` bất biến, khóa số dư để đồng bộ với checkout.
- [x] Thêm API chỉ dành cho Shop Owner, cập nhật thống kê điểm và test quyền/nghiệp vụ; không sửa schema/SQL.
- [x] Kiểm tra: `mvn -o verify -DexcludedGroups=db` qua (114 test); `node --check` và `git diff --check` qua.

## Đặt hàng phần không cần DB chạy (13/12/2026, Long)
Thứ tự: 1 giờ mở cửa → 2 thanh toán giả lập → 3 mở online trong place() → 4 job hủy quá hạn → 5 gộp giỏ. Logic quyết định tách hàm thuần, test JUnit/Mockito (không @SpringBootTest, không tag db). Không đổi entity/DB.

### 1. Giờ mở cửa (SPEC 2.3)
- [x] `service/StoreHours` (record thuần): `dangMo(Clock)` mở khi giờ mở ≤ bây giờ < giờ đóng (VN); `moLaiLuc(Clock)`; `tuChuoi(mo, dong)` kiểm `HH:mm` và mở < đóng. Test `StoreHoursTest`.
- [x] `repository/SalesSettingsRepository`: đọc/ghi `store_open_time`, `store_close_time` trong `app_settings` (thiếu/hỏng → 07:00–21:00).
- [x] `service/StoreHoursService`: `doc`, `luu`, `kiemTraDangMo()` ném 409 `STORE_CLOSED` kèm giờ mở lại. `LoiApiException` thêm mã lỗi riêng (mặc định vẫn là tên HTTP status).
- [x] `DonHangService.tinhTam`, `place` gọi `kiemTraDangMo()` (place: sau bước chống trùng, gửi lại khóa cũ vẫn nhận đơn đã tạo).
- [x] `controller/StoreHoursController`: GET/PUT `/api/quan-tri/cau-hinh/gio-mo-cua`, chỉ SHOP_OWNER (cả GET); test quyền WebMvcTest.
- [x] Màn chuyển từ admin sang shop-owner (Long duyệt 13/12): `templates/shop-owner/config/cau-hinh-ban-hang.html` + `static/js/shop-owner/cau-hinh-ban-hang.js`, route `/shop-owner/cau-hinh-ban-hang`; xóa màn admin cũ và phần demo cấu hình trong `demo/thanh-toan-cau-hinh.js`; chỉ giữ hai ô giờ.
- [x] `customer/thanh-toan.js` + `thanh-toan.html`: 409 `STORE_CLOSED` từ tinh-tam/don-hang hiện `#ckClosed` (kèm giờ mở lại) và tắt nút Đặt hàng; tính tạm thành công thì bật lại. `StoreHours.HH_MM` dùng `ResolverStyle.STRICT` ("24:00" bị từ chối).
- [x] Verify: `mvn -o clean verify` 131 test, chỉ 4 test DB lỗi do thiếu `product_variants.packaging_code` (chờ SQL của Tấn). `StoreHoursTest` 6, `StoreHoursApiPermissionTest` 3 qua. `DonHangLuongTest` mock `StoreHoursService` để không phụ thuộc giờ chạy.

### 2. Thanh toán online giả lập (SPEC 2.5)
- [x] `service/PaymentResult` (thuần): `quyetDinh(trạng thái đơn, hạn thanh toán, trạng thái giao dịch, thành công?, bây giờ)` → XAC_NHAN_DON / DANH_DAU_THAT_BAI / GHI_LATE_PAYMENT / GHI_PAID_AFTER_CANCEL / BO_QUA_DA_XU_LY / KHONG_HOP_LE. Test đủ nhánh.
- [x] `repository/PaymentRepository` (payment_transactions): khóa đơn, tìm giao dịch còn hạn, tạo giao dịch, khóa giao dịch kèm đơn (FOR UPDATE), ghi kết quả có điều kiện `status_code IN ('created','expired')`, đọc kết quả. `DonHangRepository.xacNhanDaThanhToan`: một UPDATE `pending_payment → pending_confirm` + `payment_status_code = paid`.
- [x] `service/PaymentService` (@Transactional): `taoLink` (khóa đơn, của mình, `pending_payment`, còn hạn; dùng lại giao dịch `created` còn hạn để một đơn chỉ có một link sống), `giaLap` (kiểm chủ đơn rồi gọi chung `xuLy` với IPN sau này), `xuLyKetQua(ma, ...)` cho IPN, `ketQua` chỉ đọc. Test Mockito.
- [x] `controller/PaymentController`: POST `/api/thanh-toan/tao-link`, POST `/api/thanh-toan/gia-lap/{ma}`, GET `/api/thanh-toan/ket-qua?ma=`. Trang `/thanh-toan/gia-lap` (mới) và `/thanh-toan/ket-qua` (bỏ demo).
- [x] Bỏ `amount_mismatch`: SPEC 2.5, business.md, demo ngoại lệ thanh toán.
- [x] Verify: `mvn -o clean verify`, chỉ 4 test DB lỗi do `packaging_code`. `PaymentResultTest` 6, `PaymentServiceTest` qua. SQL mới (FOR UPDATE trên JOIN, đọc `payment_due_at`) chưa chạy trên DB thật.
- [x] Sau review mục 2: thêm test `late_payment` và `KHONG_HOP_LE` (409, không ghi) vào `PaymentServiceTest` (10 test); bỏ `xuLyKetQua` chưa ai gọi và trường `het_han` không dùng; ghi ca "đơn đã qua bước chờ thanh toán" vào SPEC §6. `mvn -o clean verify` 147 test, chỉ 4 test DB lỗi do `packaging_code`.

### 3. Mở đặt đơn online (SPEC 2.4)
- [x] `DonHangService.place`: bỏ chặn `phuong_thuc = online`; đơn online ghi `pending_payment`, `payment_due_at` = NOW + `order_hold_minutes` (đã có sẵn trong `DonHangRepository.insertOrder`).
- [x] `customer/checkout/thanh-toan.html` + `thanh-toan.js`: bật lựa chọn online; đặt xong gọi `tao-link` rồi chuyển sang cổng giả lập; tạo link lỗi thì về chi tiết đơn.
- [x] `customer/don-hang.js` (chi tiết đơn): nút "Thanh toán" cho đơn online `pending_payment`, gọi `tao-link`.
- [x] Rủi ro hàng bị giữ khi chưa có job: đã xử lý ở mục 4 (commit chung mục 3 + 4).

### 4. Job hủy đơn quá hạn (SPEC 2.6)
- [x] `FreshFruitApplication`: `@EnableScheduling`.
- [x] `service/OverdueOrderCancelJob`: `@Scheduled` mỗi phút (chờ 1 phút sau khi khởi động), lấy tối đa 100 đơn, hủy từng đơn; đơn lỗi ghi log, không chặn đơn sau.
- [x] `DonHangService.donQuaHan`, `huyQuaHan` (mỗi đơn một transaction): `DonHangRepository.cancelOverdue` một UPDATE có điều kiện (`pending_payment`, quá hạn theo NOW(3)) → `cancelled`, `expired`, lý do "Quá hạn thanh toán", người đổi NULL; rồi phiếu `release` (`created_by` = khách của đơn) và `hoanDiemKhiHuy`.
- [x] Test Mockito: `OverdueOrderCancelJobTest` (1), `OverdueCancelTest` (2). `mvn -o clean verify` 150 test, chỉ 4 test DB lỗi do `packaging_code`.
- [x] Một đồng hồ cho mọi mốc hạn: `config/ClockConfig` (bean `Clock`, múi Asia/Ho_Chi_Minh), `ThoiGian.utc(clock)` để ghi/so cột datetime (UTC). `place()` tự tính `payment_due_at` = bây giờ + `holdMinutes`; `overdueOnline`/`cancelOverdue` nhận `now` làm tham số (`payment_due_at < ?`), không còn NOW() trong SQL so hạn. `StoreHoursService`, `PaymentService` dùng bean thay cho đồng hồ tự tạo. Test: đúng hạn vẫn nhận thanh toán, job truyền đúng mốc. `mvn -o clean verify` 154 test, chỉ 4 test DB lỗi do `packaging_code`.

### 5. Giỏ khách và gộp giỏ (SPEC 2.2, phần không phụ thuộc Hiếu)
- [ ] `service/CartMerge` (thuần): `gop(giỏ tài khoản, giỏ tạm)` cộng số lượng theo biến thể/combo, tối đa 99; `quyetDinh(tạm có hàng, tài khoản có hàng, từ thanh toán)` → KHONG_LAM_GI / CHUYEN_HET / GOP_VA_THANH_TOAN / HOI. Test.
- [ ] `util/GuestCartCookie`: cookie `ff_guest` (64 ký tự ngẫu nhiên, HttpOnly, 7 ngày): đọc, đặt, xóa; Hiếu dùng lại khi xóa cookie sau đăng nhập.
- [ ] `GioHangRepository`: giỏ theo `carts.guest_token` (tạo, tìm, xóa), các thao tác dòng theo `cart_id` thay vì `user_id`.
- [ ] `GioHangService`: thao tác giỏ cho khách đã đăng nhập hoặc giỏ tạm; `trangThai` trả `{dong, can_hoi_gop, so_dong_gio_tam}`; `chonGop(gop|bo)`; `sauDangNhap(guestToken, userId, tuThanhToan)` cho Hiếu.
- [ ] `GioHangController` + `BaoMatConfig`: API giỏ mở cho khách chưa đăng nhập (trừ `/gop`); POST `/api/gio-hang/gop`.
- [ ] JS: `gio-hang.js` (hộp hỏi gộp), `thanh-toan.js` và `demo/cua-hang.js` đọc `dong`; khách chưa đăng nhập thêm được vào giỏ (`cua-hang.js`, `combo-cong-khai.js`, `ui.js` PUBLIC_PATHS có `/gio-hang`).

### 6. Test DB luồng online (DonHangLuongTest, method riêng)
- [ ] `@MockitoBean Clock` trả `Clock.fixed` (mặc định giờ thật nên luồng COD không đổi). Đặt online ở mốc 2000-01-01 UTC để hạn của đơn thử sớm hơn mọi đơn thật trên DB chung, job chỉ hủy đơn thử.
- [ ] Đặt online → `pending_payment`, hạn = giờ Clock + `order_hold_minutes`, giữ kho, xóa giỏ; `taoLink` → giao dịch `created`; giả lập thành công → `pending_confirm` + `paid`.
- [ ] Đơn online thứ hai (dùng điểm nếu cấu hình cho phép): đúng mốc hạn job không hủy; hạn + 1 giây job hủy, nhả kho (`created_by` = khách), hoàn điểm.

### 7. Thông báo đơn online (Long chốt 15/12)
- [ ] `DonHangService.place`: online chỉ báo khách "chờ thanh toán, hạn <giờ VN>"; COD giữ hai thông báo cũ (tách `baoDatDon`, `baoChoXacNhan`).
- [ ] `PaymentService`: thành công (`XAC_NHAN_DON`) gọi `baoDaThanhToan` (khách + shop); thất bại còn hạn chỉ báo khách "thanh toán lại trước <hạn>" (SPEC 2.5: thất bại không hủy đơn), quá hạn thì không báo vì job sẽ báo hủy.
- [ ] `huyQuaHan`: hủy được thì báo khách "đã hủy vì quá hạn thanh toán", không báo shop.
- [ ] Test Mockito: `PaymentServiceTest`, `OverdueCancelTest`, test `baoDatDon` online/COD.
- [ ] Sau review: thất bại chỉ báo "thanh toán lại" khi đơn còn `pending_payment`; test DB kiểm shop chưa được báo lúc đặt online, được báo sau khi trả.
- [ ] `DonHangService.cancel`: sửa điều kiện báo shop trong cancel (dòng Hiếu thêm), cần báo Hiếu trong PR. Chỉ báo shop khi hủy từ `pending_confirm`; đơn online chưa trả thì shop chưa từng được báo.

### 8. Đơn của tôi: không lộ dữ liệu đơn guest (15/12)
- [x] (16/12: bỏ hẳn gom đơn Guest, lịch sử mua chỉ có đơn của chính tài khoản) `DonHangService.lichSuMua`: dòng `don_guest` chỉ trả `ma, ngay_dat, ngay_giao, tong_tien, trang_thai, don_guest` (bỏ `khach`, `sdt_khach`, `user_id`, địa chỉ...).
- [ ] Test Mockito `MyOrdersTest`: dòng guest chỉ có 6 khóa; xem, hủy, xác nhận đã nhận đơn người khác trả 404.

### 9. Chốt nghiệp vụ ngày giao, phí ship, FreshFruit Pay, đơn của tôi (15/12, chưa code)
- [x] Áp vào SPEC feat-dat-hang (2.3, 2.4, 2.5, 2.6, 2.7, mục mới 2.8 phí ship, 2.9 thông báo, 3–8), `docs/api` (bỏ `khung-gio`, thêm `ngay-giao`, thân `tinh-tam`/`don-hang`, FreshFruit Pay, dòng `don_guest`), business.md (phần của Long, đánh dấu chờ nhóm đồng ý).
- [x] Code ngày giao + phí ship (15/12): `DeliveryDate`, `ShippingFee` (+ test thuần); `GET /api/dat-hang/ngay-giao`; `tinh-tam` nhận `ngay_giao`, trả `loai_don, phi_co_ban, phu_phi_lo, con_thieu_de_mien_phi, giai_thich`; `place()` kiểm ngày, khóa `delivery_slots` theo id, sức chứa ngày (không có khung bật thì `max_orders_per_slot`), `slot_id` = NULL, ghi `ship_fee_snapshot`; cấu hình `freshfruit.ship.*` là mặc định trong `@Value` (10 kg, 20.000 đ); ngưỡng miễn phí mặc định qua `fn_setting_int`; test DB `datTheoNgayPhiShipVaNgayDay`.
- [x] Checkout tối thiểu: bỏ chọn khung giờ, `<select>` ngày tạm (bỏ kết quả cũ khi đổi địa chỉ), dòng giải thích phí ship.
- [x] `han_thanh_toan` (ISO UTC) ở `GET /api/don-hang`, `/{id}`, `ket-qua`; dòng combo kèm `thanh_phan` (đọc combo hiện tại, `shortcut:`); test `MyOrdersTest`.
- [x] Đơn của tôi: phương thức ở danh sách, "Tiếp tục thanh toán" + đếm ngược (danh sách, chi tiết), món trong combo, bỏ ô SKU trống; cổng FreshFruit Pay (mô phỏng) có đếm ngược; đổi chữ VNPay ở file của Long.
- [x] Giao diện đặt hàng: danh sách ngày dạng nút (theo `ngay-giao`, ngày đủ đơn khóa "Đã đủ đơn", ngày chưa giao được không hiện); tóm tắt tách tiền hàng, phí giao hàng, phụ phí lô, `giai_thich`, "Mua thêm X để được miễn phí ship"; lỗi `DELIVERY_DATE_FULL`/`STORE_CLOSED`/`ngay_giao` lúc đặt báo dễ hiểu và tải lại ngày, giỏ giữ nguyên; bỏ `khung_gio_id` khỏi `DatHangRequest`. (Tên cổng, đếm ngược, phương thức, ô SKU: xong ở dòng trên.)
- [x] Bỏ màn "Ngoại lệ thanh toán" (15/12): gỡ mục menu ở `layout/admin.html`, route `/shop-owner/ngoai-le-thanh-toan` ở `TrangDonHangController`; SPEC mục 7, docs/api đánh dấu bỏ. Đã xóa template `shop-owner/payment/ngoai-le-thanh-toan.html` và `demo/thanh-toan-cau-hinh.js` (Long đồng ý 15/12).
- [ ] Chờ người khác: Tấn (chữ VNPay ở `don-hang-ui.js`, màn shop-owner; Q4 phiếu kho), Ngọc (nhãn/màu `STATUS`, lọc vận đơn theo khung giờ), Hiếu (`sauDangNhap`).

## Tối ưu tốc độ danh sách sản phẩm công khai (14/12/2026)
- [x] Đưa lọc sản phẩm đang bán/danh mục hiển thị xuống DB; gom truy vấn biến thể, giá hiện hành, ảnh theo danh sách ID để tránh N+1 qua DB từ xa.
- [x] Kiểm tra giữ nguyên giá, SKU, ảnh đại diện: test `QuyTacDanhMucTest` (3/3) qua; API trả 35 sản phẩm trong 0,6–1,1 giây qua 4 lần đo (trước đó 6,4–18,4 giây). Homepage và ảnh WebP trả 200.
- [x] Tối ưu truy vấn catalog từ N+1 sang 3 lượt lấy theo lô sau danh sách sản phẩm; ảnh hero chuyển PNG 2,51 MB sang WebP 189 KB (~92% nhỏ hơn).
- [x] Nới chiều rộng container desktop từ 1200 lên 1440 px để giảm khoảng trống hai lề trên màn hình lớn; giữ nguyên padding và breakpoint nhỏ.

## Dữ liệu demo liên kết toàn bộ module (14/12/2026)
- [x] Kiểm tra schema/trigger thật; nhập 1.084 bản ghi mới trên 40 bảng có tiền tố DEMO; không đổi schema hoặc xóa dữ liệu hiện có.
- [x] Importer thủ công `tools/demo/DemoData.java` + `Import-Demo.ps1`: hai transaction, hai marker chống trùng; 43 đơn, 28 vận đơn, 38 lô, 9 voucher, 4 combo, trang trại và hậu mãi.
- [x] Assert số lượng/snapshot tiền và tồn kho; xác minh 53 bảng trước/sau, không có tồn âm; đăng nhập 5 tài khoản và 14 lượt gọi API dữ liệu trả 200; hai lần chạy lại đều bỏ qua. Hướng dẫn tại `docs/DEMO-DATA.md`.
- [x] Ghi giới hạn: khiếu nại/đánh giá dùng localStorage, một số màn trang trại và thanh toán online chưa nối đầy đủ nên dữ liệu DB chưa hiện hết trên UI. Đã chạy importer thật, assertion DB, kiểm tra cú pháp PowerShell và API.

## Kiểm tra trước khi đẩy future/ngoc (14/12/2026)
- [x] Sửa test giỏ combo dùng nhầm `users.user_id` thành `users.id`; transaction test rollback sau khi kiểm tra.
- [x] `mvn -o verify`: BUILD SUCCESS, 121 test qua, không lỗi; đóng gói JAR thành công. `node --check` cho 4 file JS thay đổi và `git diff --check` qua.
- [x] Chỉ đưa source, ảnh WebP và tài liệu/công cụ demo vào commit; file cấu hình kết nối riêng được Git bỏ qua. Nhánh remote cùng điểm gốc, không cần merge.

## Lọc sản phẩm theo mùa (14/12/2026)
- [x] `demo/cua-hang.js`: đọc `mua` từ API, lọc sản phẩm nổi bật theo mùa hiện tại và bật bộ lọc `#shopSeason`; giữ nguyên các luồng khác.

## Gộp develop vào future/ngoc để xử lý PR #17 (14/12/2026)
- [x] Giữ giao diện mới, tải lại khi lỗi, ảnh thay thế và bộ lọc mùa từ develop; danh sách nổi bật lấy tối đa 8 sản phẩm theo mùa, thiếu thì dùng danh sách đang bán.
- [x] API trả thêm `mua`; fetch mùa cùng truy vấn sản phẩm để giữ tốc độ truy vấn theo lô, không phát sinh một truy vấn cho mỗi sản phẩm.
- [x] `mvn -o verify`: BUILD SUCCESS, 121 test qua; API trả 35 sản phẩm đều có mùa (~1,3 giây). Kiểm tra JS: lọc sản phẩm theo mùa và fallback khi không có sản phẩm đúng mùa qua; `node --check` và `git diff --check` qua.

## Gộp origin/develop vào Hieu (14/12/2026)
- [x] Giữ API danh sách theo lô từ develop và route chi tiết sản phẩm Hiếu; ghép UI tải lại khi lỗi với mapping dữ liệu mùa vụ.
- [x] Gộp test tối ưu danh sách và kiểm tra sản phẩm ẩn; rà conflict và route.

## Ngọc: hẹn giao lại (15/12/2026)
- [x] API/DTO hẹn giờ tương lai, CAS trạng thái và số lần giao; lưu lý do qua thông báo trong cùng transaction, giữ nguyên lần giao cũ.
- [x] Kho có form hẹn; người giao thấy giờ Việt Nam, chờ đến lịch; chi tiết có lịch sử hẹn.
- [x] `mvn -o verify`: BUILD SUCCESS, 186 test qua; Node 14 test giao hàng qua. Kiểm tra quyền/CSRF, ngày, hẹn trùng/snapshot cũ, bắt đầu đúng giờ, giữ lịch sử/COD và rollback nếu thông báo lỗi. Hợp đồng: `docs/NGOC-DELIVERY-RESCHEDULE.md`.
- [x] API thật trên localhost: kho/người giao 200, giờ quá khứ 400 và chi tiết trước/sau không đổi. Hai vận đơn demo thất bại có mốc bàn giao hợp lệ. Chưa commit/push, chưa kiểm tra trực quan trên mobile.

## Tấn nhờ bổ sung hợp đồng/chứng từ DB (15/12/2026)
- [x] DB Railway 9.7.4, sao lưu JSON + SHOW CREATE TABLE hai bảng trước DDL vào thư mục riêng ngoài Git. Người dùng đã yêu cầu rõ thay schema với 5 cột nullable, HTTPS và thứ tự ngày hợp đồng.
- [x] Đã áp dụng hai ALTER TABLE, đủ 5 cột và 3 CHECK. Tool/SQL tại tools/db; giữ note, chỉ sao chép link đầu vào document_url trống, xuất link dư/lỗi riêng. DB hiện có 3 NCC/37 phiếu, không có link trong note nên sao chép 0, xử lý tay 0; dữ liệu cũ giữ nguyên, 5 trường mới đều NULL.
- [x] CHECK HTTPS/ngày/NULL và backfill nhiều link/không ghi đè/link HTTP chạy trên transaction rollback, so sánh toàn bộ hai bảng trước/sau giống nhau. Apply lần hai: 0 ALTER, 0 link; self-test parser và PowerShell qua; `mvn -o verify` BUILD SUCCESS 186 test. Tài liệu: docs/TAN-SUPPLIER-DOCUMENTS.md. Phạm vi DB, chưa thêm form/API nhập các trường này; chưa commit/push.

## Cải tiến canh tác
- [x] Thay tỷ lệ bằng giai đoạn thực tế và dự kiến, khôi phục cảnh báo và chặn duyệt khi còn sự cố. Cải tiến nhập giống và tạo kế hoạch nhiều nhà kính.
- [x] Rà soát Ponytail Review. Maven đạt 157 test, Node đạt 2 test. Kiểm tra rollback bằng transaction manager giả lập, chưa thao tác tạo nhiều nhà kính trên trình duyệt.

## Từ canh tác đến kho và QR
- [x] Giảm nhập liệu quy trình, nhật ký và sự cố. Hiển thị nhà kính bằng biểu tượng trạng thái. Bỏ sản lượng dự kiến. Kiểm soát tiếp nhận lô, phát hành QR và trang truy xuất công khai.
- [x] Field Staff xác nhận kg đạt từng lần bàn giao. Farm Owner bật/tắt QR. Khách xem quy trình thực tế từ giống tới bàn giao.
- [x] Rà soát Ponytail Review. mvn verify đạt 164 test, Node đạt 4 test. Chưa in và quét tem bằng điện thoại thật.

## Tinh gọn quản lý và minh chứng
- [x] Gộp tiến độ vào mùa vụ, hiện chi tiết nhà kính, bảo vệ quy trình đã dùng, gắn quy trình với giống, dùng cả nhà kính và xem ảnh tại chỗ. Đối chiếu minh chứng theo lô với kho và giao hàng.
- Đã rà soát Ponytail Review, mvn verify đạt 306/306, JavaScript đạt 6/6. Chưa thử quét QR và in trên thiết bị thật. Kho dùng biên nhận, chưa có ảnh nhận riêng.

- [x] Bỏ màn tình trạng nhà kính, hiện mọi mùa vụ và thao tác theo dòng cho nhân viên. Bổ sung nguồn giống vào hồ sơ và QR, kiểm tra dữ liệu cũ.
- Ponytail Review và mvn verify đạt 306/306. Node đạt 7/7, gồm 101 vụ và đổi nguồn giống. Chưa quét QR bằng điện thoại.

- [x] 16/12 — Rà 11 luồng canh tác, mô tả hợp đồng API, kiểm tra ràng buộc một bàn giao, mất mùa, công việc theo kỳ và truy xuất theo lô. Không sửa schema.
- Kiểm tra 16/12 theo Ponytail Review. Maven verify 306/306 trong một JVM (-DforkCount=0), Node 9/9, đóng gói lại sau chỉnh giao diện. Chưa chạy trình duyệt, điện thoại hoặc thử đồng thời nhiều phiên. Chưa thay đổi quyền tải file toàn hệ thống và nghiệp vụ điều chỉnh kho.

- [x] Tìm kiếm và lọc trên các danh sách canh tác. Dùng chung bộ lọc theo màn, giữ điều kiện trên URL, kiểm tra lọc toàn bộ trang, ngày và trạng thái.
- Ponytail Review, Maven verify 306/306, Node 13/13, package thành công. Lọc phía trình duyệt sau khi lấy đủ trang. Chưa kiểm tra trực tiếp trên trình duyệt và điện thoại.

- [x] Đồng bộ đầu vào thu hoạch, bàn giao và kiểm đạt theo luồng kho. Kiểm tra kết quả qua LoService, giữ nguyên nguồn harvested và quyền nhập giá của Shop Owner.
- Ponytail Review, Maven verify 307/307, Node 13/13. Kiểm thử MySQL qua LoService xác nhận kg đạt và giá nhập trống. Chưa thao tác trình duyệt.

## Hồ sơ và cửa hàng công khai
- [x] Thêm sửa địa chỉ, danh mục 34 tỉnh/thành và ánh xạ các vùng Hà Nội theo tên hành chính của vùng đang mở.
- [x] Hiện tồn theo biến thể, chi tiết combo, nhãn hết hàng và gợi ý tìm kiếm.
- [x] `mvn -o verify -DexcludedGroups=db` qua 278 test. Kiểm tra cú pháp ba file JS và `git diff --check` qua. Chưa kiểm thử trên DB thật hoặc trình duyệt.
- [x] Làm rõ mô tả, mùa vụ và ưu tiên gợi ý cùng loại trên chi tiết sản phẩm. Hai test Node kiểm tra mô tả và gợi ý qua.
- [x] Lọc sản phẩm liên quan theo loại quả ở cả hai chiều và ẩn mục khi không có sản phẩm cùng loại. 7 test Node qua, đã đối chiếu gợi ý trên 35 sản phẩm mẫu.
- [x] Bỏ bộ chọn quy cách, hiển thị giá, tồn và hạn theo SKU của API chi tiết. 10 test Node trong `chi-tiet-san-pham.test.js` và 9 test Java liên quan qua, gồm đối chiếu chỉ đọc sản phẩm 44 với DB.
- [x] Hồ sơ khách hàng đã bỏ menu bên cạnh, chuyển Xóa vào hộp sửa có xác nhận và kiểm tra địa chỉ chi tiết ở cả giao diện và API. Đã rà luồng dùng chung với thanh toán. Maven verify qua 290 test ngoài nhóm DB, Node qua 13 test, gồm 3 test hồ sơ.
- [x] Mở chi tiết combo từ trang chủ cho cả khách và người đã đăng nhập. Dùng chung form địa chỉ giữa hồ sơ và thanh toán, tự chọn địa chỉ mới và tính lại phí giao. Qua 291 test Java ngoài nhóm DB, 15 test JS và kiểm tra Chrome với dữ liệu mô phỏng.
- [x] Merge origin/develop (3676ca8) vào Hieu, giữ route hai nhánh và ghép ảnh combo với tồn, hạn dùng. Maven verify qua 299 test ngoài nhóm DB và Node qua 50 test.

## Gọn code F4/F5 (Ponytail, 16/12, Long)
- [x] Bỏ gom đơn Guest ở Đơn hàng của tôi; bỏ cờ `gia-lap-that-bai` và endpoint `/api/thanh-toan/gia-lap/{ma}` (giữ `PaymentService.giaLap` cho test DB của nhóm); gộp hàm lặp ở `OrderService`; JS dùng chung ảnh dòng hàng, hạn thanh toán và câu báo Mua lại qua `DH`; giỏ và trang thanh toán báo lỗi khi tải dữ liệu thất bại. Logic và giao diện giữ nguyên.

- [x] 16/12 — Dùng chung QR truy xuất cho tem SKU kho và Farm Owner. 8 kiểm thử kho và canh tác đạt. Đã kiểm tra SVG, chưa in thực tế.
- [x] 16/12 — Hủy trước ngày không cần lý do, bỏ nguồn giống, ghi tay giai đoạn và mô tả công khai theo từng lần, bỏ duyệt ảnh và giữ riêng tư dữ liệu cũ. Đạt 23 kiểm thử Java liên quan và 78 kiểm thử JS.

## Fix customer order list (16/12/2026)
- [x] Removed six misplaced review-handler copies; retained detail review initialization. Nine Node tests passed (list render/search/status/empty/error and detail/complaint/review regressions). Live localhost serves updated JS; customer API returns existing order DH-261216-09E8D2, pending_confirm. Browser visual check not performed; no commit/push.

## Order detail API and customer footer fix (16/12/2026)
- [x] Confirmed live order detail API returns 409; read-only migration check shows reviews missing order_id/product_id/moderated_at and UNIQUE, with zero incompatible/duplicate/invalid-hidden rows. Existing migration ready; requested explicit schema approval per AGENTS.md, not applied yet.
- [x] Customer footer uses viewport-height flex layout; API failures no longer claim order is missing. Eleven Node tests pass; localhost serves both updated CSS and JS. Visual browser check not performed. No commit/push.

## Complete order detail repair (16/12/2026)
- [x] User requested completing detail fix after schema explanation. Full private backup: C:/Users/Admin/.codex/reviews-migration-backup-20261216-2230 (55 tables, 495 rows). Applied existing reviews migration; recheck has all three columns and UNIQUE, zero incompatible/duplicate/invalid-hidden records. Customer detail /api/don-hang/1 now HTTP 200 for DH-261216-09E8D2, one item/history, total 175000; HTML 200.
- [x] Added explicit width:100% for customer main.container to avoid shrink-to-content while preserving max-width and footer flow. Live CSS/JS match source; eleven Node tests and diff check pass. No visual browser check; no commit/push.

## Sidebar group contrast (16/12/2026)
- [x] Shared sidebar headings now use 12px bold dark green, normal case, pale green background and clearer spacing; active item has green left border. Live CSS matches source; text contrast exceeds 4.5:1 and diff check passes. CSS-only; no automated UI tests or visual browser check; no commit/push.

## Sidebar hierarchy refinement (16/12/2026)
- [x] Removed green heading backgrounds; use neutral bold headings and separators, first heading has no separator. Active navigation retains green background and left indicator. Live CSS matches source; diff check passes. CSS-only change; no browser visual check; no commit/push.

## Refused delivery cannot be rescheduled (16/12/2026)
- [x] Exposed latest failure reason; warehouse hides reschedule for refused and retains return request. Driver notice directs return. Service and conditional SQL reject refused retries. 13 focused Java tests (BUILD SUCCESS), 24 JS tests pass. Live API exposes refused shipment #28; direct retry POST returns 409 and leaves status/attempt count/appointment unchanged. No schema change, no commit/push; visual browser check not performed.

## Complaint order deep link (16/12/2026)
- [x] Customer don_id links now automatically open the create dialog with requested order after successful initial list load. Eligibility checks still block unavailable orders without fallback. Normal list/shop/detail remain unchanged. Eighteen focused Node tests and diff check pass; live JS matches source. No visual browser check; no commit/push.

## Refund evidence input simplification (16/12/2026)
- [x] Removed manual HTTPS link; confirmation now requires transfer image upload and transaction reference. Four focused JS tests pass, including missing proof and uploaded URL submission. Live owner HTML and JS have no refundProof field; diff check passes. Backend proof validation preserved; no schema change or real refund action, no visual browser check, no commit/push.

## Full complaint refund includes shipping (16/12/2026)
- [x] All-item complaints for damaged/spoiled/wrong/missing goods now allow full paid total including shipping; partial refunds remain goods-only. complaints.refund_amount stays goods-only (DB trigger compatibility); order_refunds.amount is total transfer. Existing locks and one-refund/order block duplicate shipping payouts. UI shows goods/ship breakdown and cap. No schema or historical refund changes.
- [x] 25 distinct focused Java tests passed (7 service, 3 controller, 15 revenue calculations), 15 JS tests passed. Includes goods150k+ship25k=175k full refund, partial caps, duplicate/overpayment guards, completion and separate revenue shipping calculation. Read-only live SQL verified full coverage and goods cap on existing complaint; live updated HTML/JS confirmed. Existing completed refund remains150k; no real refund executed, no visual browser check, no commit/push.

## Correct demo refund DH-261216-615C5D (16/12/2026)
- [x] Scoped adjustment for order48 DH-261216-615C5D, refund3: total150000->175000, payment paid->refunded_outside. Goods compensation stays150000, shipping25000; original transfer reference/proof/time preserved, audit note appended stating demo correction/no external transfer. Private scoped backup C:/Users/Admin/.codex/refund-48-before-shipping-20261216.sql. Transaction pre/post asserts passed; live refund/order/report API verified. No other orders or schema changed; no actual transfer performed.

## Publish future/ngoc (16/12/2026)
- [x] Reviewed/staged 48 files: product reviews, order UI fixes, delivery refusal guard, full shipping refunds, migration docs and regressions. Maven offline verify excluding db passed418 tests; all122 Node tests passed under America/Los_Angeles. Secret scan found0 candidate secrets; staged diff check passes; application-local.yml ignored and DB backups outside Git. Publishing only future/ngoc by user request; no force push. Full DB test suite and visual browser regression not run.

## Remove header registration link (17/12/2026)
- [x] Removed desktop/mobile registration links from shared customer header. Live homepage header has no /dang-ky link; diff check passed. No tests needed for simple link removal; no visual browser check; no commit/push.

## Delivery admin visual refresh (17/12/2026)
- [x] User-authorized local outline SVG icons: added 21-symbol sprite and shared Thymeleaf icon fragment; updated admin navigation/header and delivery stats/search/refresh/driver visuals. Green active menu, blue/amber/green/red status cards, clearer tabs/table and responsive mobile styles. Updated icon convention in UI guide. Existing API/action hooks and pre-existing frontend changes preserved.
- [x] 24 delivery JS regressions passed; SVG parses with unique symbol IDs. Actual authenticated Edge headless checks at1600x1050 and390x844: HTTP200, 36 rendered SVGs, no page JS errors or document horizontal overflow; live tab/search/refresh and mobile menu open/close pass. Desktop/mobile screenshots in private .codex directory. No backend/DB modifications and no commit/push in this task.

## Merge latest develop preserving frontend (17/12/2026)
- [x] Merged origin/develop db21813 into future/ngoc, preserving all current templates/static and JS tests. Private ZIP/SHA256 manifest covers231 files; all byte hashes unchanged. Local UI checkpoint d5692de and backup/ngoc-ui-before-develop-20261217 preserve pre-merge state. Resolved OrderService conflict by retaining review state and new COD limit together; reconciled plan.md and added missing ReviewService mock to incoming MyOrdersTest. Incoming frontend-only changes/tests intentionally kept out per user instruction.
- [x] Offline Maven verify excluding db:422 tests passed; current JS:122 passed. Authenticated Edge desktop/mobile delivery render, search/tab/refresh and mobile menu pass; no page errors/overflow. No DB schema/data actions or push; full DB test suite not run.
## Chỉnh ưu đãi ở trang thanh toán (17/12/2026)
- [x] Bỏ dấu tích dùng điểm; cho nhập số điểm trực tiếp, giới hạn theo số dư và trần server trả về.
- [x] Chỉ giữ voucher khả dụng trong dropdown và dùng một lựa chọn "Không dùng voucher" khi không có voucher khả dụng.
- [x] Cập nhật test JS checkout và chạy kiểm tra nhỏ cho file liên quan.

## Voucher công khai tự hiện trong kho khách (17/12/2026)
- [x] Gộp voucher công khai phù hợp hạng vào `/api/ho-so/voucher`; giữ voucher riêng/bồi thường và bỏ trùng.
- [x] Bỏ bước Lưu voucher khỏi trang kho voucher, hiển thị voucher công khai trực tiếp.
- [x] Cập nhật spec/API và test service cho luồng không cần lưu.

## Recover stale export confirmation (17/12/2026)
- [x] Verified live order DH-261217-8B73DF has shipment31 VD-261217-D6489D, created. Export failure/ambiguous response now reloads and verifies same-order shipment before closing stale modal and moving to handover. Successful/reconciled confirmation stays disabled and cannot POST twice. Real errors remain visible when no shipment is verified.
- [x] 26 delivery JS tests passed, including committed409, lost network response, repeat submit and genuine error paths. Authenticated Edge test with intercepted APIs confirmed modal closes, handover tab and assignee selector appear, only one intercepted POST. No real export or DB mutation performed; no backend/design change; no commit/push.

## Reveal complaint window after receipt confirmation (17/12/2026)
- [x] Order detail complaint card/create link and deadline timer now activate only after completed; delivered keeps receipt button without deadline card. Original backend 24-hour origin from delivered retained. Twelve order JS tests pass, including receipt redraw, expired window and review regressions. Edge intercepted-API check verifies before/after receipt UI without changing real order53. Other uncommitted frontend work preserved; no commit/push.

## Inventory list API performance (17/12/2026)
- [x] Batched catalog images/selling counts and fetch category/seasons; batched variant availability/usage and fetch product/unit. Kept DTOs, ordering and exact CartRepository.CON_BAN formula. No frontend/schema/cache changes. Live snapshot comparison: all38 products and36 variants unchanged (season sets normalized). Catalog10.543s->0.555s; variants10.142s->0.823s.
- [x] Offline Maven verify excluding db:425 tests passed, including new catalog batching/empty/missing-price regressions. Actual authenticated Edge inventory cards render in1.139s/1.455s across two navigations with no JS errors; filtered variants and individual product API also200. Performance measurements are current dataset/network samples. No shared DB writes or DB test suite; no commit/push.

## Publish current branch (17/12/2026)
- [x] User requested publishing all current code to future/ngoc. Reviewed current inventory batching, receipt/export recovery and existing UI/dashboard changes. Remote branch matches local HEAD before publish. Current104 Node tests and changed-JS syntax checks passed; latest Java verification425 tests passed excluding db. Conflict/added-secret scan clean. No local credentials or DB backups staged; no shared DB writes or schema changes. Full DB suite and full visual regression not run.

## Merge develop updates with current structure preserved (17/12/2026)
- [x] Merged origin/develop e36d7cf into future/ngoc. Combined shop-scoped promotion functionality with current batch availability/usage and eager unit loading. Current CSS/layout (9 files) are byte-identical;203 of213 existing UI files unchanged, only the10 previously described develop UI files updated. No unexpected changes outside incoming files and the adapted catalog regression. Backup branch backup/ngoc-before-develop-20261217-143249 and626-file SHA256 manifest saved before merge.
- [x] Adapted catalog batching/empty regressions to authenticated variant-list signature. Offline Maven verify excluding db:435 passed; all133 Node tests passed. Read-only authenticated Edge checks on inventory, promotions, delivery, homepage, cart, checkout and voucher:all200, no JS errors/desktop overflow. Product API0.534s; variant API0.853s. Added-secret/conflict checks pass. No schema/data writes, full DB suite, mobile visual regression or push in this task.

### Nhà vườn và chu kỳ chăm sóc
- Danh mục Nhà vườn được tạo khi khởi động nếu đã có shop. Sản phẩm thuộc danh mục tạo giống chờ bổ sung trong cùng giao dịch. Giữ loại mặc định nội bộ. Không xóa sản phẩm từ farm.
- GET giong-cay và PUT giong-cay/{id} dùng density, expected_growth_days, harvest_type (single/multiple), procedure_id và aftercare_procedure_id. Excel điền sẵn sản phẩm thiếu dữ liệu, xác thực theo ID trong giao dịch. Quy trình có procedure_type initial/aftercare. Giữ lịch sử cũ.
- Mùa vụ chọn quy trình ban đầu hoặc chăm sóc đã liên kết. Đề xuất tự lấy hình thức thu, Farm Owner quyết định final_harvest khi duyệt. Staff ghi expires_on. Đợt tiếp mở lại các bước chăm sóc theo lịch. Đợt cuối trả nhà kính.
- PATCH /api/quan-tri/lo/{id} với gia_nhap_kg dành cho Farm Owner, chốt một lần trước bàn giao. Giữ giá lô đã ghi. Kiểm tra quyền, giá, vòng lặp, Excel và QR.
- [x] 18/12 áp dụng UpdateGarden --add-fields và --stage-rules. Dữ liệu cũ giữ nguyên, một danh mục Nhà vườn. Đã kiểm tra Excel, giai đoạn lặp, quyền chốt giá, hạn lô và QR. 47 kiểm thử Java theo nhóm và 21 kiểm thử JS farm/QR đạt. Hai kiểm thử voucher ở ho-so.test.js thiếu con_luot_cua_toi, ngoài phạm vi.


### Cập nhật canh tác và xử lý mất mùa
- [x] ThaiTQ: triển khai cập nhật quy trình theo nhóm cây, nhật ký theo ngày, mất mùa, thu hoạch và giao diện truy xuất.
- 21 kiểm thử Java canh tác và thu hoạch cùng 23 kiểm thử JS canh tác/QR đạt. Đã rà soát nhánh theo ponytail-review. Maven verify toàn dự án còn lỗi kiểm thử tích hợp ngoài canh tác (kho, hoàn tiền, doanh thu). Chưa kiểm tra trực quan trên điện thoại.

### Chăm sóc giữa các đợt thu
- [x] Cập nhật quy trình sau thu theo giống, kiểm thử đổi giữa vụ và sau kết thúc.
- Maven verify theo nhóm canh tác, thu hoạch và 24 kiểm thử JS đạt. Đã kiểm tra đổi sau khi duyệt, bảo vệ bước đã sinh, QR, chuyển về thu một lần sau khi kết thúc.

### Lịch thực tế và xác nhận chất lượng một bước
- [x] ThaiTQ cập nhật lịch theo ngày hoàn thành, thu hoạch đúng ngày, gộp bàn giao với kg đạt. Giữ chốt giá tại lô.
- Biên dịch Java thành công, đã kiểm tra cú pháp JS. Tạm dừng chạy kiểm thử theo yêu cầu. Không sửa schema.

- [x] Kiểm chất lượng dòng phiếu mua chỉ còn Đạt / Không đạt cho cả dòng: đạt nhận hết và sinh lô, không đạt từ chối nhập kho (cần lý do). `LineCheckRequest` đổi thành `dat`, `ly_do`, `han_dung`; sửa `PurchaseReceiptService.check`, `nhap-hang.js`, `docs/api/CRMS-API.md`, `feat-kho/SPEC.md`. InventoryFlowTest và PurchaseReceiptApiPermissionTest đạt.
