# Hoàn tiền thủ công — phạm vi demo SWP

Kiểm tra tích hợp FreshFruit Pay (15/12/2026): 28 test thanh toán/hoàn tiền qua, gồm 10 test DB rollback. Test mới gọi ThanhToanService.taoLink/giaLap thực, kiểm hoàn đủ sau hủy và hoàn một phần theo khiếu nại; chữ ký sai, payload thiếu/sai kiểu, thất bại, ngoại lệ, thiếu tiền/cờ paid và hoàn trùng bị chặn. Maven verify loại nhóm DB qua 274 test. Chưa thử trực quan trình duyệt hoặc chạy lại toàn bộ nhóm DB khác.

Người dùng chấp thuận cách triển khai đơn giản và giao quyền chốt chi tiết. Không thực hiện chuyển tiền thật qua API. Mỗi đơn tối đa một phiếu hoàn tiền; không hỗ trợ hoàn nhiều đợt. Phải có tiền thực thu, số hoàn > 0 và <= tiền thực thu sau giảm giá. COD thất bại/chưa thu không hoàn. Online chỉ tính giao dịch success không có exception_code: dữ liệu cũ có signature_valid=1, hoặc giao dịch FreshFruit Pay mô phỏng có gateway_code=vnpay, signature_valid IS NULL, payload.gia_lap là boolean true và payload.ket_qua=thanh_cong do ThanhToanService ghi. Không ghi giả chữ ký hợp lệ cho cổng mô phỏng; signature_valid=0 vẫn bị chặn. COD lấy cod_collected từ lần giao success. Không dùng số tiền client khai làm nguồn thu; đơn online vẫn phải paid và đủ tổng tiền mới được hoàn. Giao dịch late_payment/paid_after_cancel thuộc xử lý ngoại lệ riêng, không tự đưa vào hoàn tiền demo này.

Hai bảng bổ sung: shipment_returns (một biên bản/vận đơn, người nhận, thời gian, lý do, JSON từng dòng lô/SKU/số xuất/thực nhận/đạt/hỏng/thiếu, phiếu return_in nếu có) và order_refunds (một phiếu/đơn, khiếu nại tùy chọn, tiền/lý do, approved/completed, người/thời gian duyệt và xác nhận, bằng chứng HTTPS hoặc ảnh upload). Migration thủ công, backup trước, không sửa bảng cũ.

Nhận hoàn: kho/chủ shop xác nhận toàn bộ dòng đã issue; thực nhận = đạt + hỏng, thiếu = xuất - thực nhận. Mỗi cặp lô/SKU đúng một dòng, không vượt xuất; lô hết hạn/locked không nhập lại hàng đạt, depleted được phục hồi nếu còn hạn. Chỉ hàng đạt tạo dòng return_in; tổng đạt 0 vẫn lưu biên bản, không tạo phiếu rỗng. Mọi thao tác cùng transaction, shipment khóa trước; xác nhận trùng không tăng tồn. Không tự sửa trạng thái đơn nếu DB/hợp đồng chưa hỗ trợ; trạng thái returned của vận đơn là căn cứ đã nhận hoàn.

Hoàn tiền: chỉ chủ shop. Đơn hủy/từ chối hoặc vận đơn returned được hoàn đủ tiền thực thu của đơn. Đơn delivered/completed chỉ hoàn khi có khiếu nại submitted/reviewing/awaiting_customer/compensating hợp lệ; tối đa tiền thực trả của các dòng khiếu nại (không hoàn phí giao hàng cho khiếu nại một phần). Duyệt phiếu và chuyển khiếu nại sang compensating trong transaction. Hoàn tiền chỉ được ghi completed sau khi chủ shop nhập mã chuyển khoản và bằng chứng; khiếu nại tương ứng chuyển resolved với dấu xác nhận/bằng chứng. Tiền và lịch sử COD không sửa, hoàn toàn bộ mới chuyển payment_status_code=refunded_outside, hoàn một phần giữ paid. Đơn đã có bồi thường/hoàn tiền trước đó không tạo thêm phiếu. Không tự hoàn điểm thưởng; phần này ghi rõ ngoài phạm vi demo.

API dự kiến:
- GET /api/quan-tri/van-don/{id}/hang-hoan; POST /api/quan-tri/van-don/{id}/nhan-hoan — SHOP_OWNER/STAFF/WAREHOUSE_STAFF, CSRF cho POST.
- GET /api/quan-tri/hoan-tien; GET /api/quan-tri/hoan-tien/du-dieu-kien; POST /api/quan-tri/hoan-tien {don_id,khieu_nai_id?,so_tien?,ly_do}; POST /api/quan-tri/hoan-tien/{id}/xac-nhan {ma_giao_dich,bang_chung}; POST /api/quan-tri/hoan-tien/anh — chỉ SHOP_OWNER, CSRF cho ghi.
- GET /api/don-hang/{id}/hoan-tien — chỉ khách sở hữu đơn, sai người 404.

400 đầu vào sai, 403 sai vai, 404 không tồn tại/không sở hữu, 409 sai trạng thái/đã xử lý. Khóa đơn trước khi duyệt/xác nhận; unique order_id và unique shipment_id bảo vệ trùng. Tests dùng fixture rollback; không nhập dữ liệu demo mới hay chuyển khoản thật.

Giao diện: kho hoặc chủ shop vào Giao hàng, lọc Chờ hoàn kho, bấm Kho nhận hàng hoàn; nhập đủ dòng thực nhận/đạt và ghi chú. Biên bản hỏng/thiếu đọc lại trong chi tiết vận đơn, người giao nhận thông báo có đường dẫn chi tiết. Chủ shop vào menu Hoàn tiền, chọn đơn/khiếu nại đủ điều kiện và duyệt; sau khi chuyển khoản bên ngoài, nhập mã và link HTTPS hoặc tải ảnh để xác nhận. Khách xem số tiền/trạng thái trong chi tiết đơn.

Trên DB khác, chạy migration trước ứng dụng mới (DB Railway dùng chung đã chạy, không cần chạy lại):
```powershell
mvn -DskipTests compile dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile=target/db-migration-classpath.txt
$refundClasspath = 'target/classes;' + (Get-Content -Raw target/db-migration-classpath.txt).Trim()
java --class-path $refundClasspath tools/db/UpdateRefunds.java --apply railway C:\Backups\freshfruit-refunds-v1
```
Thư mục backup phải mới và nằm ngoài repo. Tool lưu snapshot các bảng đơn/vận đơn/khiếu nại/sổ kho trước CREATE TABLE IF NOT EXISTS. DDL tự commit; không có DROP/DELETE. Không đưa backup/bằng chứng thật vào Git.

Hợp đồng mới được người dùng giao triển khai: `KhoService.nhanHoan(orderId, lines, reason, email)` ghi phiếu return_in cho dòng đạt cùng transaction của ReturnToStockService; `DonHangService.markReturned(orderId, reason, email)` chuyển delivering -> delivery_failed qua cách đổi trạng thái có điều kiện đang có. Không thay hợp đồng/spec khóa trước đó; tài liệu này là phần mở rộng cho luồng demo được chấp thuận trong phiên.

Kết quả kiểm tra: Maven verify 208 test qua; sau đó lọc chặt các dòng khiếu nại đúng đơn và chạy lại 11 test HoanTien (gồm 2 unit mới) qua. Node 20 test qua; git diff --check qua. DB kiểm nhận đủ/thiếu/hỏng, không cộng tồn hai lần, lô khóa bị chặn, COD chưa thu và online thiếu chữ ký bị chặn, hoàn vượt tiền hàng bị chặn, xác nhận trùng bị chặn, COD giữ nguyên và hoàn một phần vẫn paid; rollback khi đổi trạng thái đơn thất bại và khi gửi thông báo hoàn tiền lỗi. HTTP thật kiểm chủ shop 200/staff và khách 403, tiền âm 400. Chưa kiểm trực quan mobile. Luồng khiếu nại khách đã nối DB tại `/khieu-nai`, chủ shop xử lý tại `/shop-owner/khieu-nai`; tạo, bổ sung, rút và lịch sử bồi thường dùng cùng dữ liệu thật. Xem [NGOC-COMPLAINTS.md](NGOC-COMPLAINTS.md).
