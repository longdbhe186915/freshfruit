# Quản lý khuyến mãi theo quy cách của Shop Owner

Triển khai trực tiếp theo yêu cầu của Hiếu · 17/12/2026 · Nhánh `Hieu` · Màn `/shop-owner/khuyen-mai`

## 1. Bối cảnh

Shop Owner cần đặt tên cho lịch giảm tiền theo quy cách (SKU) và bảo toàn lịch đã chạy.
Mỗi SKU có một lịch hiện tại. `order_items` chỉ lưu giá chốt, không có mã lịch.
Vì vậy quyền xóa phụ thuộc vào thời điểm bắt đầu, kể cả khi chưa bán được hàng.

## 2. Tiêu chí nghiệm thu

1. Chỉ `SHOP_OWNER` được mở màn quản lý và ghi lịch. Tài khoản chỉ có quyền `ADMIN`, nhân viên hoặc khách đã đăng nhập nhận 403. Ghi thiếu CSRF nhận 403. SKU ngoài shop nhận 404 khi ghi.
2. Danh sách hiển thị tên khuyến mãi cùng sản phẩm, SKU, quy cách, hạn dùng, giá gốc, mức giảm theo đồng, giá sau giảm, thời gian và trạng thái. Giữ bộ lọc và thứ tự hàng cận hạn. Bỏ chọn sự kiện. Lịch cũ thiếu tên vẫn tính giá như cũ và hiển thị `Khuyến mãi · <SKU>`.
3. Tạo hoặc sửa lịch yêu cầu tên sau khi cắt khoảng trắng đầu cuối dài 1–100 ký tự. Hiển thị tên dưới dạng văn bản. Thiếu tên, tên toàn khoảng trắng hoặc quá dài trả 400. Khi sửa lịch cũ chưa chạy, form điền sẵn tên hiển thị.
4. Giữ mức giảm nguyên đồng dương, không vượt giá gốc. Kết thúc phải sau bắt đầu và sau hiện tại. Vi phạm trả 400, chưa có giá bán trả 409. Giữ cách tính giá theo máy chủ cho trang chủ, sản phẩm, giỏ và đặt đơn.
5. Giờ nhập theo `Asia/Ho_Chi_Minh`. Máy chủ kiểm tra lại lịch đã lưu khi ghi, trước khi xét nội dung thay thế.

| Trạng thái lúc ghi | Thao tác cho phép | Thao tác bị chặn |
|---|---|---|
| Chưa đặt | Tạo lịch | Sửa, xóa hoặc kết thúc lịch không tồn tại |
| Sắp diễn ra, hiện tại < bắt đầu | Sửa, xóa sau xác nhận | Kết thúc sớm |
| Đang giảm, bắt đầu ≤ hiện tại < kết thúc | Kết thúc ngay sau xác nhận | Xóa, sửa kể cả dời giờ bắt đầu, tạo đè |
| Đã hết hạn hoặc kết thúc sớm | Xem, tạo lịch mới và giữ bản cũ | Sửa, xóa hoặc kết thúc lại bản cũ |

6. Thao tác sai trạng thái trả 409 và không ghi. Tại đúng giờ bắt đầu không cho xóa nữa. Tại đúng giờ kết thúc, giá trở về giá gốc. Nếu một tab đã thay lịch, tab còn lại phải tải lại trước khi ghi, kể cả khi cả hai lịch đều chưa chạy.
7. Kết thúc sớm ghi nhận giờ máy chủ và giữ giờ kết thúc dự kiến, tên, mức giảm, ngày bắt đầu và sự kiện. Lần tính giá tiếp theo dùng giá gốc nếu chưa có lịch khác hiệu lực. Không cập nhật đơn đã đặt. Ví dụ, SKU giá 50.000 đ giảm 5.000 đ từ 09 giờ đến 12 giờ, kết thúc sớm lúc 10 giờ. Đơn chốt lúc 09 giờ 59 giữ đơn giá 45.000 đ. Từ 10 giờ giá là 50.000 đ.
8. Hủy form hoặc từ chối xác nhận không gửi yêu cầu ghi. Ghi thành công tải lại danh sách. Khi lỗi, thông báo cho người dùng, không báo thành công và không để lại thay đổi dở dang. Khi xung đột yêu cầu tải lại lịch.
9. Khi quy cách không còn đủ hàng bán ít nhất một đơn vị, ẩn nút tạo và sửa lịch. Máy chủ kiểm tra lại khi lưu, trả 409 nếu hết hàng. Vẫn cho phép xóa lịch chưa bắt đầu và kết thúc sớm lịch đang chạy theo mục 5.

## 3. API

Xem [API khuyến mãi theo quy cách](../../../docs/api/product-promotions.md) cho hành vi hiện tại, đề xuất thay đổi và mã lỗi.

## 4. Dữ liệu

- Dùng `products`, `product_variants`, `v_current_prices` và thông tin lô đủ bán như hiện tại. Chỉ ghi `app_settings`. Giữ `setting_key` là `promotion_variant_<id>` theo từng `shop_id` cho lịch hiện tại. Kiểm tra độ dài JSON đã mã hóa trước khi ghi để không vượt giới hạn 1.000 ký tự của `value_text`.
- Khi tạo lịch tiếp theo cho SKU đã hết hạn, đổi khóa của dòng cũ thành `promotion_history_<variantId>_<id dòng cũ>` rồi thêm lịch mới. Giữ dữ liệu lịch cũ kể cả khi xóa lịch mới chưa chạy. Các truy vấn giá chỉ đọc khóa hiện tại.
- Mỗi thao tác ghi dùng một transaction. Kiểm tra shop, phiên bản và trạng thái của lịch trong cùng transaction. Chỉ sửa, đổi khóa hoặc xóa đúng dòng thuộc shop và phiên bản đã xem. Nếu không cập nhật được dòng mong đợi, rollback và trả 409. Hai yêu cầu tạo đồng thời chỉ một yêu cầu được ghi.

## 5. Gọi sang phần khác

Không cần hàm mới từ thành viên khác. Giữ luồng tính giá hiện có và xử lý `PRICE_CHANGED` khi đặt hàng. Không suy đoán đơn đã dùng lịch bằng cách so giá hoặc thời gian.

## 6. Trường hợp biên cần kiểm thử

- Lịch cũ không có tên, tên chứa dấu nháy và ký tự HTML, tên rỗng hoặc vượt giới hạn. Lịch qua nửa đêm theo giờ Việt Nam.
- Mở xác nhận xóa trước giờ bắt đầu nhưng gửi đúng giờ bắt đầu. Thử sửa lịch đang chạy thành lịch tương lai rồi xóa. Bấm kết thúc hai lần. Mở hai tab và gửi yêu cầu cũ sau khi thay lịch.
- Tạo lịch kế tiếp, xóa lịch kế tiếp và kiểm tra bản cũ còn nguyên. Giả lập lỗi sau bước đổi khóa nhưng trước khi thêm lịch mới, kiểm tra rollback. Kiểm tra quyền, CSRF và giá trước, đúng, sau mốc kết thúc sớm.

## 7. Ngoài phạm vi

Giảm theo phần trăm, điều kiện tùy biến, tích hợp voucher mới, tạm dừng, nhắc lịch, màn tra cứu lịch sử riêng, thống kê đơn theo lịch và thay đổi schema hay SQL.

## 8. Giới hạn

Không thể khôi phục lịch bị xóa trước khi triển khai. Lịch đã lưu trữ không xuất hiện trong danh sách lịch hiện tại.
