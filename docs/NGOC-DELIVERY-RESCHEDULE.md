# Ngọc: hẹn giao lại (15/12/2026)

Kho/chủ shop hẹn giờ tương lai cho vận đơn `failed`, giữ nguyên người giao và mốc bàn giao. Nhân viên giao chờ đến giờ hẹn mới bắt đầu được; lần giao tiếp theo giữ nguyên lịch sử và COD.

API: POST `/api/quan-tri/van-don/{id}/giao-lai`, CSRF, quyền SHOP_OWNER/STAFF/WAREHOUSE_STAFF. Body `{hen_lai_luc: ISO UTC, ly_do: chuỗi 1–500 ký tự, lan_giao: số lần giao đang hiển thị}`. Thành công `{ok:true}`; 400 ngày quá khứ/lý do thiếu, 404 không tồn tại, 409 trạng thái/lần giao đã đổi hoặc thiếu bàn giao. GET danh sách thêm `hen_lai_luc`; GET chi tiết thêm `lich_hen`.

Dữ liệu: cập nhật có điều kiện `shipments.failed -> rescheduled`, `rescheduled_at > NOW(3)`, đúng số lần giao, đã bàn giao, lần giao cuối thất bại và không có lần giao mở. `startDelivery` kiểm tra lịch hẹn bằng giờ DB trong cùng UPDATE. Không sửa schema/SQL. Ghi lý do, giờ hẹn, người hẹn, số lần giao vào payload thông báo `order_status` cho người giao; đọc các thông báo này thành lịch hẹn trong chi tiết. Giữ nguyên toàn bộ `delivery_attempts` cũ. Cập nhật vận đơn và thông báo cùng transaction, lỗi ghi thông báo thì rollback.

Kiểm tra: quyền/CSRF, ngày quá khứ, lịch tương lai, hẹn trùng và snapshot cũ, sai người giao, bắt đầu trước/đúng giờ, lịch sử và COD không đổi, lỗi ghi thông báo rollback. Test DB dùng fixture và rollback.

Phạm vi: một lịch hẹn cho mỗi lần thất bại; đổi giờ sau khi đã hẹn, đổi người giao và hoàn kho là task riêng.

Giới hạn schema hiện tại: lịch sử lý do dùng thông báo lưu trong DB; phải giữ các thông báo lịch hẹn, tách bảng sự kiện khi nhóm duyệt migration. Không có dữ liệu lịch hẹn giả ở frontend.

Kết quả: Maven verify BUILD SUCCESS (186 test); Node 14 test qua, gồm quy đổi giờ Việt Nam, tự mở nút khi đến giờ, chặn submit trùng và escape lý do. HTTP thật đăng nhập kho/người giao, GET danh sách/chi tiết 200, POST hẹn giờ quá khứ 400, dữ liệu trước/sau không đổi. DB fixture rollback kiểm tra lịch tương lai/đến giờ, snapshot cũ, giữ nguyên lần giao và lỗi ghi thông báo.

Thử: đăng nhập `staff@freshfruit.test`, mở `/staff/giao-hang`, lọc Giao thất bại, bấm Hẹn giao lại và chọn giờ Việt Nam trong tương lai. Đăng nhập `giaohang@freshfruit.test` ở cửa sổ khác, mở `/field-staff/giao-hang`; nút Bắt đầu giao lại mở khi đến giờ. Trang Xem chi tiết có giờ/lý do/người hẹn. Mật khẩu demo hiện có không thay đổi. Chưa kiểm tra trực quan trên mobile.
