# Bộ dữ liệu xem tính năng FreshFruit

Nhập ngày 14/12/2026 vào DB đang được cấu hình cho ứng dụng. Dữ liệu mới có tiền tố `DEMO`, mã chứng từ `DEMO261214`. Đây là dữ liệu minh họa, gồm cả doanh thu, bằng chứng và thanh toán giả lập; không dùng để báo cáo kinh doanh thật.

Đã nhập thành công **1.084 bản ghi mới trên 40 bảng**, tính cả phiếu và lịch sử do service/trigger tạo. Catalog 35 sản phẩm/SKU có sẵn được giữ và bổ sung tồn kho.

| Nhóm dữ liệu | Số lượng mới |
|---|---:|
| Đơn hàng / dòng đơn / lịch sử trạng thái | 43 / 83 / 192 |
| Vận đơn / lần giao | 28 / 24 |
| Lô / phiếu kho / dòng phiếu kho | 38 / 113 / 187 |
| Phiếu mua / dòng phiếu mua | 37 / 37 |
| Voucher / lượt lưu / combo / chiến dịch | 9 / 45 / 4 / 3 |
| Khiếu nại / sự kiện xử lý | 8 / 16 |
| Đánh giá gốc / phản hồi shop | 10 / 4 |
| Khách mới / địa chỉ / giỏ | 10 / 11 / 10 |
| Nhà kính / mùa vụ / nhật ký và sự cố | 6 / 6 / 20 |

Kiểm tra sau nhập: không có tồn âm; snapshot tiền hàng hợp lệ; đăng nhập 5 tài khoản và 14 lượt gọi endpoint dữ liệu trả HTTP 200. `khach@freshfruit.test` đọc được 17 đơn; chủ shop đọc 43 đơn, 28 vận đơn; giao hàng đọc 6 vận đơn còn thao tác. Chạy lại hai đợt importer bỏ qua do đã có marker.

## Xem bằng tài khoản nào

Mật khẩu các tài khoản demo bên dưới: `FreshFruit@123`.

| Tài khoản | Dữ liệu để xem/thao tác |
|---|---|
| `khach@freshfruit.test` | Đơn hàng nhiều trạng thái, địa chỉ, voucher đã lưu, điểm thưởng, đơn combo, đơn dùng voucher/điểm và hoàn điểm khi hủy |
| `shopowner@freshfruit.test` | Danh mục/sản phẩm, duyệt hoặc từ chối đơn, tồn kho, voucher, combo, chiến dịch |
| `staff@freshfruit.test` | Phiếu mua chờ kiểm chất lượng, lô hàng, đóng gói, đơn chờ xuất, phân công giao hàng |
| `giaohang@freshfruit.test` | Vận đơn được phân công, đang giao và thất bại để giao lại |
| `admin@freshfruit.test` | Quản lý tài khoản, gồm 10 khách hàng mẫu mới |
| `demo1@freshfruit.test` đến `demo10@freshfruit.test` | Địa chỉ, giỏ có hàng và combo, voucher, điểm, lịch sử mua khác nhau |
| `farmowner@freshfruit.test`, `fieldstaff@freshfruit.test` | Đã có dữ liệu trang trại liên kết trong DB; màn hình nào chưa nối API sẽ chưa hiển thị |

## Các tình huống

- 35 SKU sẵn có được bổ sung nguồn mua, kiểm chất lượng, lô có giá vốn, phiếu đóng gói và tồn khả dụng; thêm một lô tồn thấp/gần hết hạn và một phiếu mua chưa kiểm.
- Đơn COD chờ duyệt, đã duyệt, đang nhặt, đã xuất, đang giao, giao thành công, hoàn tất, hủy, từ chối. Trường hợp thất bại giữ đơn ở `delivering` và vận đơn `failed`, đúng luồng giao lại của service hiện tại.
- Hai đơn online chỉ là fixture `pending_payment` với giao dịch `created` hoặc `failed`. Không gửi yêu cầu cổng thanh toán; chức năng đặt online hiện chưa được ứng dụng mở.
- 8 voucher công khai ở các trạng thái hoạt động/sắp mở/tạm dừng/kết thúc; 4 combo; 3 chiến dịch; kho voucher và sổ điểm của khách.
- Bổ sung 3 đơn: combo + voucher giảm 20.000đ + dùng 5 điểm; SKU dùng 5 điểm rồi hủy và hoàn điểm; combo không giảm giá.
- Nhà kính, giống, quy trình 3 giai đoạn; mùa vụ planned/approved/growing/harvesting/completed/cancelled; nhật ký, sự cố và xử lý; đề xuất, thu hoạch, bàn giao chờ nhận/đã nhận.
- Khiếu nại ở cả 7 trạng thái, hoàn tiền minh họa và bồi thường voucher riêng; đánh giá gốc, phản hồi shop, một đánh giá ẩn có lý do.

## Giới hạn hiển thị

Màn khiếu nại và đánh giá đang dùng `localStorage` (`static/js/demo/khieu-nai-danh-gia.js`), chưa gọi DB. Nhập dữ liệu DB không làm các màn này có dữ liệu tự động. Một số luồng trang trại và thanh toán online cũng chưa có đầy đủ backend/UI. Bộ dữ liệu không thay thế phần triển khai chức năng còn thiếu.

Ảnh bằng chứng dùng ảnh giỏ trái cây sẵn có, kèm ghi chú DEMO; không phải ảnh giao hàng/khiếu nại thực tế. Lịch sử trạng thái do trigger tự ghi; tồn và điểm được tính qua sổ. Ngày tương đối lấy theo ngày chạy importer.

## Chạy lại trên DB khác

Chạy từ thư mục dự án đã có cấu hình kết nối DB riêng hợp lệ, Java 25 và Maven:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\demo\Import-Demo.ps1
```

Importer dùng cấu hình kết nối ứng dụng qua Spring; không có mật khẩu DB trong script. Cần có catalog ít nhất 10 SKU đang bán và các tài khoản actor demo hiện có. Mỗi đợt chạy trong một transaction, lỗi thì rollback đợt đó. Hai marker `demo_dataset_20261214_v1` và `demo_dataset_20261214_v1_promotions` trong `app_settings` ngăn import trùng; chạy lại sau khi hoàn thành sẽ bỏ qua. Không thay đổi schema, xóa dữ liệu hay tắt trigger. DB dùng chung chỉ cần nhập một lần.
