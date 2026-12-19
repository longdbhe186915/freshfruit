TrangTraiService cấp mã và bảo vệ danh mục. MuaVuService và GhiNhanService khóa từng vụ theo id, ghi đồng bộ và lưu lý do kết thúc. ThuHoachService khóa lô trước bàn giao. TruyXuatService lọc theo lô. Kiểm tra MockMvc, MySQL rollback và Node. Xem SPEC.md cho bảng và điều kiện.

17/12 – Migration bổ sung 4 cột, crop_cycle_stages và lookup_values. FarmService quản lý liên kết, CropSeasonService tạo lịch, FarmLogService khóa vụ khi chuyển bước, HarvestService lấy sản phẩm từ giống, TraceabilityService đọc nhật ký. FarmExcelService dùng POI và transaction chung. Kiểm thử migration, API, rollback, UI.

17/12 – FarmService tạo sản phẩm nháp khi thêm giống. Không sửa shop hoặc phiếu mua. Không thêm cột nguồn.

- [x] Cây trồng hai tab, FarmService khóa loại khi kiểm tra liên kết, FarmExcelService nhập loại theo giao dịch, kiểm thử CRUD và Excel.
- [x] Nhập cây trồng một sheet trên cả hai tab. FarmExcelService đối chiếu tên, hạn dùng, quy trình, ghi theo lô trong một giao dịch. Kiểm thử trùng, lỗi, dùng lại loại và tạo nháp.
- [x] Giai đoạn chăm sóc sau thu hoạch. Migration liên kết harvest_id, mở giai đoạn cùng giao dịch ghi lô, hỗ trợ ghi nhật ký, chặn đề xuất khi chưa đóng, kiểm thử QR nhiều đợt.

### Ảnh giống và QR tồn kho
- POST/PUT giống cây nhận photo tùy chọn từ /api/tep. FarmService lưu vào product_images cùng giao dịch nếu sản phẩm chưa có ảnh. Không thay ảnh shop.
- GET /api/quan-tri/lo và /lo/{id} trả anh_dai_dien và qr_code. BatchRepository chỉ trả mã công khai của lô thu hoạch đã nhận kg đạt, còn hạn, cùng điều kiện in tem. Kho và shop xem QR theo lô kể cả khi chưa có SKU.
- Kiểm thử ảnh, bật/tắt truy xuất và hiển thị tồn kho.

### Vị trí sự cố và bảng giống
GET su-co và su-co/{id} trả greenhouse_name, variety_name theo vụ. FarmLogService giữ giới hạn shop. Hai vai trò tìm theo vị trí và mở đúng mùa vụ từ danh sách hoặc lịch sử. Căn ảnh cạnh tên giống và ẩn Xem quy trình khi used. Kiểm thử truy vấn và giao diện.

### Nhật ký bắt buộc và đề xuất theo đợt
FarmLogService kiểm tra log cùng vụ và giai đoạn trong transaction, chỉ complete. Hồ sơ vụ trả proposal_status (pending, approved, rejected, harvested hoặc null). Không gửi trùng khi chờ duyệt hoặc đã duyệt chưa thu. HarvestService chuyển sang harvesting lúc duyệt, growing sau thu chưa kết thúc. Kiểm thử từ chối, gửi lại, chăm sóc và thu cuối.

### Tự mở giai đoạn theo lịch
CropSeasonService trả active_stage_id cho bước đầu tiên chưa hoàn thành khi vụ đã duyệt và đến ngày của bước theo giờ Việt Nam. FarmLogService khóa vụ, kiểm tra lịch và lưu trạng thái cùng nhật ký đầu tiên, kể cả ghi hàng loạt. POST giai đoạn chỉ nhận complete. Kiểm thử trước ngày, đúng ngày, ghi sai bước, hoàn thành rồi chờ bước kế tiếp. Merge develop và push ThaiTQ sau kiểm thử.

### Nhà vườn và chu kỳ chăm sóc
- Danh mục Nhà vườn được tạo khi khởi động nếu đã có shop. Sản phẩm thuộc danh mục tạo giống chờ bổ sung trong cùng giao dịch. Giữ loại mặc định nội bộ. Không xóa sản phẩm từ farm.
- GET giong-cay và PUT giong-cay/{id} dùng density, expected_growth_days, harvest_type (single/multiple), procedure_id và aftercare_procedure_id. Excel điền sẵn sản phẩm thiếu dữ liệu, xác thực theo ID trong giao dịch. Quy trình có procedure_type initial/aftercare. Giữ lịch sử cũ.
- Mùa vụ chọn quy trình ban đầu hoặc chăm sóc đã liên kết. Đề xuất tự lấy hình thức thu, Farm Owner quyết định final_harvest khi duyệt. Staff ghi expires_on. Đợt tiếp mở lại các bước chăm sóc theo lịch. Đợt cuối trả nhà kính.
- PATCH /api/quan-tri/lo/{id} với gia_nhap_kg dành cho Farm Owner, chốt một lần trước bàn giao. Giữ giá lô đã ghi. Kiểm tra quyền, giá, vòng lặp, Excel và QR.
- [x] 18/12 áp dụng UpdateGarden --add-fields và --stage-rules. Dữ liệu cũ giữ nguyên, một danh mục Nhà vườn. Đã kiểm tra Excel, giai đoạn lặp, quyền chốt giá, hạn lô và QR. 47 kiểm thử Java theo nhóm và 21 kiểm thử JS farm/QR đạt. Hai kiểm thử voucher ở ho-so.test.js thiếu con_luot_cua_toi, ngoài phạm vi.


### Cập nhật canh tác và xử lý mất mùa
Giữ schema. FarmService và FarmExcelService kiểm tra nhóm. FarmLogService khóa vụ, kiểm tra sự cố và minh chứng trước khi hủy. HarvestService thu hồi đề xuất trong transaction. DTO và API giữ ngày hết hạn tuyệt đối. Kiểm tra Java và JS cho nghiệp vụ và giao diện.

### Chăm sóc giữa các đợt thu
FarmService khóa giống, kiểm tra crop_cycles khi đổi hình thức, bảo vệ quy trình đã dùng trong crop_cycle_stages. Cập nhật form giống và test thay đổi trước khi thu, sau khi kết thúc.

### Lịch thực tế và xác nhận chất lượng một bước
CropSeasonService, FarmExcelService kiểm tra ngày. FarmLogService cập nhật lịch trong giao dịch hoàn thành bước. HarvestService khóa lô, gộp giao và nhận, dùng ngày máy chủ. Sửa DTO, controller và màn hình theo vai trò, giữ schema. Theo yêu cầu tạm dừng chạy test.
