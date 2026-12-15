# Canh tác theo ZIP (4)

Farm Owner quản lý nhà kính, giống, quy trình, mùa vụ, sự cố, duyệt đề xuất, xem hồ sơ và quản lý QR lô. Field Staff theo dõi mùa vụ, ghi nhật ký, tình trạng, sự cố, đề xuất, thu hoạch và bàn giao. Chỉ Delivery Staff truy cập giao hàng.

Dữ liệu lấy từ MySQL qua API, theo cửa hàng và tài khoản đăng nhập. Không dùng localStorage làm dữ liệu nghiệp vụ. Kiểm tra truy cập chéo, CSRF, trạng thái và đầu vào khi ghi.

## Tiến độ theo giai đoạn
Dùng nhật ký có giai đoạn mới nhất từ ngày trồng theo giờ Việt Nam. So sánh với lịch quy trình, không suy đoán giai đoạn thực tế. Từ ba ngày chưa cập nhật thì cảnh báo thay cho kết luận nhanh hoặc chậm. Chặn duyệt thu hoạch khi còn sự cố chưa giải quyết.

Chọn vị, màu, kết cấu, ánh sáng, tưới và nhiệt độ để soạn hai đoạn có thể sửa trước khi lưu. Chọn nhiều nhà kính, cùng giống, quy trình và lịch, từng nhà có diện tích và số cây riêng. Mỗi nhà một kế hoạch. Lưu tất cả hoặc không lưu.

## Từ canh tác đến kho
Quy trình nhập theo từng giai đoạn, có thể sao chép. Nhật ký chọn việc đã làm, sự cố chọn mức độ. Chỉ nhập sản lượng khi thu hoạch thực tế. Nhà kính phân biệt bằng màu và chữ. Không phân công, không dashboard.

Field Staff bàn giao và xác nhận kg đạt. Farm Owner quản lý công khai QR. Khách xem từ giống đến bàn giao, không xem thông tin nhân viên, ghi chú nội bộ hay ảnh.
