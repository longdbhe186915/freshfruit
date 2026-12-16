# Tasks: Voucher theo hạng thành viên

- [x] Thêm `RewardPointService.hangThanhVien(userId)` dựa trên tổng `earn` và cấu hình hiện tại; thêm test các mốc hạng.
- [x] Mở rộng DTO/repository/shop service để lưu và đọc danh sách hạng từ `app_settings`; kiểm tra mã hạng, xử lý thiếu/[]/đủ bốn mã; đánh dấu và nhận diện voucher bồi thường; thêm test tạo/sửa/lỗi.
- [x] Lọc voucher công khai và kho theo hạng; kiểm tra lúc lưu và checkout; giữ voucher cũ, voucher riêng và bồi thường đúng chính sách; thêm test các nhánh.
- [x] Cập nhật form Shop Owner để chọn hạng, reset về mọi hạng, hiển thị cấu hình/bồi thường; thêm JS test.
- [x] Đối chiếu acceptance criteria; `mvn -o verify -DexcludedGroups=db` qua (372 test Java), `node --test src/test/js/*.test.cjs` qua (68 test), syntax checks và `git diff --check` đều qua; cập nhật `plan.md`.
