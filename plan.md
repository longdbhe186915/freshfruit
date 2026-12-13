# plan.md — Việc đang làm

Agent cập nhật sau mỗi bước.

## Kế hoạch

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
- [x] `service/GioMoCua` (record thuần): `dangMo(Clock)` mở khi giờ mở ≤ bây giờ < giờ đóng (VN); `moLaiLuc(Clock)`; `tuChuoi(mo, dong)` kiểm `HH:mm` và mở < đóng. Test `GioMoCuaTest`.
- [x] `repository/CauHinhBanHangRepository`: đọc/ghi `store_open_time`, `store_close_time` trong `app_settings` (thiếu/hỏng → 07:00–21:00).
- [x] `service/GioMoCuaService`: `doc`, `luu`, `kiemTraDangMo()` ném 409 `STORE_CLOSED` kèm giờ mở lại. `LoiApiException` thêm mã lỗi riêng (mặc định vẫn là tên HTTP status).
- [x] `DonHangService.tinhTam`, `place` gọi `kiemTraDangMo()` (place: sau bước chống trùng, gửi lại khóa cũ vẫn nhận đơn đã tạo).
- [x] `controller/GioMoCuaController`: GET/PUT `/api/quan-tri/cau-hinh/gio-mo-cua`, chỉ SHOP_OWNER (cả GET); test quyền WebMvcTest.
- [x] Màn chuyển từ admin sang shop-owner (Long duyệt 13/12): `templates/shop-owner/config/cau-hinh-ban-hang.html` + `static/js/shop-owner/cau-hinh-ban-hang.js`, route `/shop-owner/cau-hinh-ban-hang`; xóa màn admin cũ và phần demo cấu hình trong `demo/thanh-toan-cau-hinh.js`; chỉ giữ hai ô giờ.
- [x] `customer/thanh-toan.js` + `thanh-toan.html`: 409 `STORE_CLOSED` từ tinh-tam/don-hang hiện `#ckClosed` (kèm giờ mở lại) và tắt nút Đặt hàng; tính tạm thành công thì bật lại. `GioMoCua.HH_MM` dùng `ResolverStyle.STRICT` ("24:00" bị từ chối).
- [x] Verify: `mvn -o clean verify` 131 test, chỉ 4 test DB lỗi do thiếu `product_variants.packaging_code` (chờ SQL của Tấn). `GioMoCuaTest` 6, `QuyenApiGioMoCuaTest` 3 qua. `DonHangLuongTest` mock `GioMoCuaService` để không phụ thuộc giờ chạy.

### 2. Thanh toán online giả lập (SPEC 2.5)
- [x] `service/KetQuaThanhToan` (thuần): `quyetDinh(trạng thái đơn, hạn thanh toán, trạng thái giao dịch, thành công?, bây giờ)` → XAC_NHAN_DON / DANH_DAU_THAT_BAI / GHI_LATE_PAYMENT / GHI_PAID_AFTER_CANCEL / BO_QUA_DA_XU_LY / KHONG_HOP_LE. Test đủ nhánh.
- [x] `repository/ThanhToanRepository` (payment_transactions): khóa đơn, tìm giao dịch còn hạn, tạo giao dịch, khóa giao dịch kèm đơn (FOR UPDATE), ghi kết quả có điều kiện `status_code IN ('created','expired')`, đọc kết quả. `DonHangRepository.xacNhanDaThanhToan`: một UPDATE `pending_payment → pending_confirm` + `payment_status_code = paid`.
- [x] `service/ThanhToanService` (@Transactional): `taoLink` (khóa đơn, của mình, `pending_payment`, còn hạn; dùng lại giao dịch `created` còn hạn để một đơn chỉ có một link sống), `giaLap` (kiểm chủ đơn rồi gọi chung `xuLy` với IPN sau này), `xuLyKetQua(ma, ...)` cho IPN, `ketQua` chỉ đọc. Test Mockito.
- [x] `controller/ThanhToanController`: POST `/api/thanh-toan/tao-link`, POST `/api/thanh-toan/gia-lap/{ma}`, GET `/api/thanh-toan/ket-qua?ma=`. Trang `/thanh-toan/gia-lap` (mới) và `/thanh-toan/ket-qua` (bỏ demo).
- [x] Bỏ `amount_mismatch`: SPEC 2.5, business.md, demo ngoại lệ thanh toán.
- [x] Verify: `mvn -o clean verify`, chỉ 4 test DB lỗi do `packaging_code`. `KetQuaThanhToanTest` 6, `ThanhToanServiceTest` qua. SQL mới (FOR UPDATE trên JOIN, đọc `payment_due_at`) chưa chạy trên DB thật.
- [x] Sau review mục 2: thêm test `late_payment` và `KHONG_HOP_LE` (409, không ghi) vào `ThanhToanServiceTest` (10 test); bỏ `xuLyKetQua` chưa ai gọi và trường `het_han` không dùng; ghi ca "đơn đã qua bước chờ thanh toán" vào SPEC §6. `mvn -o clean verify` 147 test, chỉ 4 test DB lỗi do `packaging_code`.

### 3. Mở đặt đơn online (SPEC 2.4)
- [x] `DonHangService.place`: bỏ chặn `phuong_thuc = online`; đơn online ghi `pending_payment`, `payment_due_at` = NOW + `order_hold_minutes` (đã có sẵn trong `DonHangRepository.insertOrder`).
- [x] `customer/checkout/thanh-toan.html` + `thanh-toan.js`: bật lựa chọn online; đặt xong gọi `tao-link` rồi chuyển sang cổng giả lập; tạo link lỗi thì về chi tiết đơn.
- [x] `customer/don-hang.js` (chi tiết đơn): nút "Thanh toán" cho đơn online `pending_payment`, gọi `tao-link`.
- [x] Rủi ro hàng bị giữ khi chưa có job: đã xử lý ở mục 4 (commit chung mục 3 + 4).

### 4. Job hủy đơn quá hạn (SPEC 2.6)
- [x] `FreshFruitApplication`: `@EnableScheduling`.
- [x] `service/HuyDonQuaHanJob`: `@Scheduled` mỗi phút (chờ 1 phút sau khi khởi động), lấy tối đa 100 đơn, hủy từng đơn; đơn lỗi ghi log, không chặn đơn sau.
- [x] `DonHangService.donQuaHan`, `huyQuaHan` (mỗi đơn một transaction): `DonHangRepository.cancelOverdue` một UPDATE có điều kiện (`pending_payment`, quá hạn theo NOW(3)) → `cancelled`, `expired`, lý do "Quá hạn thanh toán", người đổi NULL; rồi phiếu `release` (`created_by` = khách của đơn) và `hoanDiemKhiHuy`.
- [x] Test Mockito: `HuyDonQuaHanJobTest` (1), `HuyQuaHanTest` (2). `mvn -o clean verify` 150 test, chỉ 4 test DB lỗi do `packaging_code`.
- [x] Một đồng hồ cho mọi mốc hạn: `config/DongHoConfig` (bean `Clock`, múi Asia/Ho_Chi_Minh), `ThoiGian.utc(clock)` để ghi/so cột datetime (UTC). `place()` tự tính `payment_due_at` = bây giờ + `holdMinutes`; `overdueOnline`/`cancelOverdue` nhận `now` làm tham số (`payment_due_at < ?`), không còn NOW() trong SQL so hạn. `GioMoCuaService`, `ThanhToanService` dùng bean thay cho đồng hồ tự tạo. Test: đúng hạn vẫn nhận thanh toán, job truyền đúng mốc. `mvn -o clean verify` 154 test, chỉ 4 test DB lỗi do `packaging_code`.
