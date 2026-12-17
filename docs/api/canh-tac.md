# Canh tác

Đối chiếu [CRMS-API](CRMS-API.md). Các API dưới đây có tiền tố `/api/quan-tri`, trừ tải ảnh.

- Farm Owner quản lý `nha-kinh`, `giong-cay`, `quy-trinh-canh-tac`, tạo/sửa/duyệt `mua-vu`, phản hồi sự cố, xác nhận đề xuất và dùng POST `lo/{id}/qr` để bổ sung mã còn thiếu, PATCH để bật/tắt truy xuất.
- Hai vai trò xem GET `mua-vu`, `mua-vu/tien-do`, `mua-vu/{id}/ho-so-canh-tac`, `su-co`, `de-xuat-thu-hoach`, `lo-thu-hoach` và chi tiết lô. Danh sách đề xuất nhận `tuKhoa` để lọc ghi chú hoặc lý do từ chối. POST `/api/tep` nhận file ảnh.
- Field Staff gửi POST dưới `mua-vu/{id}/` cho nhat-ky, tinh-trang, su-co, de-xuat-thu-hoach, thu-hoach. PATCH `su-co/{id}/xu-ly`, POST `lo/{id}/ban-giao`.
- GET `/farm-owner/mua-vu` và `/field-staff/mua-vu` là trang đầu sau đăng nhập.

GET mua-vu, mua-vu/tien-do và hồ sơ trả stage_name, expected_stage, last_record, progress_status thay cho tỷ lệ. Hồ sơ trả stages với ngày dự kiến của từng giai đoạn.

POST /api/quan-tri/mua-vu/tao-nhieu (Farm Owner) nhận {plans: [...]} với mỗi phần tử giống POST mua-vu. Không trùng greenhouse_id. Trả {data: [id,...]} theo thứ tự gửi, rollback toàn bộ khi lỗi. GET nha-kinh trả thêm occupied.

POST nhat-ky nhận cycle_stage_id và note bắt buộc, performed_at và photos tùy chọn. Mỗi lần ghi là một mục công khai riêng trên QR. Ghi chú riêng kiểu cũ không công khai.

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

GET su-co ưu tiên overdue sau 7 ngày không cập nhật.

GET /farm-owner/lo/{id}/xem-truoc chỉ cho Farm Owner, trả HTML nội dung QR trước khi bật, không cấp mã công khai.

Nhật ký nhận performed_at (giờ Việt Nam, yyyy-MM-ddTHH:mm) tùy chọn, tự lưu giờ hệ thống nếu bỏ trống. Nhận kho cần rejection_reason tối đa 255 ký tự khi kg đạt thấp hơn kg giao.

Mỗi hướng dẫn giai đoạn lưu lịch theo dạng “Mỗi N ngày · Tên việc · Nội dung”. Hướng dẫn cũ vẫn hiển thị nguyên văn. GET truy-xuat công khai trả notice thay cho hồ sơ khi lô đã bật bị khóa hoặc hết hạn.

Lô thu hoạch dùng chung lots với GET /api/quan-tri/lo. Hạn dùng sau ngày thu hoạch. POST lo/{id}/ban-giao nhận handed_kg, máy chủ ghi giờ hiện tại khi bỏ qua handed_at. Không lập phiếu mua, giá vốn do Shop Owner nhập. Kg không đạt bằng kg giao trừ received_kg.

## 17/12
Dưới /api/quan-tri, Farm Owner gửi name và plant_type_id khi lưu giống. GET excel-canh-tac/{loai} tải mẫu. POST cùng URL multipart file và confirm=false để xem trước, confirm=true để kiểm tra lại và lưu nguyên lô. Loại gồm nha-kinh, quy-trinh-canh-tac, giong-cay, mua-vu.
Hồ sơ mùa vụ trả cycle_stages. Field Staff gửi POST mua-vu/{id}/giai-doan/{stageId} với action=complete. POST nhat-ky dùng cycle_stage_id thay stage_name. Thu hoạch tự lấy sản phẩm liên kết, không yêu cầu product_id.
POST /api/quan-tri/giong-cay/loai-cay dành riêng cho Farm Owner tạo nhanh loại cây. Nhận name, shelf_life_days nguyên dương và trả data.id. Đây là danh mục dùng chung với shop.
Khi tạo giống, máy chủ tạo sản phẩm nháp cùng tên và loại trong danh mục ẩn Chờ phân loại. Không gửi product_id. Giống đã lập vụ giữ nguyên tên và loại.
Mẫu Excel giống cây gồm tên giống, loại cây, mật độ, số ngày, mô tả và quy trình. Tự tạo sản phẩm cùng giao dịch. Một sản phẩm có tối đa một hồ sơ giống. Dùng mẫu mới sau khi cập nhật.

Farm Owner dùng GET /api/quan-tri/giong-cay/loai-cay để xem danh sách phân trang kèm số giống, quy trình, sản phẩm. PUT và DELETE tại /{id}, PATCH /{id}/trang-thai nhận is_active. Chỉ ngừng khi không có giống đang hoạt động. Chỉ xóa khi không còn giống, quy trình hay sản phẩm. Mẫu Excel loai-cay có tên và hạn dùng mặc định (ngày).

GET và POST /api/quan-tri/excel-canh-tac/cay-trong dùng mẫu chung một sheet. Các cột lần lượt là loại cây, hạn dùng (ngày), tên giống, mật độ, ngày sinh trưởng, mô tả và quy trình tùy chọn. Hạn dùng bắt buộc ở lần đầu khai báo loại mới. Có thể chỉ tạo loại mới bằng hai cột đầu. Quy trình nhận tên cùng loại hoặc lựa chọn từ danh sách. Giới hạn 300 dòng, 2 MB. Các mẫu riêng vẫn hoạt động.

DELETE /api/quan-tri/giong-cay/{id} xóa giống chưa có lịch sử mùa vụ và sản phẩm nháp nguyên gốc chưa sử dụng nếu có. Không xóa quy trình. Tên giống phải bắt đầu bằng tên loại cây, áp dụng cả khi nhập Excel. Chỉ ngừng giống khi không còn kế hoạch hoặc vụ đang sử dụng nhà kính. Chỉ đề xuất, duyệt và thu hoạch khi đã kết thúc các giai đoạn.

Sự cố mới ở trạng thái handling. Farm Owner gửi hướng xử lý qua POST su-co/{id}/phan-hoi. Field Staff dùng PATCH su-co/{id}/xu-ly để cập nhật handling hoặc resolved. Ngày hết hạn lô do máy chủ tính theo loại cây.

POST mua-vu/{id}/de-xuat-thu-hoach nhận note là Thu một lần hoặc Thu nhiều lần. Vụ đã có lô chỉ nhận Thu nhiều lần. GET de-xuat-thu-hoach trả shelf_life_days. POST mua-vu/{id}/thu-hoach tự tính expires_on và tự kết thúc vụ thu một lần. Với vụ thu nhiều lần hoặc đề xuất cũ, final_harvest bắt buộc để quyết định giữ hay giải phóng nhà kính.

Khi final_harvest=false ở vụ thu nhiều lần, POST mua-vu/{id}/thu-hoach mở ngay một giai đoạn chăm sóc. GET hồ sơ mùa vụ trả cycle_stages có harvest_id cho từng bước sau thu. Nhật ký và chuyển trạng thái tiếp tục dùng cycle_stage_id. Không cần tạo lại quy trình.

### Ảnh giống và QR tồn kho
- POST/PUT giống cây nhận photo tùy chọn từ /api/tep. FarmService lưu vào product_images cùng giao dịch nếu sản phẩm chưa có ảnh. Không thay ảnh shop.
- GET /api/quan-tri/lo và /lo/{id} trả anh_dai_dien và qr_code. BatchRepository chỉ trả mã công khai của lô thu hoạch đã nhận kg đạt, còn hạn, cùng điều kiện in tem. Kho và shop xem QR theo lô kể cả khi chưa có SKU.
- Kiểm thử ảnh, bật/tắt truy xuất và hiển thị tồn kho.

### Vị trí sự cố và bảng giống
GET su-co và su-co/{id} trả greenhouse_code, greenhouse_name, variety_name theo vụ. FarmLogService giữ giới hạn shop. Hai vai trò tìm theo vị trí và mở đúng mùa vụ từ danh sách hoặc lịch sử. Căn ảnh cạnh tên giống và ẩn Xem quy trình khi used. Kiểm thử truy vấn và giao diện.

### Nhật ký bắt buộc và đề xuất theo đợt
FarmLogService kiểm tra log cùng vụ và giai đoạn trong transaction, chỉ complete. Hồ sơ vụ trả proposal_status (pending, approved, rejected, harvested hoặc null). Không gửi trùng khi chờ duyệt hoặc đã duyệt chưa thu. HarvestService chuyển sang harvesting lúc duyệt, growing sau thu chưa kết thúc. Kiểm thử từ chối, gửi lại, chăm sóc và thu cuối.

### Tự mở giai đoạn theo lịch
CropSeasonService trả active_stage_id cho bước đầu tiên chưa hoàn thành khi vụ đã duyệt và đến ngày của bước theo giờ Việt Nam. FarmLogService khóa vụ, kiểm tra lịch và lưu trạng thái cùng nhật ký đầu tiên, kể cả ghi hàng loạt. POST giai đoạn chỉ nhận complete. Kiểm thử trước ngày, đúng ngày, ghi sai bước, hoàn thành rồi chờ bước kế tiếp. Merge develop và push ThaiTQ sau kiểm thử.
