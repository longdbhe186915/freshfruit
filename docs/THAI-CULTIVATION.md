# Quản lý cây trồng và truy xuất lô thu hoạch

## Luồng và thay đổi chính

| Người dùng | Công việc |
| --- | --- |
| Farm Owner | Quản lý cây trồng, nhà kính và quy trình. Lập và duyệt mùa vụ, xử lý sự cố, duyệt đề xuất thu hoạch và bật QR. |
| Field Staff | Ghi nhật ký từng giai đoạn, báo sự cố, đề xuất và ghi thu hoạch, bàn giao lô và xác nhận số kg đạt. |
| Khách hàng | Quét QR để xem thông tin lô, nhật ký và hình ảnh công khai. |

### Sản phẩm Nhà vườn và giống

Shop Owner tạo sản phẩm trong danh mục **Nhà vườn**. Hệ thống tự tạo giống chờ bổ sung trong cùng giao dịch. Tên, mô tả và ảnh lấy từ sản phẩm. Danh mục được khởi tạo lại khi ứng dụng khởi động nếu đã có shop. Shop không thể xóa, ẩn hoặc đổi tên danh mục này.

Farm Owner tạo quy trình **Canh tác ban đầu** và **Chăm sóc sau thu hoạch**. Trong **Giống cây**, bấm Bổ sung hoặc tải mẫu Excel. Mẫu có sẵn tối đa 300 sản phẩm đang thiếu dữ liệu. Giữ nguyên mã và tên, nhập mật độ, số ngày, hình thức thu và chọn quy trình tương ứng. Dòng để trống hình thức thu sẽ được bỏ qua. Xem trước, sửa lỗi rồi xác nhận để lưu cả tệp trong một giao dịch.

Giống thu một lần chỉ dùng quy trình ban đầu. Giống thu nhiều lần cần cả hai quy trình. Với giống đã lập vụ, không thể đổi hình thức thu và quy trình sau thu khi đã cấu hình. Có thể ngừng giống khi không còn vụ đang dùng.

Khi lập vụ, chọn trồng mới hoặc cây đang khai thác. Cây đang khai thác bắt đầu từ quy trình chăm sóc. Mỗi nhà kính có một kế hoạch riêng và có thể tạo nhiều kế hoạch cùng lúc.

### Nhật ký và sự cố

Với vụ đã duyệt, Field Staff ghi nhật ký ngay khi đến ngày của giai đoạn. Giai đoạn kế tiếp chỉ mở khi đã đến lịch và bước trước đã hoàn thành. Mỗi giai đoạn cần ít nhất một nhật ký trước khi hoàn thành.

Sự cố chưa xử lý sau 7 ngày không cập nhật được ưu tiên trong danh sách. Sự cố mới ở trạng thái Đang xử lý. Farm Owner đưa hướng xử lý. Field Staff cập nhật biện pháp và xác nhận kết quả trước khi Farm Owner duyệt thu hoạch. Nếu mất mùa, ghi lý do kết thúc vụ để giải phóng nhà kính và giữ lịch sử các lô đã thu. Hủy kế hoạch trước ngày trồng không cần lý do.

### Thu hoạch và truy xuất

Field Staff ghi thu hoạch sau khi Farm Owner duyệt đề xuất. Sản phẩm được xác định theo giống. Trước khi gửi đề xuất, phải hoàn thành từng giai đoạn. Hệ thống kiểm tra lại khi duyệt và khi ghi thu hoạch.

Hình thức thu lấy từ giống. Farm Owner duyệt đề xuất và quyết định đợt cuối với giống thu nhiều lần. Field Staff ghi ngày thu hoạch, hạn dùng, sản lượng và ảnh. Hạn phải sau ngày thu và chưa hết hạn.

- **Thu một lần hoặc thu lần cuối** kết thúc vụ và trả nhà kính khi ghi thu hoạch.
- **Tiếp tục chăm sóc** giữ nhà kính và lập lại từng bước theo quy trình chăm sóc. Các bước mới có mã riêng và gắn với đợt thu tương ứng. Nhật ký mới không xuất hiện trên QR của lô đã thu trước đó.

Farm Owner mở Lô thu hoạch và chốt giá xuất theo đồng/kg một lần trước khi bàn giao. Kho dùng giá này làm giá nhập.

Mỗi lô chỉ bàn giao một lần. Field Staff xác nhận số kg đạt và ghi lý do nếu có hàng bị loại. Nếu loại toàn bộ thì nhập 0 kg đạt.

Farm Owner xem trước lô đạt kiểm tra, còn hạn và có số kg đạt lớn hơn 0. Kiểm tra nội dung và ảnh trước khi bật QR. Dùng địa chỉ website mà điện thoại truy cập được khi in tem. Phiếu truy xuất không thay thế chứng nhận VietGAP.

### Tìm kiếm

Dùng từ khóa và bộ lọc trên từng danh sách. Màn Mùa vụ lọc theo ngày bắt đầu, màn Nhật ký theo ngày ghi gần nhất. Bộ lọc được lưu trên URL. Chọn **Xóa bộ lọc** để trở về danh sách ban đầu.

## Cách thử nhanh trên ứng dụng

1. Shop Owner tạo sản phẩm Nhà vườn. Farm Owner tạo quy trình, bổ sung giống từ Excel, tạo nhà kính, lập và duyệt vụ.
2. Staff ghi nhật ký, hoàn thành từng giai đoạn khi đến lịch và đề xuất thu hoạch.
3. Farm Owner duyệt. Staff ghi thu 100 kg và hạn dùng. Farm Owner chốt giá xuất. Staff bàn giao 100 kg, xác nhận 95 kg đạt và ghi lý do loại 5 kg.
4. Farm Owner mở **Lô thu hoạch**, chọn **Xem trước**, **Bật QR** rồi **Xem và in QR**. Mở trang khách trong cửa sổ riêng tư để đối chiếu mã lô, nhật ký và ảnh.

Xem thêm [API canh tác](api/canh-tac.md) và [đặc tả nghiệp vụ](../.sdd/specs/feat-canh-tac-vong-doi/SPEC.md).
