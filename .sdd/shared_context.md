# shared_context.md — Hợp đồng giữa các thành viên

File này là nơi duy nhất ghi: ai sở hữu phần nào, hàm nào người khác được gọi, trạng thái đơn có những giá trị gì. Agent của mọi thành viên đọc file này trước khi gọi sang phần của người khác. Sửa file này cần người sở hữu phần liên quan đồng ý.

## 1. Phân công

| Thành viên | Phần sở hữu | Package |
|---|---|---|
| Long | Giỏ hàng (cả giỏ khách, gộp giỏ), checkout, đơn của tôi, thanh toán online giả lập, duyệt đơn, cấu hình giờ mở cửa, job hủy đơn quá hạn | `GioHang*`, `DonHang*`, `ThanhToan*`, `CauHinhBanHang*` trong `controller/`, `service/`, `repository/` |
| Hiếu | Đăng nhập, tài khoản, sổ địa chỉ, hộp thông báo | `auth`, `account`, `address`, `notification` |
| Tấn | Kho, lô hàng, giữ và nhả hàng, xuất kho | `inventory` |
| Khánh | Voucher, điểm thưởng | `voucher`, `loyalty` |
| Ngọc | Giao hàng, khiếu nại | `delivery`, `complaint` |

(Bổ sung thành viên còn lại và phần của họ.)

## 2. Trạng thái đơn (`orders.status_code`, theo `lookup_values` loại `order_status`)

| Giá trị | Ý nghĩa | Ai chuyển vào |
|---|---|---|
| `pending_payment` | Chờ thanh toán online | Long (đặt đơn) |
| `pending_confirm` | Chờ xác nhận | Long (đặt COD, thanh toán online thành công) |
| `confirmed` | Đã xác nhận, chờ nhặt hàng | Long (Shop Owner duyệt) |
| `picking` | Đang nhặt hàng | Kho |
| `shipped_out` | Đã xuất kho | Kho |
| `delivering` | Đang giao | Giao hàng |
| `delivered` | Đã giao | Giao hàng |
| `completed` | Hoàn tất | Long (khách xác nhận; job tự hoàn tất nếu làm) |
| `cancelled` | Đã hủy | Long (khách hủy, job quá hạn) |
| `rejected` | Bị từ chối | Long (Shop Owner từ chối, có lý do) |
| `delivery_failed` | Giao thất bại, kết thúc đơn | Người phụ trách giao hàng (chưa chốt) |

DB `crms_swp` không có bảng hay trigger chặn cạnh chuyển sai: mỗi hàm đổi trạng thái tự cố định trạng thái đi và đến bằng `UPDATE ... WHERE id = ? AND status_code = <trạng thái cũ>`, 0 dòng thì báo 409. Trigger DB chỉ tự ghi `order_status_history`; trước khi đổi phải gán `status_changed_by` và `status_reason`.

## 3. Hàm Long viết, người khác gọi

| Hàm | Ai gọi | Hợp đồng |
|---|---|---|
| Đổi trạng thái đơn (`DonHangRepository.changeStatus(orderId, from, to, reason, userId)`) | Kho, giao hàng | `UPDATE orders SET status_code=?, status_reason=?, status_changed_by=? WHERE id=? AND status_code=?`; trả 0 thì người gọi báo 409. Không INSERT lịch sử (trigger làm) |
| `GioHangService.sauDangNhap(guestToken, userId, tuThanhToan)` | Hiếu (ngay sau khi đăng nhập thành công) | Giỏ tài khoản trống hoặc `tuThanhToan` = true: gộp ngay. Còn lại: đánh dấu cần hỏi khách. Gộp cộng số lượng dòng trùng (tối đa 99), xóa giỏ guest |

## 4. Hàm người khác viết, Long gọi

| Hàm | Người viết | Gọi ở | Ghi chú |
|---|---|---|---|
| Giữ hàng và nhả hàng (phiếu `reserve`, `release` trong `stock_documents`) | Tấn | Đặt đơn, nhả đơn | Hiện đang ghi trực tiếp trong `DonHangRepository`; trigger DB báo `STOCK_INSUFFICIENT` khi thiếu hàng |
| `VoucherService.kiemTra`, `khoaChoDatHang` | Khánh | Tính tạm đơn, đặt đơn | Lượt dùng tự tính qua view `v_voucher_usage` |
| `DiemThuongService.tinhDiem`, `truDiemKhiDat`, `hoanDiemKhiHuy`, `tichDiemChoDon` | Khánh | Đặt đơn, nhả đơn, hoàn tất | Tích điểm phải chống trùng theo đơn |
| Tạo thông báo (`notifications`) | Hiếu | Khi đổi trạng thái đơn | |
| Thêm địa chỉ (`addresses`) | Hiếu | Thêm địa chỉ trong checkout | |

### Hợp đồng giữa voucher và điểm thưởng

| Hàm | Người viết | Gọi ở | Hợp đồng |
|---|---|---|---|
| `RewardPointService.hangThanhVien(userId)` | Khánh | `VoucherService` | Trả mã hạng hiện tại (`member`, `silver`, `gold`, `diamond`) từ tổng điểm `earn` dương và ngưỡng đang cấu hình; không truy cập repository điểm trực tiếp |

## 5. Dữ liệu của người khác Long chỉ đọc

- `complaints.status_code` (`submitted`, `reviewing`, `awaiting_customer`, `compensating`): job tự hoàn tất (nếu làm) bỏ qua đơn có khiếu nại đang mở.

## 6. Câu hỏi còn mở

| # | Câu hỏi | Người trả lời | Hạn |
|---|---|---|---|
| Q1 | Hàm giữ và nhả hàng nhận tham số gì, có nhận connection của người gọi không? | Tấn | |
| Q2 | Ai đổi `payment_status_code` của đơn COD sang `paid` khi giao thành công? | Người phụ trách giao hàng | |
| Q3 | Đồng ý điểm gọi `GioHangService.sauDangNhap` và giữ đích đến `/thanh-toan` qua đăng ký, OTP? | Hiếu | |
