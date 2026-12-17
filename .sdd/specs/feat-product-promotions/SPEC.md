# Khuyến mãi chung của Shop Owner

Cập nhật trực tiếp trên Hieu theo yêu cầu của Hiếu ngày 17/12/2026. Màn `/shop-owner/khuyen-mai`.

## 1. Bối cảnh

Chủ shop tạo một sự kiện cho nhiều loại quả, sản phẩm và biến thể. Chọn Tết, 8/3, 30/4 hoặc tự đặt tên. Sự kiện độc lập với Chiến dịch.

## 2. Tiêu chí nghiệm thu

1. Chỉ SHOP_OWNER đọc và ghi sự kiện của shop mình. Trái quyền hoặc thiếu CSRF khi ghi trả 403. Không tìm thấy dữ liệu của shop trả 404.
2. Chọn thời gian trước khi chọn nhiều loại quả, rồi chọn các biến thể theo sản phẩm. Ẩn nhóm rỗng, sản phẩm ngừng bán, danh mục ẩn, quy cách thiếu giá hoặc không đủ hàng. Giữ hạn gần nhất và ưu tiên hàng cận hạn. Khi đổi giờ, loại các lựa chọn không còn hợp lệ và thông báo.
3. Hiện cả giá gốc và giá đang bán tại thời điểm xem. Xem trước giá sau giảm theo giá gốc. Nhập mức giảm chung theo đồng và tùy chọn mức riêng cho từng SKU. Giảm thực tế phải là số nguyên dương không vượt giá gốc. Tên sau khi cắt khoảng trắng dài 1–100 ký tự. Thiếu biến thể, trùng SKU, tiền hoặc thời gian sai trả 400.
4. Mỗi sự kiện có khoảng hiệu lực từ đầu đến trước giờ kết thúc theo Asia/Ho_Chi_Minh. Hai khoảng giao nhau khi đầu này trước cuối kia và ngược lại. Một biến thể tham gia thì mọi biến thể cùng sản phẩm bị ẩn ở sự kiện khác giao giờ. Cho phép nhiều biến thể cùng sản phẩm trong một sự kiện và hai lịch nối tiếp. Kiểm tra lại tại máy chủ, trả 409 khi trùng lịch hoặc hết hàng lúc lưu.
5. Danh sách gồm đang diễn ra, sắp diễn ra, đã kết thúc. Hiện tên, mốc giờ, giá và biến thể. Sắp diễn ra được sửa hoặc xóa sau xác nhận. Đang diễn ra chỉ sửa hai mốc thời gian nếu sau sửa vẫn đang diễn ra và không trùng lịch, hoặc kết thúc sớm sau xác nhận. Đã kết thúc chỉ xem, API từ chối thay đổi với 409. Không tự mở lại lịch.
6. Giữ giá đã chốt trên đơn. Dùng giá đang có hiệu lực cho trang chủ, chi tiết, giỏ và chốt đơn. Lịch cũ thiếu tên hiển thị theo SKU. Kết thúc sớm giữ mốc dự kiến.
7. Khi hủy không gửi yêu cầu. Ghi thành công tải lại, khi lỗi báo tại chỗ. Ghi nhiều biến thể phải thành công toàn bộ hoặc rollback. Hai tab ghi phiên bản cũ trả 409.

## 3. API

Xem [API khuyến mãi](../../../docs/api/product-promotions.md).

## 4. Dữ liệu

Đọc shops, users, products, categories, product_variants, v_current_prices và lô đủ bán. Chỉ ghi app_settings. Mỗi dòng `promotion_event_<id sự kiện>_<id biến thể>` chứa một lịch JSON tối đa 1.000 ký tự. Giữ đọc lịch promotion_variant và lịch sử promotion_history. Ghi theo shop và khóa chính xác trong một transaction.

## 5. Liên kết

Dùng luồng giá hiện có, không cần thêm hàm liên nhóm.

## 6. Biên kiểm thử

Biến thể khác cùng sản phẩm, nhiều lịch nối tiếp qua nửa đêm, sửa giờ vào lịch khác, hết hàng sau khi mở form, gửi lại phiên bản cũ, thiếu CSRF, sửa hoặc xóa lịch kết thúc.

## 7. Ngoài phạm vi

Giảm phần trăm, thay đổi voucher, sửa schema và đồng bộ màn Chiến dịch.
