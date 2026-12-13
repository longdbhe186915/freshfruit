# Changelog — Kích hoạt tài khoản bằng OTP

## 2026-12-13 — Bỏ OTP khỏi lời mời Admin

- Lời mời Admin gửi mật khẩu ngẫu nhiên đã hash trong DB; bỏ `otp_reset` và API đặt mật khẩu ban đầu.
- OTP đăng ký Customer giữ nguyên; quên mật khẩu là luồng riêng.

## 2026-12-12 — Draft amendment

- Mở rộng OTP để tài khoản do Admin tạo nhận mã `otp_reset`, tự đặt mật khẩu ban đầu và được kích hoạt sau khi xác minh email.
- Tài khoản mẫu vẫn được tạo `active`; OTP đăng ký Customer hiện tại giữ nguyên.
- Hiếu xác nhận đồng ý cập nhật phạm vi và hợp đồng auth; cần duyệt bản amendment trước khi triển khai.
