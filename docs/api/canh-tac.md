# Canh tác

Đối chiếu [CRMS-API](CRMS-API.md). Các API dưới đây có tiền tố `/api/quan-tri`, trừ tải ảnh.

- Farm Owner quản lý `nha-kinh`, `giong-cay`, `quy-trinh-canh-tac`, tạo/sửa/duyệt `mua-vu`, phản hồi sự cố, xác nhận đề xuất và dùng POST `lo/{id}/qr` để bổ sung mã còn thiếu, PATCH để bật/tắt truy xuất.
- Hai vai trò xem GET `mua-vu`, `mua-vu/tien-do`, `mua-vu/{id}/ho-so-canh-tac`, `su-co`, `de-xuat-thu-hoach`, `lo-thu-hoach` và chi tiết lô. Danh sách đề xuất nhận `tuKhoa` để lọc ghi chú hoặc lý do từ chối. POST `/api/tep` nhận file ảnh.
- Field Staff gửi POST dưới `mua-vu/{id}/` cho nhat-ky, tinh-trang, su-co, de-xuat-thu-hoach, thu-hoach. PATCH `su-co/{id}/xu-ly`, POST `lo/{id}/ban-giao`.
- GET `/farm-owner/mua-vu` và `/field-staff/mua-vu` là trang đầu sau đăng nhập.

GET mua-vu, mua-vu/tien-do và hồ sơ trả stage_name, expected_stage, last_record, progress_status thay cho tỷ lệ. Hồ sơ trả stages với ngày dự kiến của từng giai đoạn.

POST /api/quan-tri/mua-vu/tao-nhieu (Farm Owner) nhận {plans: [...]} với mỗi phần tử giống POST mua-vu. Không trùng greenhouse_id. Trả {data: [id,...]} theo thứ tự gửi, rollback toàn bộ khi lỗi. GET nha-kinh trả thêm occupied.

POST nhat-ky nhận cycle_stage_id và note bắt buộc, performed_at và photos tùy chọn. Mỗi lần ghi là một mục công khai riêng trên QR. Ghi chú riêng kiểu cũ không công khai.

POST /api/quan-tri/ban-giao/{id}/nhan-kho chỉ dành cho Field Staff xử lý biên nhận cũ. received_kg là số kg đạt của lần bàn giao, từ 0 đến kg giao. Mỗi lần chỉ xác nhận một lần. Farm Owner quản lý QR sau khi lô đạt. GET /truy-xuat/{maQr} và GET /api/truy-xuat/{maQr} công khai giống, nhật ký chăm sóc được phép công bố, ngày thu và bàn giao của lô đang bật QR.

DELETE /api/quan-tri/quy-trinh-canh-tac/{id} chỉ cho Farm Owner, trả 409 nếu đã áp dụng. GET nha-kinh thêm thông tin mùa vụ, giống cây, quy trình và ngày thu. PATCH trạng thái trả 409 nếu ngừng nhà kính đang có mùa vụ.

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

Lô thu hoạch dùng chung lots với GET /api/quan-tri/lo. Hạn dùng sau ngày thu hoạch. POST lo/{id}/ban-giao nhận received_kg và rejection_reason nếu có kg loại. Máy chủ lấy lượng giao bằng toàn bộ sản lượng và ghi nhận cùng thời điểm. Không lập phiếu mua, giá xuất do Farm Owner chốt trước bàn giao. Kg không đạt bằng kg giao trừ received_kg.

## 17/12
GET excel-canh-tac/{loai} tải mẫu. POST cùng URL multipart file và confirm=false để xem trước, confirm=true để kiểm tra lại và lưu nguyên lô. Loại gồm nha-kinh, quy-trinh-canh-tac, giong-cay, mua-vu.
Hồ sơ mùa vụ trả cycle_stages. Field Staff gửi POST mua-vu/{id}/giai-doan/{stageId} với action=complete. POST nhat-ky dùng cycle_stage_id thay stage_name. Thu hoạch tự lấy sản phẩm liên kết, không yêu cầu product_id.

Sự cố mới ở trạng thái handling. Farm Owner gửi hướng xử lý qua POST su-co/{id}/phan-hoi. Field Staff dùng PATCH su-co/{id}/xu-ly để cập nhật handling hoặc resolved. Field Staff nhập hạn dùng khi ghi thu hoạch.

### Ảnh giống và QR tồn kho
- GET /api/quan-tri/lo và /lo/{id} trả anh_dai_dien và qr_code. BatchRepository chỉ trả mã công khai của lô thu hoạch đã nhận kg đạt, còn hạn, cùng điều kiện in tem. Kho và shop xem QR theo lô kể cả khi chưa có SKU.
- Kiểm thử ảnh, bật/tắt truy xuất và hiển thị tồn kho.

### Vị trí sự cố và bảng giống
GET su-co và su-co/{id} trả greenhouse_code, greenhouse_name, variety_name theo vụ. FarmLogService giữ giới hạn shop. Hai vai trò tìm theo vị trí và mở đúng mùa vụ từ danh sách hoặc lịch sử. Căn ảnh cạnh tên giống và ẩn Xem quy trình khi used. Kiểm thử truy vấn và giao diện.

### Nhật ký bắt buộc và đề xuất theo đợt
FarmLogService kiểm tra log cùng vụ và giai đoạn trong transaction, chỉ complete. Hồ sơ vụ trả proposal_status (pending, approved, rejected, harvested hoặc null). Không gửi trùng khi chờ duyệt hoặc đã duyệt chưa thu. HarvestService chuyển sang harvesting lúc duyệt, growing sau thu chưa kết thúc. Kiểm thử từ chối, gửi lại, chăm sóc và thu cuối.

### Tự mở giai đoạn theo lịch
CropSeasonService trả active_stage_id cho bước đầu tiên chưa hoàn thành khi vụ đã duyệt và đến ngày của bước theo giờ Việt Nam. FarmLogService khóa vụ, kiểm tra lịch và lưu trạng thái cùng nhật ký đầu tiên, kể cả ghi hàng loạt. POST giai đoạn chỉ nhận complete. Kiểm thử trước ngày, đúng ngày, ghi sai bước, hoàn thành rồi chờ bước kế tiếp. Merge develop và push ThaiTQ sau kiểm thử.

### Nhà vườn và chu kỳ chăm sóc
- Danh mục Nhà vườn được tạo khi khởi động nếu đã có shop. Sản phẩm thuộc danh mục tạo giống chờ bổ sung trong cùng giao dịch. Giữ loại mặc định nội bộ. Không xóa sản phẩm từ farm.
- GET giong-cay và PUT giong-cay/{id} dùng density, expected_growth_days, harvest_type (single/multiple), procedure_id và aftercare_procedure_id. Excel điền sẵn sản phẩm thiếu dữ liệu, xác thực theo ID trong giao dịch. Quy trình có procedure_type initial/aftercare. Giữ lịch sử cũ.
- Mùa vụ chọn quy trình ban đầu hoặc chăm sóc đã liên kết. Đề xuất tự lấy hình thức thu, Farm Owner quyết định final_harvest khi duyệt. Staff ghi expires_on. Đợt tiếp mở lại các bước chăm sóc theo lịch. Đợt cuối trả nhà kính.
- PATCH /api/quan-tri/lo/{id} với gia_nhap_kg dành cho Farm Owner, chốt một lần trước bàn giao. Giữ giá lô đã ghi. Kiểm tra quyền, giá, vòng lặp, Excel và QR.

- POST mua-vu/{id}/de-xuat-thu-hoach nhận {}. Máy chủ lấy hình thức từ giống. POST de-xuat-thu-hoach/{id}/xac-nhan nhận decision_code và final_harvest bắt buộc khi duyệt giống multiple. Giống single luôn kết thúc sau thu.
- POST mua-vu/{id}/thu-hoach nhận proposal_id, harvested_on, expires_on, quantity_kg và photos. Mỗi bước chăm sóc sau thu liên kết cả harvest_id và procedure_stage_id. Dùng cycle_stage_id khi ghi nhật ký để phân biệt các đợt.
- GET excel-canh-tac/giong-cay điền tối đa 300 dòng chờ. Bỏ qua dòng chưa chọn hình thức thu. Khóa theo product_id và kiểm tra lại tên khi xác nhận. Hai cột quy trình dùng mã hoặc lựa chọn từ danh sách.


### Cập nhật canh tác và xử lý mất mùa
Các đường dẫn dưới /api/quan-tri. POST mua-vu/{id}/mat-mua/{incidentId} cho FARM_OWNER, body {note} bắt buộc, chỉ dùng ảnh đã ghi của sự cố, khóa vụ và kiểm tra điều kiện. POST mua-vu/{id}/ket-thuc chỉ hủy kế hoạch. PATCH su-co/{id}/xu-ly nhận thêm incident_status_code=unrecoverable, lưu hành động [Không thể khắc phục] và giữ handling. Nhật ký dùng giờ máy chủ. Tên quy trình mới là Nhóm cây · Tên, nhóm là tiền tố nguyên từ của tên giống hiện có. Excel dùng cùng định dạng. Hạn dùng gửi expires_on tính từ số ngày.

### Lịch thực tế và xác nhận chất lượng một bước
Thay thế quy định trước. Bỏ POST de-xuat-thu-hoach/{id}/thu-hoi. POST lo/{id}/ban-giao nhận received_kg, rejection_reason, tự lấy toàn bộ kg thu và ghi nhận trong cùng transaction. POST ban-giao/{id}/nhan-kho chỉ xử lý biên nhận cũ. POST mua-vu/{id}/thu-hoach tự lấy ngày Việt Nam, harvested_on nếu gửi phải trùng hôm nay. Kế hoạch tạo, sửa, nhập hoặc duyệt không được có ngày bắt đầu trước hôm nay.
