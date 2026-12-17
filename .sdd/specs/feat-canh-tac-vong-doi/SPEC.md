# Vòng đời canh tác và truy xuất theo lô
Status: Approved by user for implementation | Màn Farm Owner, Field Staff, khách xem QR

## Bối cảnh
Một vụ thuộc một nhà kính. Thao tác nhiều vụ giúp giảm nhập liệu nhưng giữ riêng lịch sử và ảnh. Không thay schema.

## Tiêu chí nghiệm thu
1. Máy chủ cấp mã nhà kính duy nhất khi tạo. Sửa không đổi mã. Khi đang chiếm dụng, chặn đổi diện tích, bảo trì và ngừng hoạt động. Hiển thị cây, lịch, liên kết vụ, cảnh báo tên trùng và kế hoạch giao nhau.
2. Giống chỉ mô tả giống và thông số lập kế hoạch. Không hỏi nguồn hay ngày nhận tại đây. Vụ mới yêu cầu nhà cung cấp và nơi sản xuất, mã lô tùy chọn, không tự lấy nguồn vụ cũ. Giữ nguồn lịch sử.
3. Chỉ quy trình cùng loại cây, giai đoạn có thứ tự và số ngày dương. Tổng ngày gợi ý ngày thu, cảnh báo chênh lệch sinh trưởng. Xem nơi dùng. Chặn sửa/xóa bản đã dùng.
4. Tạo và duyệt nhiều vụ nguyên tử. Vụ chưa bắt đầu không ghi nhật ký. Hủy kế hoạch hoặc kết thúc mất mùa có lý do, người ghi, thời gian và ảnh nếu có. Dùng cancelled, giải phóng nhà, chặn đề xuất cũ, bảo toàn lô đã thu và nhật ký.
5. Theo từng kỳ của giai đoạn, hiển thị việc chủ vườn khai báo, hướng dẫn và lịch sử thực hiện. Không tự suy ra đã hoàn thành từ ngày tháng. Ghi nhiều vụ cùng quy trình và kỳ, tách ảnh theo vụ. Chọn bón phân cần ghi vật tư và liều thực tế. Cho ghi tỉa lá. Không bịa định mức.
6. Theo dõi lần cập nhật sự cố gần nhất, cảnh báo quá hạn, không tự giải quyết. Chủ vườn đưa hướng xử lý hoặc kết thúc vụ mất mùa, Field Staff ghi kết quả và xác nhận đã xử lý. Không ghi nhận sự cố chưa khắc phục là đã chữa.
7. Một đề xuất chờ mỗi vụ. Hiện giai đoạn, nhật ký, ảnh và sự cố khi duyệt. Từ chối cần lý do. Kiểm tra lại sự cố khi thu.
8. Đề xuất đã duyệt chỉ dùng một lần, sản phẩm đúng loại cây, kg dương, hạn dùng hợp lệ. Phân biệt từng đợt và đợt cuối. Mỗi đợt một lô.
9. Một lần bàn giao duy nhất mỗi lô. Field Staff xác nhận một lần, 0 ≤ đạt ≤ giao. Tính kg loại, 0 kg không tăng tồn và không bật QR. Không ghi đè biên nhận cũ.
10. Chủ vườn duyệt ảnh, xem trước, kiểm tra kg đạt, hạn và trạng thái lô trước khi bật mã ổn định. Cảnh báo thiếu ảnh theo giai đoạn.
11. QR chỉ công khai nguồn vụ, việc và ảnh được phép đến mốc của lô. Phân biệt lịch dự kiến với thực tế. Lô bị khóa, hết hạn chỉ trả thông báo khi đã công khai. Không lộ ghi chú nội bộ hay đơn của người khác.

## API và dữ liệu
Xem docs/api/canh-tac.md. Mỗi lệnh ghi một transaction. Khóa crop_cycles theo thứ tự id, greenhouses khi duyệt, harvests và lots trước khi ghi handovers. Dùng farm_records, procedure_stages, harvest_proposals, app_settings hiện có. Lỗi đầu vào 400, sai quyền 403, không tồn tại 404, xung đột 409.
## Tích hợp và biên
Giữ cách ghi lots.accepted_kg của kho. Không tự tạo phiếu nhập trùng. Test gửi đồng thời, rollback khi một vụ sai, lô cũ nhiều biên nhận, mất mùa sau thu một phần, sự cố sau duyệt, QR đợt trước và truy cập chéo.
## Ngoài phạm vi
Chứng nhận, phân công, dashboard, sửa schema, xóa lịch sử và tự cấp quyền điều chỉnh kho.
## Quyết định
Sau 7 ngày không cập nhật cảnh báo chủ vườn. Chủ vườn xác nhận xử lý kèm lý do hoặc kết thúc mất mùa.

## 17/12 – Liên kết sản phẩm và lịch thực tế
Farm Owner tạo loại và giống. Form và Excel tạo đồng thời một sản phẩm nháp cho mỗi giống trong danh mục ẩn Chờ phân loại. Giữ nguyên chức năng và quyền hiện có của shop, kho và phiếu mua. Mỗi vụ có lịch riêng theo quy trình, chỉ một bước đang mở. Staff ghi nhiều nhật ký theo bước, hoàn thành sau khi ghi nhật ký. QR giữ nội dung và quyền ảnh cũ. Nhập Excel cho nhà kính, quy trình, giống và mùa vụ có mẫu, xem trước, kiểm tra lại và lưu nguyên lô.
Chủ vườn khai báo loại và hạn dùng trong tab Loại cây, có thể thêm giống ngay trên từng dòng. Không thay đổi sản phẩm đã có.

Quản lý cây trồng có hai tab Loại cây và Giống cây. Farm Owner tạo, sửa, lọc, nhập Excel loại cây và xem giống theo loại. Chỉ xóa loại khi không còn giống, quy trình và sản phẩm. Có thể ngừng khi mọi giống đã ngừng. Giữ riêng loại mặc định của shop. Không sửa schema.

Mẫu cây trồng dùng chung cho hai tab. Mỗi dòng ghi loại và giống, hoặc chỉ khai báo loại mới. Tên được chuẩn hóa khoảng trắng và so sánh không phân biệt hoa thường. Dùng lại loại đang hoạt động, chặn xung đột hạn dùng, không ghi đè. Xem trước, tải lỗi rồi xác nhận tạo loại, giống và sản phẩm nháp nguyên lô.

Chỉ ngừng giống khi không có kế hoạch, vụ chưa kết thúc hoặc nhà kính đang sử dụng. Không tạo loại ngay trong form giống và quy trình. Giai đoạn đánh số tự động, người dùng nhập hướng dẫn tự do.

Tên giống bắt đầu bằng tên loại trên form và Excel. Xóa từng giống chưa từng lập vụ kèm sản phẩm nháp nguyên gốc chưa dùng, không tự xóa quy trình. Chỉ đề xuất, duyệt và ghi thu hoạch khi không còn giai đoạn chờ hoặc đang thực hiện. Bỏ qua cần có lý do.

Sự cố mới ở trạng thái handling. Farm Owner chỉ hướng dẫn hoặc kết thúc mất mùa. Field Staff báo tiến độ và xác nhận kết quả. Thu hoạch tính hạn theo ngày thu và số ngày của loại cây thuộc giống trong vụ.

Chọn cách thu ở đề xuất đầu tiên. Thu một lần kết thúc vụ ngay sau khi ghi nhận. Thu nhiều lần giữ nhà kính đến khi người ghi chọn thu lần cuối. Các đợt độc lập về đề xuất, lô, ngày thu và QR. Giữ nguyên bàn giao kg.

Mỗi lần thu tiếp mở một giai đoạn chăm sóc trong vụ, tham chiếu đợt thu thay vì bước quy trình. Staff ghi nhật ký, hoàn thành sau khi ghi nhật ký trước đề xuất tiếp. Không mở khi kết thúc vụ. QR chỉ lấy nhật ký trước đợt thu tương ứng.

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
