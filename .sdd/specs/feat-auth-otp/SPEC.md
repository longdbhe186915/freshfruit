# Feature: Kích hoạt tài khoản Customer bằng OTP qua email

Status: Approved | Author: TanPTH | Reviewer: Hiếu (chủ package `auth`) | Màn: đăng ký, nhập mã

## 1. Bối cảnh

Đăng ký hiện kích hoạt tài khoản ngay, không kiểm tra email có thật. Tài khoản Customer mới phải xác nhận mã gửi về email rồi mới đăng nhập được.

## 2. Acceptance Criteria

- WHEN khách gửi form đăng ký hợp lệ THE SYSTEM SHALL tạo user `inactive`, `email_verified_at` NULL, gửi mã 6 chữ số về email và chuyển tới `/xac-nhan-otp`.
- IF email đăng ký thuộc tài khoản chưa xác nhận (`inactive` và `email_verified_at` NULL) THEN THE SYSTEM SHALL không báo trùng, ghi đè họ tên, SĐT, mật khẩu theo lần đăng ký mới, thu hồi mã cũ và gửi mã mới (vẫn chờ đủ 60 giây).
- IF email thuộc tài khoản khác tình trạng trên THEN THE SYSTEM SHALL báo email đã được dùng.
- WHILE user là `inactive` THE SYSTEM SHALL từ chối đăng nhập.
- WHEN khách nhập đúng mã còn hạn (5 phút) THE SYSTEM SHALL đặt `consumed_at`, đổi user sang `active`, ghi `email_verified_at`, chuyển tới `/dang-nhap?registered`.
- IF mã sai THEN THE SYSTEM SHALL tăng `attempts`, báo lỗi trên form (HTTP 200, không đổi trạng thái user).
- IF đã sai 5 lần hoặc mã hết hạn THEN THE SYSTEM SHALL không nhận mã đó nữa và yêu cầu gửi lại.
- WHEN khách bấm gửi lại sau ít nhất 60 giây THE SYSTEM SHALL đặt `revoked_at` cho mã cũ và gửi mã mới.
- IF bấm gửi lại trước 60 giây THEN THE SYSTEM SHALL không gửi và báo thời gian chờ.
- IF gửi email lỗi THEN THE SYSTEM SHALL giữ user `inactive`, báo lỗi và cho gửi lại.
- THE SYSTEM SHALL chỉ lưu HMAC-SHA-256 (khóa bí mật ngoài repo) của `user_id` và mã; không ghi mã vào log.

## 3. API

Form POST có CSRF, ghi ở `docs/api/CRMS-API.md`: `/dang-ky`, GET và POST `/xac-nhan-otp`, POST `/xac-nhan-otp/gui-lai`. Email đang chờ xác nhận lưu trong session, không đưa lên URL.

## 4. Dữ liệu

- `users`: ghi `status_code`, `email_verified_at`. `auth_tokens` (`otp_activate`): ghi, đọc. Không đổi schema.
- Đăng ký: user, vai trò, token trong một transaction. Gửi email sau khi commit.
- Xác nhận: `UPDATE auth_tokens SET consumed_at = ? WHERE id = ? AND consumed_at IS NULL AND revoked_at IS NULL AND expires_at > ? AND attempts < 5`; chỉ khi đổi 1 dòng mới kích hoạt user, cùng transaction.

## 5. Gọi sang người khác

Không.

## 6. Trường hợp biên

- Người khác đăng ký đè lên email đang chờ xác nhận: mật khẩu theo lần đăng ký cuối; chủ email đổi lại bằng quên mật khẩu (ngoài phạm vi). Họ không kích hoạt được nếu không đọc được hộp thư.
- Bấm xác nhận hai lần: lần hai không đổi gì.
- Hết session khi đang nhập mã: quay lại trang đăng ký.
- Tài khoản mẫu và tài khoản do Admin tạo vẫn `active`, không cần OTP.

## 7. Ngoài phạm vi

Quên mật khẩu, SMS, giới hạn đăng nhập sai, `/api/otp/*` dạng JSON, gộp giỏ guest.

## 8. Câu hỏi

Đã chốt (TanPTH):
- Email chỉ tính là trùng khi đã có tài khoản thật.
- Không giới hạn số mã mỗi ngày, chỉ giữ khoảng chờ 60 giây. Rủi ro: có thể bị dùng để spam một hộp thư hoặc làm cạn hạn mức gửi của SMTP.
- Được thêm `spring-boot-starter-mail`.

Còn mở:
- Q5: SĐT nằm ở tài khoản chưa xác nhận có email khác: vẫn báo trùng (giữ mặc định khi duyệt).
