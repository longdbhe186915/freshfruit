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

### Nhà vườn và chu kỳ chăm sóc
- Danh mục Nhà vườn được tạo khi khởi động nếu đã có shop. Sản phẩm thuộc danh mục tạo giống chờ bổ sung trong cùng giao dịch. Giữ loại mặc định nội bộ. Không xóa sản phẩm từ farm.
- GET giong-cay và PUT giong-cay/{id} dùng density, expected_growth_days, harvest_type (single/multiple), procedure_id và aftercare_procedure_id. Excel điền sẵn sản phẩm thiếu dữ liệu, xác thực theo ID trong giao dịch. Quy trình có procedure_type initial/aftercare. Giữ lịch sử cũ.
- Mùa vụ chọn quy trình ban đầu hoặc chăm sóc đã liên kết. Đề xuất tự lấy hình thức thu, Farm Owner quyết định final_harvest khi duyệt. Staff ghi expires_on. Đợt tiếp mở lại các bước chăm sóc theo lịch. Đợt cuối trả nhà kính.
- PATCH /api/quan-tri/lo/{id} với gia_nhap_kg dành cho Farm Owner, chốt một lần trước bàn giao. Giữ giá lô đã ghi. Kiểm tra quyền, giá, vòng lặp, Excel và QR.
- [x] 18/12 áp dụng UpdateGarden --add-fields và --stage-rules. Dữ liệu cũ giữ nguyên, một danh mục Nhà vườn. Đã kiểm tra Excel, giai đoạn lặp, quyền chốt giá, hạn lô và QR. 47 kiểm thử Java theo nhóm và 21 kiểm thử JS farm/QR đạt. Hai kiểm thử voucher ở ho-so.test.js thiếu con_luot_cua_toi, ngoài phạm vi.


### Cập nhật canh tác và xử lý mất mùa
- [x] Kiểm tra nhóm cây, nhật ký, báo sự cố, mất mùa, thu hồi duyệt, thời hạn và QR.
- 21 kiểm thử Java canh tác và thu hoạch cùng 23 kiểm thử JS canh tác/QR đạt. Đã rà soát nhánh theo ponytail-review. Maven verify toàn dự án còn lỗi kiểm thử tích hợp ngoài canh tác (kho, hoàn tiền, doanh thu). Chưa kiểm tra trực quan trên điện thoại.

### Chăm sóc giữa các đợt thu
- [x] Đổi quy trình sau thu trong vụ và kiểm thử lịch sử.
- Maven verify theo nhóm canh tác, thu hoạch và 24 kiểm thử JS đạt. Đã kiểm tra đổi sau khi duyệt, bảo vệ bước đã sinh, QR, chuyển về thu một lần sau khi kết thúc.

### Lịch thực tế và xác nhận chất lượng một bước
- [x] Sửa điều kiện ngày, dời lịch, quyết định duyệt và xác nhận kg.
- Biên dịch Java thành công, đã kiểm tra cú pháp JS. Tạm dừng chạy kiểm thử theo yêu cầu. Không sửa schema.
