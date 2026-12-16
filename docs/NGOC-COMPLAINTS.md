# Khiếu nại thật — khách hàng và chủ shop

Phạm vi người dùng chấp thuận: nối tạo/xem khiếu nại vào DB, giữ giao diện xanh và dùng lại hoàn tiền. Không đổi schema, không thay dữ liệu demo cũ. Ba bảng complaints/complaint_items/complaint_events cùng transaction; chỉ thêm lịch sử, không sửa/xóa event.

API khách (chỉ CUSTOMER, CSRF cho POST):
- GET /api/khieu-nai: danh sách của tài khoản hiện tại.
- GET /api/khieu-nai/du-dieu-kien: đơn/dòng còn đủ điều kiện, lý do và hạn khiếu nại theo DB.
- GET /api/khieu-nai/{id}: chi tiết, dòng hàng, ảnh, lịch sử, kết quả xử lý; sai chủ trả 404.
- POST /api/khieu-nai {don_id,ly_do,mo_ta,dong:[{dong_don_id,so_luong}],anh:[]}: mô tả 1–2000 ký tự, mỗi dòng xuất hiện một lần, số lượng nguyên >0 và <= đã mua. Không nhận tên sản phẩm/giá/số tiền hoàn từ client. Lý do lấy lookup_values, damaged/spoiled cần ảnh.
- POST /api/khieu-nai/anh (multipart file): tối đa 5 MB/ảnh, JPG/PNG/WEBP có header phù hợp; lưu dưới uploads/khieu-nai/{userId}/UUID. Tạo/bổ sung chỉ nhận ảnh thật đã upload thuộc chính tài khoản; tối đa 5 ảnh/lần.
- POST /api/khieu-nai/{id}/bo-sung {mo_ta,anh:[]}: chỉ awaiting_customer, ghi event supplement và chuyển reviewing.
- POST /api/khieu-nai/{id}/rut: chỉ submitted/reviewing/awaiting_customer, ghi withdrawn, không cho rút khi đang bồi thường/đã đóng.

API chủ shop (chỉ SHOP_OWNER): GET /api/quan-tri/khieu-nai và /{id}; POST /{id}/tiep-nhan, /yeu-cau-bo-sung {mo_ta}, /tu-choi {mo_ta}. Tiếp nhận submitted -> reviewing; yêu cầu bổ sung reviewing -> awaiting_customer; từ chối các trạng thái đang mở, bắt buộc lý do và resolved_by/at theo CHECK. Hoàn tiền đi qua HoanTienService, không tạo cách xác nhận bồi thường thứ hai.

Nguồn thời gian là NOW(3) DB, hạn = lần delivered đầu tiên + complaint_window_hours của shop. Chỉ đơn delivered/completed thuộc khách; kiểm lần nữa trong transaction và khóa dòng orders trước complaints để đồng bộ với hoàn tiền. Dòng có blocks_new_claim=1 không được gửi thêm (kể cả đã bồi thường); rejected/withdrawn mở lại theo trigger nhưng vẫn phải trong hạn. Unique open_guard là lớp chặn cuối. Số lượng/giá dùng snapshot order_items, hỗ trợ cả combo theo dòng đơn gốc.

400 đầu vào sai, 403 sai vai/CSRF, 404 sai chủ/không tồn tại, 409 quá hạn/sai trạng thái/dòng đã có khiếu nại. Hạn được kiểm trước và trigger DB tiếp tục kiểm. Upload có thể còn tệp chưa gắn khiếu nại nếu người dùng hủy form; chưa tự dọn tệp ở demo. Không nhập dữ liệu localStorage vào DB tự động. Đánh giá sản phẩm vẫn là luồng riêng.

Giao diện `/khieu-nai` và `/shop-owner/khieu-nai` giữ style hiện có. Danh sách đọc tối đa 100 khiếu nại mới nhất của tài khoản/shop, tìm/lọc trong số đó; chưa phân trang toàn bộ lịch sử. Đơn cũ quá hạn không hiện trong form tạo: demo bằng đơn vừa giao thành công, không kéo dài cấu hình chung để bỏ qua quy tắc. Bồi thường demo chỉ dùng hoàn tiền thủ công hiện có, không thêm voucher/đổi hàng.

Kiểm tra 15/12/2026: `mvn -o verify` qua 220 test; `node --test src/test/js/*.test.cjs` qua 27 test. DB fixture rollback kiểm tạo/đọc/sai chủ/sai dòng/số lượng/trùng/rút/từ chối/bổ sung/thời hạn/ảnh thuộc tài khoản, hoàn tiền nối lịch sử và rollback toàn bộ khi thông báo lỗi. HTTP thật kiểm HTML nhúng script mới, danh sách/chi tiết/đơn đủ điều kiện, quyền customer/shop-owner/staff, CSRF và form sai. Chưa kiểm trực quan mobile.
