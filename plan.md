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
