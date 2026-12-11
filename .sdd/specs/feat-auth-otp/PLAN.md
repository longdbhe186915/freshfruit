# PLAN: OTP kích hoạt Customer

## File

| File | Việc |
|---|---|
| `pom.xml` | thêm `spring-boot-starter-mail` |
| `auth/OtpService` (mới) | sinh mã (`SecureRandom`), HMAC, lưu, gửi mail, kiểm mã, chờ 60 giây |
| `auth/XacThucService` | `register`: tạo `inactive`, hoặc ghi đè tài khoản chưa xác nhận. `create` (tài khoản mẫu) vẫn `active` |
| `auth/NguoiDungRepository` | thêm trạng thái khi insert; tìm/ghi đè tài khoản chưa xác nhận; kích hoạt; đọc/ghi `auth_tokens` |
| `auth/XacThucController` | chuyển tới `/xac-nhan-otp`; GET, POST `/xac-nhan-otp`; POST `/xac-nhan-otp/gui-lai`; email chờ xác nhận để trong session |
| `templates/guest/auth/xac-nhan-otp.html` (mới) | ô mã, nút Xác nhận, nút Gửi lại, thông báo lỗi |
| `config/BaoMatConfig` | `permitAll` hai đường dẫn mới, giữ CSRF |

## Quyết định

- Khóa HMAC sinh ngẫu nhiên lúc khởi động, giữ trong bộ nhớ: không cần cấu hình. Khởi động lại thì mã cũ hỏng, khách bấm gửi lại. `// shortcut: một instance, chạy nhiều instance thì đưa khóa vào cấu hình`.
- `token_hash` trùng (cùng user ra lại mã cũ): sinh mã khác.
- Chưa cấu hình `spring.mail.*`: ứng dụng vẫn chạy, đăng ký báo không gửi được mã.
- Transaction: (1) user + vai trò + token; (2) tiêu thụ token + kích hoạt. Gửi mail sau commit. Tăng `attempts` không bị rollback khi mã sai.

## Test (mock DB và mail)

- Đăng ký tạo `inactive`, gửi mail, DB chỉ nhận hash.
- Email chưa xác nhận đăng ký lại: ghi đè, không báo trùng. Email tài khoản thật: báo trùng.
- Mã đúng: kích hoạt. Sai: tăng `attempts`. Hết hạn, đủ 5 lần, đã dùng: từ chối.
- Gửi lại trước 60 giây: không gửi. Gửi mail lỗi: user vẫn `inactive`, có thông báo.
