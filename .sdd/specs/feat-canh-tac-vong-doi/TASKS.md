- [x] Hoàn thiện vòng đời liên tầng, kiểm tra quyền, lịch sử, thao tác nhóm, sự cố, bàn giao và QR.

- [x] Migration và dữ liệu cũ
- [x] Liên kết, giai đoạn, nhật ký, QR
- [x] Mẫu Excel, xem trước và lưu bốn loại
- [x] Kiểm thử

- [x] Tạo nháp từ giống và Excel, giữ nguyên shop và phiếu mua, kiểm thử phân quyền và kho.

- [x] Cây trồng hai tab, FarmService khóa loại khi kiểm tra liên kết, FarmExcelService nhập loại theo giao dịch, kiểm thử CRUD và Excel.
- [x] Nhập cây trồng một sheet trên cả hai tab. FarmExcelService đối chiếu tên, hạn dùng, quy trình, ghi theo lô trong một giao dịch. Kiểm thử trùng, lỗi, dùng lại loại và tạo nháp.
- [x] Giai đoạn chăm sóc sau thu hoạch. Migration liên kết harvest_id, mở giai đoạn cùng giao dịch ghi lô, hỗ trợ ghi nhật ký, chặn đề xuất khi chưa đóng, kiểm thử QR nhiều đợt.

### Ảnh giống và QR tồn kho
- POST/PUT giống cây nhận photo tùy chọn từ /api/tep. FarmService lưu vào product_images cùng giao dịch nếu sản phẩm chưa có ảnh. Không thay ảnh shop.
- GET /api/quan-tri/lo và /lo/{id} trả anh_dai_dien và qr_code. BatchRepository chỉ trả mã công khai của lô thu hoạch đã nhận kg đạt, còn hạn, cùng điều kiện in tem. Kho và shop xem QR theo lô kể cả khi chưa có SKU.
- Kiểm thử ảnh, bật/tắt truy xuất và hiển thị tồn kho.

- [x] Đã nối ảnh giống và QR theo lô cho kho và shop. Maven verify theo nhóm 34 test, Node 140 test đạt. Chưa thử in thực tế.

### Vị trí sự cố và bảng giống
GET su-co và su-co/{id} trả greenhouse_name, variety_name theo vụ. FarmLogService giữ giới hạn shop. Hai vai trò tìm theo vị trí và mở đúng mùa vụ từ danh sách hoặc lịch sử. Căn ảnh cạnh tên giống và ẩn Xem quy trình khi used. Kiểm thử truy vấn và giao diện.

- [x] Vị trí sự cố theo vụ, ảnh cạnh tên giống và ẩn thao tác theo lịch sử lập vụ. 34 test Java theo nhóm và 141 test JS đạt.

### Nhật ký bắt buộc và đề xuất theo đợt
FarmLogService kiểm tra log cùng vụ và giai đoạn trong transaction, chỉ complete. Hồ sơ vụ trả proposal_status (pending, approved, rejected, harvested hoặc null). Không gửi trùng khi chờ duyệt hoặc đã duyệt chưa thu. HarvestService chuyển sang harvesting lúc duyệt, growing sau thu chưa kết thúc. Kiểm thử từ chối, gửi lại, chăm sóc và thu cuối.

- [x] Bắt buộc nhật ký theo giai đoạn, khóa đề xuất theo đợt và mở lại chăm sóc sau thu. 34 test Java theo nhóm và 142 test JS đạt.

### Tự mở giai đoạn theo lịch
CropSeasonService trả active_stage_id cho bước đầu tiên chưa hoàn thành khi vụ đã duyệt và đến ngày của bước theo giờ Việt Nam. FarmLogService khóa vụ, kiểm tra lịch và lưu trạng thái cùng nhật ký đầu tiên, kể cả ghi hàng loạt. POST giai đoạn chỉ nhận complete. Kiểm thử trước ngày, đúng ngày, ghi sai bước, hoàn thành rồi chờ bước kế tiếp. Merge develop và push ThaiTQ sau kiểm thử.

- [x] Tự mở giai đoạn theo ngày, ghi nhật ký riêng hoặc hàng loạt. Đã tích hợp develop f42763f, giữ giao diện kho mới và QR. 34 test Java theo nhóm và 149 test JavaScript đạt.
