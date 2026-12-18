# Feature: Hạng thành viên theo điểm
Status: Draft | Author: Copilot | Màn: `shop-owner/cau-hinh-diem`, `customer/account/diem-thuong`

## 1. Bối cảnh

Chủ shop cần cấu hình hệ số tích điểm theo hạng; khách cần xem hạng thành viên trên trang Điểm thưởng. Hiện tại hệ thống chỉ có một tỷ lệ tích điểm chung và chưa tính hạng.

## 2. Acceptance Criteria

- WHEN chủ shop mở cấu hình điểm THE SYSTEM SHALL hiển thị bốn hạng cố định: Thành viên, Bạc, Vàng, Kim Cương; ngưỡng mặc định lần lượt là 0, 500, 1.000, 2.000 điểm xét hạng và hệ số mặc định x1,0, x1,2, x1,5, x2,0.
- WHILE cấu hình được sửa THE SYSTEM SHALL cho phép chỉnh ngưỡng của Bạc/Vàng/Kim Cương và hệ số của cả bốn hạng; không cho thêm, xóa hoặc đổi tên hạng.
- WHEN lưu cấu hình THE SYSTEM SHALL yêu cầu ngưỡng là số nguyên không âm, không vượt giới hạn số nguyên an toàn của JavaScript và tăng nghiêm ngặt theo thứ tự hạng; hệ số từ x0,01 đến x10, tối đa hai chữ số thập phân. Lưu cấu hình cùng shop trong một transaction.
- WHEN cấu hình không hợp lệ THE SYSTEM SHALL trả HTTP 400 và chỉ rõ trường sai; không lưu một phần.
- WHEN xác định hạng THE SYSTEM SHALL dùng tổng điểm dương từ giao dịch `earn` trong `loyalty_transactions` trên toàn bộ lịch sử. Trừ đi các giao dịch `adjust` âm gắn với đơn (điểm thu hồi do hoàn đơn), để khách không giữ hạng nhờ đơn đã hoàn. Giao dịch `redeem`, `refund_on_cancel` và `adjust` thủ công (không gắn đơn) không đổi điểm xét hạng; tiêu điểm không làm khách tụt hạng.
- WHEN hiển thị tổng điểm đã tích lũy THE SYSTEM SHALL chỉ cộng giao dịch `earn`; điểm hoàn do hủy và điều chỉnh không được tính là điểm đã tích lũy từ mua hàng.
- WHEN một đơn được hoàn tất lần đầu THE SYSTEM SHALL cộng `floor(tiền_hàng_thực_trả × hệ_số_hạng_hiện_tại / points_earn_per_amount)` điểm; tiền hàng thực trả không gồm phí giao hàng. Gọi lặp lại vẫn chỉ ghi một giao dịch `earn` cho đơn.
- WHEN kho hoàn tất nhận hàng hoàn hoặc shop xác nhận hoàn tiền THE SYSTEM SHALL thu hồi toàn bộ điểm `earn` đã cấp cho đơn bằng một giao dịch `adjust` âm gắn với đơn; hoàn một phần cũng thu hồi toàn bộ điểm của đơn. Giao dịch chỉ ghi một lần.
- WHEN đơn giao thất bại và kho nhận hàng hoàn (`delivery_failed`) hoặc shop hoàn toàn bộ tiền (`refunded_outside`) THE SYSTEM SHALL trả lại đúng số điểm khách đã dùng cho đơn bằng giao dịch `refund_on_cancel`, chỉ một lần cho mỗi đơn. Hoàn một phần không trả lại điểm đã dùng.
- IF khách đã tiêu điểm được thưởng trước khi hoàn THEN số dư điểm khả dụng có thể âm; khách không dùng điểm cho đơn mới cho đến khi số dư dương trở lại. Điểm xét hạng giảm theo số điểm bị thu hồi nên khách có thể tụt hạng.
- IF tiền hoàn được xác nhận trước khi đơn được tích điểm THEN hệ thống SHALL không cộng `earn` cho đơn đó sau này.
- WHEN đơn vừa hoàn tất làm khách đạt hạng mới THE SYSTEM SHALL áp dụng hạng mới cho các đơn hoàn tất sau đó, không tính lại điểm đơn hiện tại.
- WHEN chủ shop thay đổi ngưỡng hoặc hệ số THE SYSTEM SHALL đánh giá lại hạng từ điểm xét hạng hiện có ngay lập tức và dùng hệ số mới cho các lần cộng điểm tiếp theo; không sửa các giao dịch điểm cũ.
- WHEN khách xem trang Điểm thưởng THE SYSTEM SHALL hiển thị tên hạng, hệ số hiện hành và điểm xét hạng, lấy từ server.
- IF thiếu các khóa cấu hình hạng trong `app_settings` THEN hệ thống SHALL dùng các mặc định nêu trên. Nếu khóa đã tồn tại nhưng không đọc được hoặc cấu hình mâu thuẫn, hệ thống SHALL báo lỗi rõ ràng, không âm thầm cấp điểm theo giá trị dự phòng.
- WHILE lưu cấu hình THE SYSTEM SHALL chỉ cho phép `SHOP_OWNER`; khách chỉ được xem hạng của chính mình.

## 3. API

- Mở rộng `GET/PUT /api/quan-tri/quy-tac-diem`: trả/lưu danh sách bốn hạng cố định, ngưỡng và hệ số cùng ba quy tắc điểm hiện tại.
- Mở rộng `GET /api/ho-so/diem`: thêm `hangThanhVien` và `diemXetHang`.
- Chi tiết hợp đồng tại `docs/api/CRMS-API.md`.

## 4. Dữ liệu

- Đọc/ghi cấu hình theo `shop_id` trong `app_settings`; dùng các khóa riêng cho ngưỡng và hệ số từng hạng, không sửa schema hoặc file SQL.
- Đọc điểm xét hạng từ giao dịch `earn` trong `loyalty_transactions`; tiếp tục ghi điểm bằng sổ bất biến, không cập nhật/xóa giao dịch.
- Thu hồi điểm đã tích bằng giao dịch `adjust` âm có `order_id`; không sửa `earn` cũ. Hoàn hàng giao thất bại không có `earn` thì không ghi giao dịch thu hồi, nhưng vẫn trả lại điểm đã dùng.
- `OrderService` tiếp tục gọi `RewardPointService.tichDiemChoDon()` trong transaction hoàn tất đơn. Tính điểm theo tiền hàng thực trả và tỷ lệ gốc đang cấu hình.
- Lưu cấu hình điểm/hạng trong một transaction. Thiếu khóa thì dùng mặc định; khóa sai định dạng hoặc ngưỡng không hợp lệ phải báo lỗi rõ ràng.

## 5. Gọi sang người khác

- Dùng luồng hoàn tất đơn hiện có qua `OrderService` và `RewardPointService.tichDiemChoDon()`.
- Không thêm lời gọi service thuộc feature khác.

## 6. Trường hợp biên

- Gọi hoàn tất cùng đơn nhiều lần không cộng điểm trùng.
- Hoàn tiền/nhận hàng hoàn lặp lại không thu hồi điểm `earn` hai lần và không trả điểm đã dùng hai lần (kể cả khi đơn đã được trả điểm do hủy).
- Chủ shop điều chỉnh cộng điểm cho khách đang âm điểm được phép dù số dư sau cộng vẫn âm; chỉ chặn trừ làm số dư âm.
- Hoàn một phần vẫn thu hồi toàn bộ `earn` của đơn; nếu khách đã tiêu điểm thì số dư có thể âm nhưng không được dùng điểm âm.
- Đơn có hoàn tiền hoàn tất trước khi khách xác nhận nhận hàng không được tích điểm về sau.
- Điểm xét hạng có thể lớn hơn số dư khả dụng do khách đã tiêu điểm.
- Khi cấu hình ngưỡng mới làm khách đổi hạng, hạng được tính theo cấu hình mới; sổ điểm cũ giữ nguyên.
- Hệ số x0,01 đến x10; kết quả điểm lẻ làm tròn xuống mỗi đơn.
- Không có điểm `earn`: khách ở hạng Thành viên.

## 7. Ngoài phạm vi

- Tự tạo voucher, giảm phí giao hàng hoặc quyền lợi khác theo hạng.
- Cho phép tạo/xóa/đổi tên hạng.
- Hồi tố tính lại điểm đã cấp khi thay đổi cấu hình.
- Thay đổi tỷ lệ đổi điểm, trần dùng điểm hoặc cách thanh toán điểm.

## 8. Câu hỏi còn mở

- Không còn.
