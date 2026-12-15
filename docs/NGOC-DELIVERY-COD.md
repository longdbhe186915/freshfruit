# Xác nhận tiền COD thực thu — 15/12/2026

Phạm vi được người dùng yêu cầu: nhân viên giao nhập tiền thực nhận khi báo giao thành công; server kiểm đúng tổng đơn và lưu vào lần giao. Dùng schema, vai trò, CSRF và màn giao hàng hiện tại.

- POST `/api/giao-hang/{id}/hoan-tat` nhận `{ket_qua, ly_do_that_bai?, anh?, ghi_chu?, cod_thu?}`. `cod_thu` là số tiền VND, tối đa 13 chữ số phần nguyên và 2 chữ số thập phân, không âm.
- Giao thành công đơn COD: bắt buộc có `cod_thu` và bằng chính xác tổng tiền lấy từ DB (gồm phí ship, trừ giảm giá). Không lấy tổng đơn từ client, không tự điền tiền đã thu.
- Thành công luôn cần ít nhất một ảnh không rỗng. Thất bại cần lý do hợp lệ. Online/thất bại không nhận `cod_thu`, không ghi tiền COD.
- Thiếu/sai đầu vào trả 400 kèm field; sai người 404; trạng thái/lần giao đã thay đổi trả 409. Tiền sai/thiếu ảnh không đổi lần giao, vận đơn, trạng thái đơn hay thanh toán.
- Đóng lần giao, đổi vận đơn, đơn hàng, thanh toán COD sang paid và thông báo nằm trong cùng transaction; lỗi cập nhật bước sau phải rollback các bước trước. Gửi hoàn tất lần hai không ghi lại tiền/thông báo.
- Form hiển thị số cần thu, ô nhập thực thu ban đầu trống; chặn sai tiền trước khi upload ảnh. Online không hiện ô COD. Lịch sử chi tiết dùng lại trường cod_thu đã có.
- Không thay schema, cổng thanh toán, dữ liệu demo đã nhập hoặc nghiệp vụ hẹn giao lại.

Kiểm tra: service unit test các nhánh tiền/ảnh/online/sai người; API validation và quyền; DB fixture rollback xác nhận snapshot và hoàn tất trùng; JS test form, gửi dữ liệu, sai tiền trước upload.

Kết quả: `mvn -o verify` BUILD SUCCESS với 182 test; hai file test JS giao hàng qua 11 test. HTTP thật kiểm thiếu tiền, tiền âm, tiền lệch và thiếu ảnh đều nhận 400 kèm field; dữ liệu chi tiết vận đơn trước/sau giống nhau. DB fixture kiểm hoàn tất thành công đúng COD, paid, gửi lại không cộng/ghi thông báo lần hai; lỗi đổi trạng thái đơn rollback transaction. Importer đã biên dịch theo request mới, không chạy nhập lại dữ liệu demo.

Thử: đăng nhập `giaohang@freshfruit.test`, mở `/field-staff/giao-hang`, chọn vận đơn đang giao và bấm Giao thành công. Nhập tiền thực nhận, chọn ảnh và xác nhận. Thử số khác tổng cần thu sẽ báo lỗi; xem Xem chi tiết để kiểm tra COD thực thu trong lịch sử sau khi giao đúng. Client cũ cần tải lại script mới để gửi `cod_thu`.
