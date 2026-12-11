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

<<<<<<< HEAD
- Các trang UI demo đã được mở tạm trong `SecurityConfig` (chưa có đăng nhập thật); siết lại khi Hiếu làm xong auth.
- Máy hiện tại chỉ có JDK 21/17/11 (chưa có JDK 25). Đã chạy `mvn verify` tạm bằng `-Djava.version=21` (qua) và smoke test tất cả route bằng trình duyệt. Cần JDK 25 để chạy đúng chuẩn dự án.
=======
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
>>>>>>> 13f721308f4f20afed599c0dc1ce7bbd075edab9
