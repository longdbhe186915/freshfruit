# Quản lý cây trồng và truy xuất lô thu hoạch

## Luồng và thay đổi chính

| Người dùng | Công việc |
| --- | --- |
| Farm Owner | Quản lý cây trồng, nhà kính và quy trình. Lập và duyệt mùa vụ, xử lý sự cố, duyệt đề xuất thu hoạch và bật QR. |
| Field Staff | Ghi nhật ký từng giai đoạn, báo sự cố, đề xuất và ghi thu hoạch, bàn giao lô và xác nhận số kg đạt. |
| Khách hàng | Quét QR để xem thông tin lô, nhật ký và hình ảnh công khai. |

### Cây trồng và mùa vụ

Trong **Quản lý cây trồng**, mở **Loại cây** để khai báo hạn dùng mặc định. Nhấn số giống để xem các giống thuộc loại đó. Nhấn tên loại để xem các giống tương ứng hoặc chọn **Thêm giống** ngay trên dòng loại cây. Hạn dùng của lô được tính bằng ngày thu hoạch cộng số ngày đã khai báo cho loại cây.

- **Ngừng** giữ lịch sử. Ngừng giống khi không còn kế hoạch, vụ đang diễn ra hoặc nhà kính đang sử dụng giống. Khi tất cả giống đã ngừng, có thể ngừng loại cây. Kích hoạt lại loại trước khi kích hoạt giống.
- **Xóa** theo từng mục. Xóa giống chưa lập vụ kèm sản phẩm nháp nguyên gốc chưa dùng. Nếu sản phẩm đã được chỉnh sửa hoặc liên kết với dữ liệu khác, hãy ngừng giống. Xóa riêng quy trình chưa dùng. Chỉ xóa loại cây khi không còn giống, quy trình và sản phẩm liên kết.

Khi thêm giống, hệ thống gợi ý tên theo loại cây và tự chọn quy trình nếu chỉ có một quy trình phù hợp. Tên giống phải bắt đầu bằng tên loại, ví dụ Cam sành thuộc loại Cam. Áp dụng cả khi nhập Excel. Lưu giống sẽ tạo sản phẩm nháp trong danh mục ẩn **Chờ phân loại**. Khi giống đã có mùa vụ, tên và loại cây được giữ nguyên.

Mỗi kế hoạch sử dụng toàn bộ nhà kính. Số cây bằng diện tích nhân mật độ, làm tròn xuống. Khi chọn nhiều nhà kính, hệ thống tạo một kế hoạch cho từng nhà và chỉ lưu khi tất cả đều hợp lệ.

### Nhập loại cây và giống cùng lúc

Chọn **Tải mẫu Excel** ở một trong hai tab. Điền sheet `cay-trong` với tối đa 300 dòng, dung lượng tệp tối đa 2 MB.

| Loại cây | Hạn dùng (ngày) | Tên giống | Mật độ cây/m² | Số ngày sinh trưởng | Mô tả | Quy trình |
| --- | --- | --- | --- | --- | --- | --- |
| Dưa lưới | 7 | Dưa lưới Nhật | 2 | 75 | Ruột cam | |
| Dưa lưới | | Dưa lưới Hàn | 2 | 70 | Vỏ xanh | |
| Bưởi | 30 | | | | | |

Dùng lại tên loại ở mỗi dòng và điền hạn dùng khi khai báo lần đầu. Nếu chỉ thêm loại mới, điền hai cột đầu. Với giống mới, điền đủ bốn cột từ tên giống đến mô tả. Có thể để trống quy trình, chọn từ danh sách hoặc nhập đúng tên quy trình cùng loại.

Chọn **Nhập loại và giống** rồi **Xem trước**. Nếu có lỗi, chọn **Tải lỗi**, sửa các dòng được báo rồi tải lại tệp. Chỉ khi xác nhận thành công, hệ thống mới lưu toàn bộ dữ liệu và tạo một sản phẩm nháp cho mỗi giống. Nhà kính, quy trình và mùa vụ vẫn dùng mẫu riêng.

### Nhật ký và sự cố

Với vụ đã duyệt, Field Staff ghi nhật ký ngay khi đến ngày của giai đoạn. Giai đoạn kế tiếp chỉ mở khi đã đến lịch và bước trước đã hoàn thành. Mỗi giai đoạn cần ít nhất một nhật ký trước khi hoàn thành.

Sự cố chưa xử lý sau 7 ngày không cập nhật được ưu tiên trong danh sách. Sự cố mới ở trạng thái Đang xử lý. Farm Owner đưa hướng xử lý. Field Staff cập nhật biện pháp và xác nhận kết quả trước khi Farm Owner duyệt thu hoạch. Nếu mất mùa, ghi lý do kết thúc vụ để giải phóng nhà kính và giữ lịch sử các lô đã thu. Hủy kế hoạch trước ngày trồng không cần lý do.

### Thu hoạch và truy xuất

Field Staff ghi thu hoạch sau khi Farm Owner duyệt đề xuất. Sản phẩm được xác định theo giống. Trước khi gửi đề xuất, phải hoàn thành từng giai đoạn. Hệ thống kiểm tra lại khi duyệt và khi ghi thu hoạch.

Chọn cách thu hoạch theo kế hoạch của vụ ở đề xuất đầu tiên.

- **Thu một lần** dùng khi thu hết sản phẩm của vụ. Sau khi ghi thu hoạch, hệ thống kết thúc vụ và giải phóng nhà kính.
- **Thu nhiều lần** dùng khi dự kiến còn thu thêm. Chọn **Thu tiếp** để chuyển vụ về chăm sóc. Sau khi lưu, hệ thống mở **Chăm sóc sau thu hoạch đợt N**. Trong chi tiết mùa vụ, ghi nhật ký và ảnh, rồi chọn **Hoàn thành chăm sóc**. Khi đó mới có thể đề xuất đợt thu tiếp theo. Mỗi đợt có lô và QR riêng. Nhật ký mới chỉ hiển thị trên các lô thu sau lần chăm sóc đó. Chọn **Thu lần cuối** khi thực sự kết thúc vụ và giải phóng nhà kính.

Hạn dùng trên lô lấy ngày thu cộng số ngày của loại cây tại thời điểm ghi thu hoạch. Thay đổi hạn dùng mặc định về sau không thay đổi các lô đã ghi.

Mỗi lô chỉ bàn giao một lần. Field Staff xác nhận số kg đạt và ghi lý do nếu có hàng bị loại. Nếu loại toàn bộ thì nhập 0 kg đạt.

Farm Owner xem trước lô đạt kiểm tra, còn hạn và có số kg đạt lớn hơn 0. Kiểm tra nội dung và ảnh trước khi bật QR. Dùng địa chỉ website mà điện thoại truy cập được khi in tem. Phiếu truy xuất không thay thế chứng nhận VietGAP.

### Tìm kiếm

Dùng từ khóa và bộ lọc trên từng danh sách. Màn Mùa vụ lọc theo ngày bắt đầu, màn Nhật ký theo ngày ghi gần nhất. Bộ lọc được lưu trên URL. Chọn **Xóa bộ lọc** để trở về danh sách ban đầu.

## Cách thử nhanh trên ứng dụng

1. Farm Owner tạo nhà kính, loại cây, quy trình và giống. Lập vụ có ngày trồng hôm nay và duyệt.
2. Field Staff mở vụ, ghi nhật ký kèm ảnh và hoàn thành từng giai đoạn. Gửi đề xuất thu hoạch.
3. Farm Owner duyệt đề xuất. Field Staff ghi thu 100 kg, bàn giao 100 kg, xác nhận 95 kg đạt và ghi lý do loại 5 kg.
4. Farm Owner mở **Lô thu hoạch**, chọn **Xem trước**, **Bật QR** rồi **Xem và in QR**. Mở trang khách trong cửa sổ riêng tư để đối chiếu mã lô, nhật ký và ảnh.

Xem thêm [API canh tác](api/canh-tac.md) và [đặc tả nghiệp vụ](../.sdd/specs/feat-canh-tac-vong-doi/SPEC.md).
