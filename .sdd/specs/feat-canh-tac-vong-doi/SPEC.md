# Vòng đời canh tác và truy xuất theo lô
Status: Approved by user for implementation | Màn Farm Owner, Field Staff, khách xem QR

## Bối cảnh
Một vụ thuộc một nhà kính. Thao tác nhiều vụ giúp giảm nhập liệu nhưng giữ riêng lịch sử và ảnh. Không thay schema.

## Tiêu chí nghiệm thu
1. Máy chủ cấp mã nhà kính duy nhất khi tạo. Sửa không đổi mã. Khi đang chiếm dụng, chặn đổi diện tích, bảo trì và ngừng hoạt động. Hiển thị cây, lịch, liên kết vụ, cảnh báo tên trùng và kế hoạch giao nhau.
2. Giống chỉ mô tả giống và thông số lập kế hoạch. Không hỏi nguồn hay ngày nhận tại đây. Vụ mới yêu cầu nhà cung cấp và nơi sản xuất, mã lô tùy chọn, không tự lấy nguồn vụ cũ. Giữ nguồn lịch sử.
3. Chỉ quy trình cùng loại cây, giai đoạn có thứ tự và số ngày dương. Tổng ngày gợi ý ngày thu, cảnh báo chênh lệch sinh trưởng. Xem nơi dùng và sao chép độc lập. Chặn sửa/xóa bản đã dùng.
4. Tạo và duyệt nhiều vụ nguyên tử. Vụ chưa bắt đầu không ghi nhật ký. Hủy kế hoạch hoặc kết thúc mất mùa có lý do, người ghi, thời gian và ảnh nếu có. Dùng cancelled, giải phóng nhà, chặn đề xuất cũ, bảo toàn lô đã thu và nhật ký.
5. Theo từng kỳ của giai đoạn, hiển thị việc chủ vườn khai báo, hướng dẫn và lịch sử thực hiện. Không tự suy ra đã hoàn thành từ ngày tháng. Ghi nhiều vụ cùng quy trình và kỳ, tách ảnh theo vụ. Chọn bón phân cần ghi vật tư và liều thực tế. Cho ghi tỉa lá. Không bịa định mức.
6. Theo dõi lần cập nhật sự cố gần nhất, cảnh báo quá hạn, không tự giải quyết. Chủ vườn yêu cầu bổ sung hoặc kết thúc vụ mất mùa. Không ghi nhận sự cố chưa khắc phục là đã chữa.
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
