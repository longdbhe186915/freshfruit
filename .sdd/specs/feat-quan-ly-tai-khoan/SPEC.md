# Feature: Quản lý tài khoản Admin
Status: Draft | Author: Copilot SDK | Reviewer: Pending | Màn: `/admin/tai-khoan`

## 1. Bối cảnh

Admin cần tạo và tra cứu tài khoản khách hàng/nhân viên, khóa tài khoản, thay đổi vai trò và tạo tài khoản Shop Owner. Màn quản trị hiện chỉ có template mẫu; API đã liệt kê trong `docs/api/CRMS-API.md` nhưng chưa có contract request/response chi tiết.

## 2. Acceptance Criteria

- WHEN Admin mở danh sách THE SYSTEM SHALL trả dữ liệu phân trang, tìm theo họ tên/email/SĐT và lọc theo vai trò/trạng thái.
- WHEN Admin mở tài khoản THE SYSTEM SHALL trả thông tin hồ sơ và vai trò hiện tại, không bao giờ trả `password_hash` hoặc token.
- WHEN Admin tạo khách hàng/nhân viên THE SYSTEM SHALL chỉ nhận role đang hoạt động thuộc nhóm `customer`, `staff`, `warehouse_staff`, `delivery_staff`, `field_staff`; email và SĐT phải duy nhất.
- WHEN tạo tài khoản THE SYSTEM SHALL sinh mật khẩu ngẫu nhiên an toàn, lưu BCrypt, tạo tài khoản `active` và gửi mật khẩu qua email; người dùng đăng nhập ngay không cần OTP.
- WHILE tài khoản bị khóa THE SYSTEM SHALL không cho đăng nhập; Admin có thể gửi lại mật khẩu mới qua email, mật khẩu mới luôn lưu BCrypt.
- IF email gửi mật khẩu thất bại THEN THE SYSTEM SHALL giữ tài khoản hoạt động, báo rõ trạng thái gửi và cho Admin gửi lại mật khẩu.
- WHEN Admin đổi vai trò THE SYSTEM SHALL thay role hiện tại bằng đúng một role đang hoạt động trong bảng `roles`; không được gán `shop_owner` qua endpoint đổi role.
- WHEN Admin khóa tài khoản THE SYSTEM SHALL chỉ chuyển `active → locked`; mở khóa chỉ chuyển `locked → active`. Tài khoản `inactive` chỉ được kích hoạt qua luồng đặt mật khẩu/OTP.
- IF Admin khóa chính mình, tự hạ quyền khỏi `admin`, hoặc thao tác làm mất Admin cuối cùng đang hoạt động THEN THE SYSTEM SHALL từ chối với HTTP 409.
- WHEN Admin khóa tài khoản hoặc thay đổi role THE SYSTEM SHALL thu hồi ngay mọi phiên đăng nhập hiện tại của tài khoản đó.
- WHEN Admin tạo Shop Owner THE SYSTEM SHALL gắn tài khoản với shop hiện có; nếu đã tồn tại tài khoản Shop Owner thì trả HTTP 409, không tạo shop mới.
- IF email/SĐT đã dùng hoặc role không hợp lệ THEN THE SYSTEM SHALL trả HTTP 409 hoặc 400 tương ứng, không tạo một phần tài khoản.
- IF người gọi không có `ROLE_ADMIN` THEN THE SYSTEM SHALL trả HTTP 403; mọi request ghi dữ liệu phải giữ CSRF.

## 3. API

Contract đề xuất ở `docs/api/CRMS-API.md`. Các endpoint quản trị yêu cầu `ROLE_ADMIN`; thêm matcher cụ thể trước luật tổng quát `/api/quan-tri/**` trong `BaoMatConfig`.

## 4. Dữ liệu

- Đọc/ghi `users`, `roles`, `user_roles`; luồng mời Admin không ghi `auth_tokens`. Không sửa schema/SQL.
- Tạo tài khoản, gán role trong transaction; gửi email sau commit. Plain password chỉ tồn tại trong bộ nhớ giữa commit và gửi thư. Thay role và kiểm tra Admin cuối cùng phải nguyên tử.
- Mật khẩu cuối cùng lưu BCrypt cost 12; không trả hoặc ghi giá trị bí mật vào log.

## 5. Gọi sang người khác

- Hiếu (`auth`): `XacThucService.createAdminInvitation(...)` tạo tài khoản `active`, sinh và hash mật khẩu ngẫu nhiên, trả `userId` cùng mật khẩu để gửi email sau commit; `resendAdminInvitation(userId)` sinh mật khẩu mới và trả plain để gửi email. Không trả mật khẩu ra JSON, không ghi log.
- Long (`admin`): quản lý endpoint và giao diện Admin; gọi các hàm auth theo hợp đồng trong `shared_context.md`. Người dùng tự đổi mật khẩu sau khi đăng nhập nếu màn hồ sơ có tính năng này.

## 6. Trường hợp biên

- Hai request đồng thời tạo cùng email/SĐT: ràng buộc UNIQUE là chốt cuối; trả 409 và rollback.
- Hai Admin đồng thời khóa/hạ quyền: kiểm tra Admin cuối cùng phải có khóa giao dịch để không thể cùng làm mất quyền quản trị.
- Tài khoản đang `inactive` không được mở khóa qua endpoint trạng thái.
- Nếu đã tồn tại Shop Owner ở bất kỳ trạng thái nào, không tạo thêm tài khoản Shop Owner.
- Danh sách không trả các trường xác thực; chi tiết tài khoản cũng không trả token hoặc `password_hash`.

## 7. Ngoài phạm vi

- Tạo/xóa shop, tạo role hoặc quyền động; phân quyền theo từng endpoint ngoài role hiện có.
- Xóa tài khoản, đổi email/SĐT, xem lịch sử mua hàng hoặc gộp đơn guest.
- Quên mật khẩu tổng quát là luồng OTP riêng, không dính đến lời mời Admin.
- Đổi mật khẩu sau đăng nhập: hiện màn hồ sơ chỉ có form mẫu, chưa có API xử lý; không dùng OTP lời mời cho việc này.

## 8. Câu hỏi còn mở

Không còn câu hỏi nghiệp vụ. Nhóm đã xác nhận đổi sang gửi mật khẩu ngẫu nhiên trong email, thu hồi phiên ngay khi khóa/đổi role, và SMTP đã được gửi thử thành công.
