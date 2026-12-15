# Chi tiết vận đơn và lịch sử giao hàng

Phạm vi người dùng yêu cầu: bổ sung màn đọc dữ liệu thật cho quản lý kho và nhân viên giao hàng. Hoàn thành ngày 15/12/2026, tái sử dụng danh sách và nghiệp vụ giao hàng hiện có.

- GET `/api/quan-tri/van-don/{id}`: Shop Owner, Staff, Warehouse Staff theo security hiện tại.
- GET `/api/giao-hang/{id}`: Delivery Staff, Field Staff; chỉ vận đơn hiện được phân công cho chính người đăng nhập. Sai người/chưa phân công/không tồn tại đều trả 404, không trả lịch sử.
- Kết quả `{van_don, dong_hang[], lich_su[]}`: người nhận, địa chỉ, vùng, ngày/khung giao, trạng thái đơn/vận đơn/thanh toán, tổng tiền, nhân viên và các mốc thời gian; hàng SKU/combo; mỗi lần giao có số thứ tự, bắt đầu/kết thúc, người giao, kết quả, lý do thất bại, COD thực thu, ảnh và ghi chú.
- Mốc thời gian API là ISO UTC có `Z`, UI hiển thị Asia/Ho_Chi_Minh. Ảnh là mảng URL, không HTML.
- Mở bằng nút Xem chi tiết và URL `?id=...` trên màn hiện có; tải lại vẫn đọc DB. Có Quay lại danh sách, loading, lỗi/Thử lại và lịch sử rỗng. Chỉ hiển thị, không đổi trạng thái.
- Không đổi schema, quyền ghi, bàn giao, COD, giao lại hoặc các màn khiếu nại/đánh giá trong task này.

Thực hiện: repository bổ sung đọc theo nhân viên/dòng hàng/lần giao; service kiểm quyền trước khi đọc lịch sử; controller thêm GET; JS dùng chung dựng chi tiết, hai danh sách thêm liên kết. Test service sở hữu/404, MockMvc quyền, DB query và UI escape/URL ảnh/thời gian/rỗng/lỗi.

Kiểm tra: `mvn -o verify` qua 140 test; `node --test src/test/js/giao-hang-chi-tiet.test.cjs` qua 4 test. Kiểm tra API thật với staff/giaohang/fieldstaff, các trạng thái created/assigned/in_transit/failed/delivered; lịch sử và ảnh đọc DB, sai người 404. Không đánh giá trực quan mobile trong lượt này.

Thử tại `/staff/giao-hang` bằng `staff@freshfruit.test`, hoặc `/field-staff/giao-hang` bằng `giaohang@freshfruit.test`; bấm Xem chi tiết. Vận đơn demo đã giao có thể mở trực tiếp `/field-staff/giao-hang?id=9` nếu vẫn được phân công cho người đó. Dùng Quay lại danh sách để về màn trước; màn chi tiết chỉ đọc.
