# Feature: Voucher theo hạng thành viên
Status: Draft | Author: Copilot | Màn: `shop-owner/voucher/khuyen-mai`, `customer/voucher/kho-voucher`, checkout

## 1. Bối cảnh

Chủ shop cần giới hạn voucher công khai cho một hoặc nhiều hạng thành viên. Khách được thấy và dùng voucher công khai phù hợp với hạng hiện tại mà không cần lưu; voucher bồi thường cá nhân tiếp tục dùng được cho đúng người nhận.

## 2. Acceptance Criteria

- WHEN chủ shop tạo hoặc sửa voucher THE SYSTEM SHALL cho chọn không, một hoặc nhiều hạng trong `member`, `silver`, `gold`, `diamond`.
- IF không chọn hạng, chọn đủ cả bốn hạng, hoặc voucher chưa có cấu hình hạng THEN voucher SHALL áp dụng cho mọi hạng để giữ nguyên quyền lợi hiện tại.
- WHEN voucher được tạo qua luồng cấp bồi thường THE SYSTEM SHALL bỏ qua điều kiện hạng nhưng vẫn giới hạn đúng người nhận như hiện tại; voucher riêng không phải bồi thường vẫn phải thỏa hạng được cấu hình.
- WHEN chủ shop gửi danh sách hạng cho voucher bồi thường THE SYSTEM SHALL trả HTTP 400 thay vì âm thầm lưu giới hạn không có hiệu lực.
- WHEN khách đăng nhập xem danh sách phát hành hoặc kho voucher THE SYSTEM SHALL trả voucher công khai phù hợp hạng hiện tại và voucher bồi thường của chính khách; voucher công khai không cần lưu trước.
- WHEN khách chưa đăng nhập xem voucher công khai THE SYSTEM SHALL chỉ trả voucher áp dụng cho mọi hạng.
- WHEN khách áp dụng voucher lúc tính tạm/đặt hàng THE SYSTEM SHALL kiểm tra hạng ở server; nếu không phù hợp, không đặt đơn và trả lỗi voucher không dành cho khách.
- WHEN hạng khách thay đổi THE SYSTEM SHALL ẩn voucher công khai đó khỏi danh sách phát hành/kho và từ chối sử dụng cho đến khi khách đạt lại hạng được phép.
- WHEN chủ shop xem hoặc sửa voucher THE SYSTEM SHALL trả và giữ danh sách hạng đã chọn; danh sách rỗng biểu thị mọi hạng. Voucher bồi thường được nhận diện và hiển thị rõ, không cho cấu hình giới hạn hạng.
- WHEN danh sách hạng gửi lên có mã lặp, mã không hợp lệ hoặc giá trị không phải danh sách THE SYSTEM SHALL trả HTTP 400, chỉ rõ trường sai và không lưu một phần.
- WHEN cấu hình hạng của một voucher được lưu THE SYSTEM SHALL ghi cấu hình trong `app_settings` cùng transaction với thao tác tạo/sửa tương ứng; không sửa schema hoặc file SQL.

## 3. API

- Mở rộng `POST/PATCH /api/quan-tri/voucher` với `hang_duoc_dung?: ["member", "silver", "gold", "diamond"]`; bỏ trống hoặc `[]` nghĩa là mọi hạng.
- Mở rộng GET danh sách/chi tiết voucher phía shop để trả `hang_duoc_dung`.
- `GET /api/voucher`, `GET /api/ho-so/voucher` và kiểm voucher tại `POST /api/dat-hang/tinh-tam` + `POST /api/don-hang` phải áp dụng điều kiện hạng phía server. `/api/ho-so/voucher` gồm voucher công khai phù hợp hạng nên khách không cần lưu trước.
- GET `/api/voucher/cong-khai` chỉ trả voucher áp dụng cho mọi hạng, vì khách guest chưa có hạng để kiểm tra.
- Hợp đồng chi tiết ở `docs/api/CRMS-API.md`.

## 4. Dữ liệu

- Dùng `app_settings` theo `shop_id`, khóa riêng cho từng voucher, ví dụ `voucher_allowed_tiers_{voucherId}`; giá trị chứa danh sách mã hạng. Thiếu khóa, danh sách rỗng hoặc đủ cả bốn mã được hiểu là áp dụng mọi hạng.
- Đánh dấu voucher mới cấp qua `capBoiThuong` bằng khóa `voucher_compensation_{voucherId}` trong `app_settings`; nhận diện voucher bồi thường cũ bằng `complaints.compensation_voucher_id`. Voucher bồi thường không nhận cấu hình hạng.
- Không thêm cột/bảng và không thay đổi `vouchers`, `customer_vouchers` hoặc đơn đã tạo.
- Voucher bồi thường vẫn kiểm tra quyền sở hữu người nhận như hiện tại; không gắn điều kiện hạng. Voucher riêng khác tiếp tục tuân theo danh sách hạng.
- Khi tạo mới, ghi voucher và cấu hình hạng trong cùng transaction; khi sửa, ghi cấu hình hạng cùng transaction cập nhật voucher.

## 5. Gọi sang người khác

- `VoucherService` gọi `RewardPointService.hangThanhVien(userId)` theo hợp đồng mới trong `shared_context.md`; không truy cập trực tiếp repository điểm.
- `RewardPointService.hangThanhVien` xác định hạng hiện tại từ tổng giao dịch `earn` dương và ngưỡng đang cấu hình.
- Không thay đổi cách tính điểm, cách giảm giá, giới hạn lượt, hoặc điều kiện sở hữu voucher riêng.

## 6. Trường hợp biên

- Không cấu hình hạng trên voucher cũ: mọi hạng tiếp tục được dùng.
- Không chọn hạng hoặc chọn đủ bốn hạng trên voucher mới/sửa voucher: áp dụng mọi hạng.
- Khách tụt/đổi hạng: voucher công khai không hiện trong kho và server từ chối áp dụng; nếu đạt lại hạng thì voucher hiện lại nếu còn hiệu lực.
- Voucher bồi thường chỉ dùng được bởi người nhận, kể cả khi hạng hiện tại không nằm trong danh sách hạng của voucher khác.
- Voucher riêng không phải bồi thường chỉ dùng được bởi người nhận và phải thỏa hạng nếu có giới hạn.
- Guest chỉ thấy voucher toàn hạng; không được dùng endpoint guest để suy ra hạng của khách.

## 7. Ngoài phạm vi

- Mức giảm khác nhau theo từng hạng.
- Tự cấp voucher khi khách lên hạng hoặc thông báo đổi hạng.
- Thông báo khách khi voucher xuất hiện hoặc biến mất theo hạng.
- Thay đổi schema, SQL, lịch sử sử dụng hoặc snapshot đơn cũ.

## 8. Câu hỏi còn mở

- Không còn; cần chủ sở hữu voucher/điểm và thành viên khác duyệt SPEC trước khi lập kế hoạch code.
