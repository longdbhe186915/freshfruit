# plan.md — Việc đang làm

Agent cập nhật sau mỗi bước.

## Kế hoạch

- [x] Dựng codebase theo SDD-ADD, cấu hình ponytail.
- [x] Giao diện Admin + Customer (UI mock, không backend nghiệp vụ):
  - Customer: trang chủ, danh sách, chi tiết sản phẩm, giỏ hàng, thanh toán, đơn hàng của tôi.
  - Admin: dashboard, sản phẩm, danh mục, đơn hàng, khách hàng, tồn kho, khuyến mãi, báo cáo.
  - Layout chung `templates/layout/`, CSS `static/css/main.css`, JS `static/js/app.js`, ảnh `static/images/`.
- [ ] Mỗi thành viên chạy được `mvn spring-boot:run`, mở được trang chủ.
- [ ] Cả nhóm duyệt `.sdd/constitution.md`, `.sdd/shared_context.md`.
- [ ] Viết spec đầu tiên cho từng feature.

## Vướng mắc

- Các trang UI demo đã được mở tạm trong `SecurityConfig` (chưa có đăng nhập thật); siết lại khi Hiếu làm xong auth.
- Máy hiện tại chỉ có JDK 21/17/11 (chưa có JDK 25). Đã chạy `mvn verify` tạm bằng `-Djava.version=21` (qua) và smoke test tất cả route bằng trình duyệt. Cần JDK 25 để chạy đúng chuẩn dự án.
