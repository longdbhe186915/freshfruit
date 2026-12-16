# Canh tác theo ZIP (4)

Farm Owner quản lý nhà kính, giống, quy trình, mùa vụ, sự cố, duyệt đề xuất, xem hồ sơ và quản lý QR lô. Field Staff theo dõi mùa vụ, ghi nhật ký, sự cố, đề xuất, thu hoạch và bàn giao. Chỉ Delivery Staff truy cập giao hàng.

Dữ liệu lấy từ MySQL qua API, theo cửa hàng và tài khoản đăng nhập. Không dùng localStorage làm dữ liệu nghiệp vụ. Kiểm tra truy cập chéo, CSRF, trạng thái và đầu vào khi ghi.

## Tiến độ theo giai đoạn
Dùng nhật ký có giai đoạn mới nhất từ ngày trồng theo giờ Việt Nam. So sánh với lịch quy trình, không suy đoán giai đoạn thực tế. Từ ba ngày chưa cập nhật thì cảnh báo thay cho kết luận nhanh hoặc chậm. Chặn duyệt thu hoạch khi còn sự cố chưa giải quyết.

Mô tả giống và thông số lập vụ. Khai báo nguồn khi tạo mùa vụ. Chọn nhiều nhà kính, mỗi nhà một vụ riêng. Ghi và duyệt nhiều vụ theo giao dịch nguyên tử.

## Từ canh tác đến kho
Quy trình nhập theo từng giai đoạn, có thể sao chép. Nhật ký chọn việc đã làm, sự cố chọn mức độ. Chỉ nhập sản lượng khi thu hoạch thực tế. Nhà kính phân biệt bằng màu và chữ. Không phân công, không dashboard.

Field Staff bàn giao và xác nhận kg đạt. Farm Owner quản lý công khai QR. Khách xem từ giống đến bàn giao, không xem thông tin nhân viên, ghi chú nội bộ hay ảnh chưa duyệt.

Nhà kính đang có mùa vụ không thể ngừng hoặc bảo trì. Mùa vụ dùng toàn bộ nhà kính. Quy trình đã gắn mùa vụ chỉ đọc để giữ lịch sử. Màn mùa vụ hiển thị tiến độ và thư viện ảnh trong chi tiết.

Khai báo mật độ cây/m² ở giống. Tự tính số cây nguyên theo diện tích toàn nhà kính, từ chối nếu không đủ một cây. Chọn quy trình mặc định của giống trong nhóm cùng loại cây.

Tạm gác chứng nhận. Chỉ ảnh canh tác và thu hoạch được chủ vườn chọn mới xuất hiện trong phiếu. Dữ liệu giao nhận chỉ hiển thị theo lô xuất cho tài khoản mua hàng.

Quy tắc chi tiết theo [vòng đời canh tác](../feat-canh-tac-vong-doi/SPEC.md).
