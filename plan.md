# plan.md — Việc đang làm

Agent cập nhật sau mỗi bước.

## Kế hoạch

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
