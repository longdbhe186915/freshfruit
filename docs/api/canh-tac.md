# Canh tác

Đối chiếu [CRMS-API](CRMS-API.md). Các API dưới đây có tiền tố `/api/quan-tri`, trừ tải ảnh.

- Farm Owner quản lý `nha-kinh`, `giong-cay`, `quy-trinh-canh-tac`, tạo/sửa/duyệt `mua-vu`, phản hồi sự cố, xác nhận đề xuất và dùng POST `lo/{id}/qr` để bổ sung mã còn thiếu, PATCH để bật/tắt truy xuất.
- Hai vai trò xem GET `mua-vu`, `mua-vu/tien-do`, `mua-vu/{id}/ho-so-canh-tac`, `su-co`, `de-xuat-thu-hoach`, `lo-thu-hoach` và chi tiết lô. Danh sách đề xuất nhận `tuKhoa` để lọc ghi chú hoặc lý do từ chối. POST `/api/tep` nhận file ảnh.
- Field Staff gửi POST dưới `mua-vu/{id}/` cho nhat-ky, tinh-trang, su-co, de-xuat-thu-hoach, thu-hoach. PATCH `su-co/{id}/xu-ly`, POST `lo/{id}/ban-giao`.
- GET `/farm-owner/tien-do` và `/field-staff/tien-do` là trang đầu sau đăng nhập.

GET mua-vu, mua-vu/tien-do và hồ sơ trả stage_name, expected_stage, last_record, progress_status thay cho tỷ lệ. Hồ sơ trả stages với ngày dự kiến của từng giai đoạn.

POST /api/quan-tri/mua-vu/tao-nhieu (Farm Owner) nhận {plans: [...]} với mỗi phần tử giống POST mua-vu. Không trùng greenhouse_id. Trả {data: [id,...]} theo thứ tự gửi, rollback toàn bộ khi lỗi. GET nha-kinh trả thêm occupied.

Hồ sơ mùa vụ trả care_activities và hướng dẫn từng giai đoạn. POST nhat-ky nhận thêm activities (danh sách hoạt động chọn từ hồ sơ), note dùng cho ghi chú riêng.

POST /api/quan-tri/ban-giao/{id}/nhan-kho chỉ dành cho Field Staff. received_kg là số kg đạt của lần bàn giao, từ 0 đến kg giao. Mỗi lần chỉ xác nhận một lần. Farm Owner quản lý QR sau khi lô đạt. GET /truy-xuat/{maQr} và GET /api/truy-xuat/{maQr} công khai giống, nhật ký chăm sóc được phép công bố, ngày thu và bàn giao của lô đang bật QR.
