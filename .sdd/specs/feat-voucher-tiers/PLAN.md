# Plan: Voucher theo hạng thành viên
Status: Approved

## Mục tiêu

Cho Shop Owner đặt giới hạn hạng trên voucher; lọc voucher theo hạng hiện tại khi liệt kê, lưu và checkout. Voucher cũ tiếp tục áp dụng mọi hạng; voucher bồi thường bỏ qua hạng nhưng vẫn đúng người nhận.

## Lớp và file

- `RewardPointService`: công khai `hangThanhVien(userId)`; dùng lại cấu hình hạng và tổng `earn` hiện có.
- `VoucherRepository`: đọc/ghi chính sách theo `shop_id` trong `app_settings`; nhận diện voucher bồi thường mới bằng marker và voucher cũ qua `complaints.compensation_voucher_id`; mở rộng dữ liệu trả về cho shop và khách.
- `CreateVoucherRequest`, `UpdateVoucherRequest`, `ShopVoucherDto`: nhận danh sách mã hạng, phân biệt thiếu field với danh sách rỗng và trả cấu hình cho UI.
- `ShopVoucherService`: kiểm tra danh sách hạng, ghi cấu hình nguyên tử với tạo/sửa voucher, đánh dấu voucher bồi thường.
- `VoucherService`: lọc danh sách công khai/kho, kiểm tra lúc lưu và lúc áp dụng; gọi `RewardPointService`, không đọc repository điểm trực tiếp.
- `static/js/shop-owner/khuyen-mai.js`: form chọn hạng, mặc định mọi hạng, hiển thị giới hạn và nhãn voucher bồi thường.
- Test tập trung ở `RewardPointServiceTest`, `ShopVoucherServiceTest`, `VoucherServiceTest`, test repository/controller phù hợp và JS test màn voucher.
- Không cần đổi endpoint/controller; chỉ cập nhật hợp đồng API đã ghi trong `docs/api/CRMS-API.md`.

## Dữ liệu và transaction

- Đọc: `app_settings`, `loyalty_transactions` qua `RewardPointService`, `vouchers`, `customer_vouchers`, `orders`, và liên kết `complaints.compensation_voucher_id`.
- Ghi: chỉ `app_settings`; không đổi schema/SQL, không xóa voucher đã lưu, không sửa đơn cũ.
- Khóa `voucher_allowed_tiers_{id}` lưu mã hạng; thiếu, rỗng hoặc đủ cả bốn mã là mọi hạng.
- Khóa `voucher_compensation_{id}` đánh dấu voucher mới cấp qua luồng bồi thường; voucher cũ nhận diện qua complaint.
- `ShopVoucherService.create`, `update` và `capBoiThuong` giữ các thao tác ghi cấu hình trong transaction hiện có.
- `GET /api/voucher/cong-khai` chỉ trả voucher áp dụng mọi hạng; khách đăng nhập và checkout được kiểm tra theo hạng hiện tại.

## Thứ tự

1. Thêm API đọc hạng hiện tại vào `RewardPointService` và test.
2. Thêm lưu/đọc/validate chính sách hạng cùng luồng tạo/sửa voucher; test transaction và voucher bồi thường.
3. Áp dụng kiểm tra hạng trong danh sách, lưu voucher và checkout; test legacy/global, hạng không khớp, voucher riêng và bồi thường.
4. Cập nhật form quản lý voucher và test JavaScript.
5. Chạy kiểm tra tích hợp, rà từng acceptance criteria và cập nhật `plan.md`.

Mỗi task chạy `mvn -o verify -DexcludedGroups=db` trước khi sang task kế tiếp; task giao diện chạy thêm Node test mục tiêu.
