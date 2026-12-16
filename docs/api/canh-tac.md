# Canh tác

Đối chiếu [CRMS-API](CRMS-API.md). Các API dưới đây có tiền tố `/api/quan-tri`, trừ tải ảnh.

- Farm Owner quản lý `nha-kinh`, `giong-cay`, `quy-trinh-canh-tac`, tạo/sửa/duyệt `mua-vu`, phản hồi sự cố, xác nhận đề xuất và dùng POST `lo/{id}/qr` để bổ sung mã còn thiếu, PATCH để bật/tắt truy xuất.
- Hai vai trò xem GET `mua-vu`, `mua-vu/tien-do`, `mua-vu/{id}/ho-so-canh-tac`, `su-co`, `de-xuat-thu-hoach`, `lo-thu-hoach` và chi tiết lô. Danh sách đề xuất nhận `tuKhoa` để lọc ghi chú hoặc lý do từ chối. POST `/api/tep` nhận file ảnh.
- Field Staff gửi POST dưới `mua-vu/{id}/` cho nhat-ky, tinh-trang, su-co, de-xuat-thu-hoach, thu-hoach. PATCH `su-co/{id}/xu-ly`, POST `lo/{id}/ban-giao`.
- GET `/farm-owner/mua-vu` và `/field-staff/mua-vu` là trang đầu sau đăng nhập.

GET mua-vu, mua-vu/tien-do và hồ sơ trả stage_name, expected_stage, last_record, progress_status thay cho tỷ lệ. Hồ sơ trả stages với ngày dự kiến của từng giai đoạn.

POST /api/quan-tri/mua-vu/tao-nhieu (Farm Owner) nhận {plans: [...]} với mỗi phần tử giống POST mua-vu. Không trùng greenhouse_id. Trả {data: [id,...]} theo thứ tự gửi, rollback toàn bộ khi lỗi. GET nha-kinh trả thêm occupied.

POST nhat-ky nhận stage_name và note bắt buộc, performed_at và photos tùy chọn. Mỗi lần ghi là một mục công khai riêng trên QR. Ghi chú riêng kiểu cũ không công khai.

POST /api/quan-tri/ban-giao/{id}/nhan-kho chỉ dành cho Field Staff. received_kg là số kg đạt của lần bàn giao, từ 0 đến kg giao. Mỗi lần chỉ xác nhận một lần. Farm Owner quản lý QR sau khi lô đạt. GET /truy-xuat/{maQr} và GET /api/truy-xuat/{maQr} công khai giống, nhật ký chăm sóc được phép công bố, ngày thu và bàn giao của lô đang bật QR.

DELETE /api/quan-tri/quy-trinh-canh-tac/{id} chỉ cho Farm Owner, trả 409 nếu đã áp dụng. GET nha-kinh thêm thông tin mùa vụ, giống cây, quy trình và ngày thu. PATCH trạng thái trả 409 nếu ngừng nhà kính đang có mùa vụ.

POST/PUT giong-cay nhận density (cây/m², dương) và procedure_id tùy chọn cùng loại cây. Tạo/sửa mùa vụ tự lấy diện tích và làm tròn xuống số cây theo mật độ. Quy trình gắn với giống được bảo vệ tới khi gỡ liên kết, quy trình đã dùng trong mùa vụ luôn được giữ.

Ảnh nhật ký và thu hoạch mới xuất hiện tự động trên QR khi công khai. Ảnh cũ giữ quyền hiển thị trước đây. Không còn API duyệt ảnh.

### Nguồn giống
POST/PUT mua-vu không yêu cầu nguồn giống. POST ket-thuc cho phép gửi {} khi hủy vụ planned hoặc approved trước ngày trồng. Các trường hợp khác cần note.

## Vòng đời canh tác ngày 16/12
- POST mua-vu/duyet-nhieu nhận ids. POST mua-vu/{id}/ket-thuc nhận note và photos. Farm Owner.
- POST mua-vu/nhat-ky-nhieu nhận entries theo từng cycle_id và bản ghi diary. Field Staff. Ghi tất cả hoặc rollback.
- POST lo/{id}/ban-giao chỉ một lần. Xung đột 409. Mã nhà kính do máy chủ cấp.

POST su-co/{id}/xac-nhan thuộc chủ vườn, cần note. GET su-co ưu tiên overdue sau 7 ngày không cập nhật.

GET /farm-owner/lo/{id}/xem-truoc chỉ cho Farm Owner, trả HTML nội dung QR trước khi bật, không cấp mã công khai.

Nhật ký nhận performed_at (giờ Việt Nam, yyyy-MM-ddTHH:mm) tùy chọn, tự lưu giờ hệ thống nếu bỏ trống. Nhận kho cần rejection_reason tối đa 255 ký tự khi kg đạt thấp hơn kg giao.

Mỗi hướng dẫn giai đoạn lưu lịch theo dạng “Mỗi N ngày · Tên việc · Nội dung”. Hướng dẫn cũ vẫn hiển thị nguyên văn. GET truy-xuat công khai trả notice thay cho hồ sơ khi lô đã bật bị khóa hoặc hết hạn.

Lô thu hoạch dùng chung lots với GET /api/quan-tri/lo. Hạn dùng sau ngày thu hoạch. POST lo/{id}/ban-giao nhận handed_kg, máy chủ ghi giờ hiện tại khi bỏ qua handed_at. Không lập phiếu mua, giá vốn do Shop Owner nhập. Kg không đạt bằng kg giao trừ received_kg.
