# Các trang demo của Ngọc

Nguồn: SWP_Group6_ProjectTracking_DB_Simplified.xlsx, CRMS dòng 157–173 và API Screen dòng 159–183.

| GET trang | Nội dung |
|---|---|
| /admin/giao-hang | Tiếp nhận, phân công, bàn giao, giao lại và chờ hoàn |
| /giao-hang | Góc nhân viên giao hàng: danh sách được phân công, bắt đầu và kết quả giao |
| /khieu-nai | Khách tạo, xem, bổ sung và rút khiếu nại |
| /admin/khieu-nai | Tiếp nhận, yêu cầu bổ sung, phương án bồi thường, thống kê và CSV |
| /danh-gia | Khách tạo, sửa và xóa đánh giá |
| /admin/danh-gia | Phản hồi và kiểm duyệt |
| /san-pham/{id} | Bổ sung đánh giá công khai, bộ lọc sao và ảnh |

Chỉ render HTML; mọi tương tác là dữ liệu mô phỏng lưu tại trình duyệt. Không triển khai các API ghi trong workbook. Chọn ảnh lưu bản xem trước tại trình duyệt, không tải lên máy chủ. Mẫu đơn được gắn mốc thời gian tương đối để luôn demo được cửa sổ 24h/7 ngày.

Workbook là nguồn phạm vi demo mới nhất: không thêm blacklist hay chặn COD khi thất bại. Quy tắc sửa đánh giá trong 7 ngày trong workbook đang là đề xuất, chỉ áp dụng cho demo. Tích hợp xác thực, kho, thanh toán và voucher thật cần spec được nhóm duyệt.
