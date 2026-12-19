# Vòng đời canh tác và truy xuất theo lô
Status: Approved by user for implementation | Màn Farm Owner, Field Staff, khách xem QR

## Bối cảnh
Một vụ thuộc một nhà kính. Thao tác nhiều vụ giúp giảm nhập liệu nhưng giữ riêng lịch sử và ảnh. Không thay schema.

## Tiêu chí nghiệm thu
1. Máy chủ cấp mã nhà kính duy nhất khi tạo. Sửa không đổi mã. Khi đang chiếm dụng, chặn đổi diện tích, bảo trì và ngừng hoạt động. Hiển thị cây, lịch, liên kết vụ, cảnh báo tên trùng và kế hoạch giao nhau.
2. Giống chỉ mô tả giống và thông số lập kế hoạch. Không hỏi nguồn hay ngày nhận tại đây. Vụ mới yêu cầu nhà cung cấp và nơi sản xuất, mã lô tùy chọn, không tự lấy nguồn vụ cũ. Giữ nguồn lịch sử.
3. Chỉ quy trình đã liên kết với giống, giai đoạn có thứ tự và số ngày dương. Tổng ngày gợi ý ngày thu, cảnh báo chênh lệch sinh trưởng. Xem nơi dùng. Chặn sửa/xóa bản đã dùng.
4. Tạo và duyệt nhiều vụ nguyên tử. Vụ chưa bắt đầu không ghi nhật ký. Hủy kế hoạch hoặc kết thúc mất mùa có lý do, người ghi, thời gian và ảnh nếu có. Dùng cancelled, giải phóng nhà, chặn đề xuất cũ, bảo toàn lô đã thu và nhật ký.
5. Theo từng kỳ của giai đoạn, hiển thị việc chủ vườn khai báo, hướng dẫn và lịch sử thực hiện. Không tự suy ra đã hoàn thành từ ngày tháng. Ghi nhiều vụ cùng quy trình và kỳ, tách ảnh theo vụ. Chọn bón phân cần ghi vật tư và liều thực tế. Cho ghi tỉa lá. Không bịa định mức.
6. Theo dõi lần cập nhật sự cố gần nhất, cảnh báo quá hạn, không tự giải quyết. Chủ vườn đưa hướng xử lý hoặc kết thúc vụ mất mùa, Field Staff ghi kết quả và xác nhận đã xử lý. Không ghi nhận sự cố chưa khắc phục là đã chữa.
7. Một đề xuất chờ mỗi vụ. Hiện giai đoạn, nhật ký, ảnh và sự cố khi duyệt. Từ chối cần lý do. Kiểm tra lại sự cố khi thu.
8. Đề xuất đã duyệt chỉ dùng một lần, sản phẩm đúng liên kết giống, kg dương, hạn dùng hợp lệ. Phân biệt từng đợt và đợt cuối. Mỗi đợt một lô.
9. Một lần bàn giao duy nhất mỗi lô. Field Staff xác nhận một lần, 0 ≤ đạt ≤ giao. Tính kg loại, 0 kg không tăng tồn và không bật QR. Không ghi đè biên nhận cũ.
10. Chủ vườn xem trước, kiểm tra kg đạt, hạn và trạng thái lô trước khi bật mã ổn định. Cảnh báo thiếu ảnh theo giai đoạn.
11. QR chỉ công khai nguồn vụ, việc và ảnh được phép đến mốc của lô. Phân biệt lịch dự kiến với thực tế. Lô bị khóa, hết hạn chỉ trả thông báo khi đã công khai. Không lộ ghi chú nội bộ hay đơn của người khác.

## API và dữ liệu
Xem docs/api/canh-tac.md. Mỗi lệnh ghi một transaction. Khóa crop_cycles theo thứ tự id, greenhouses khi duyệt, harvests và lots trước khi ghi handovers. Dùng farm_records, procedure_stages, harvest_proposals, app_settings hiện có. Lỗi đầu vào 400, sai quyền 403, không tồn tại 404, xung đột 409.
## Tích hợp và biên
Giữ cách ghi lots.accepted_kg của kho. Không tự tạo phiếu nhập trùng. Test gửi đồng thời, rollback khi một vụ sai, lô cũ nhiều biên nhận, mất mùa sau thu một phần, sự cố sau duyệt, QR đợt trước và truy cập chéo.
## Ngoài phạm vi
Chứng nhận, phân công, dashboard, xóa lịch sử và tự cấp quyền điều chỉnh kho.
## Quyết định
Sau 7 ngày chưa cập nhật sự cố, cảnh báo chủ vườn. Field Staff xác nhận đã xử lý. Chủ vườn hướng dẫn hoặc kết thúc mất mùa.
Chỉ ngừng giống khi không còn kế hoạch, vụ chưa kết thúc hoặc nhà kính đang sử dụng. QR giữ nhật ký theo mốc lô. Chăm sóc tiếp tạo các giai đoạn liên kết cả đợt thu và bước quy trình.

### Ảnh giống và QR tồn kho
- Ảnh sản phẩm do Shop Owner quản lý. Giống lấy ảnh đại diện theo product_id.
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


### Cập nhật canh tác và xử lý mất mùa
Nhật ký đơn và nhóm lấy thời điểm máy chủ. Chặn báo sự cố mới khi không còn bước mở hay chờ, cho xử lý sự cố đã có. Chỉ Farm Owner được kết thúc mất mùa từ sự cố chưa xử lý của vụ đang chạy, có ảnh, lý do, mức nghiêm trọng hoặc báo không thể khắc phục, không có đề xuất chờ hoặc đã duyệt chưa thu. Giữ các lô và lịch sử. Không thu hồi quyết định duyệt thu hoạch.
Tên quy trình mới theo mẫu Nhóm cây · Tên quy trình, nhóm là tiền tố nguyên từ của giống. Kiểm tra nhóm và mục đích khi gắn giống trên web và Excel, bảo lưu liên kết cũ. Nhập số ngày để tính hạn từ ngày thu, xác nhận các thao tác quan trọng. Cải thiện biểu tượng, căn hàng và trang QR.

### Chăm sóc giữa các đợt thu
Cho đổi quy trình chăm sóc khi đang có vụ. Khi ghi thu hoạch tiếp tục chăm sóc, lấy quy trình hiện gắn vào giống cho mọi vụ, giữ nguyên bước đã sinh. Chỉ khóa hình thức thu khi giống còn kế hoạch hoặc vụ chưa kết thúc.

### Lịch thực tế và xác nhận chất lượng một bước
Ngày theo Việt Nam. Chặn lập, sửa, duyệt kế hoạch có ngày trồng quá khứ, kể cả Excel. Khi hoàn thành, dời đồng đều các bước chờ để bước kế tiếp mở ngày mai. Giữ ngày thu dự kiến. Quyết định duyệt thu không thu hồi. Sau từ chối được tạo đề xuất mới. Thu đúng hôm nay, chốt giá tại lô. Staff xác nhận kg đạt một lần cho toàn bộ sản lượng. Giữ xử lý biên nhận cũ.
