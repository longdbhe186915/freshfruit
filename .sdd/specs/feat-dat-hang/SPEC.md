# Feature: Địa chỉ, giỏ hàng, đặt đơn, duyệt đơn

Status: Draft | Author: TanPTH | Reviewer: Long (chủ package `cart`, `checkout`, `order`), Hiếu (`address`) | Màn: giỏ hàng, thanh toán, đặt thành công, đơn của tôi, chi tiết đơn, duyệt đơn

## 1. Bối cảnh

Khách đã đăng nhập chọn hàng vào giỏ, chọn địa chỉ, ngày và khung giờ giao, rồi đặt đơn COD. Chủ shop duyệt hoặc từ chối. Đặt đơn giữ tồn theo lô có hạn dùng gần nhất. Spec viết bổ sung sau khi code đã làm xong, để duyệt cùng PR.

## 2. Acceptance Criteria

- WHEN khách thêm SKU vào giỏ THE SYSTEM SHALL lưu vào `carts`, `cart_items` với `unit_price_when_added` = giá hiện hành và cộng dồn nếu đã có.
- IF SKU ngừng bán hoặc chưa có giá THEN THE SYSTEM SHALL trả HTTP 409.
- WHEN mở giỏ THE SYSTEM SHALL trả giá lúc thêm và giá hiện tại; dòng đổi giá hoặc ngừng bán được báo; khách bấm chấp nhận thì giá lúc thêm cập nhật về giá hiện tại.
- WHEN khách thêm địa chỉ THE SYSTEM SHALL kiểm vùng giao đang mở, số địa chỉ không vượt `max_addresses_per_user`; địa chỉ đầu tiên tự thành mặc định.
- WHEN khách đặt đơn với giỏ khác rỗng, địa chỉ của mình, `phuong_thuc` = `cod` THE SYSTEM SHALL tạo đơn `pending_confirm`, chốt giá và phí ship, ghi phiếu `reserve` theo lô hạn gần nhất, xóa giỏ, trong một transaction.
- IF ngày giao sớm hơn hôm nay cộng `lead_time_days` của vùng THEN THE SYSTEM SHALL từ chối (HTTP 400, `field` = `ngay_giao`).
- IF vùng dùng khung giờ mà thiếu khung, vùng không dùng mà có khung, hoặc khung đã đủ `max_orders_per_slot` THEN THE SYSTEM SHALL từ chối.
- IF tồn khả dụng không đủ cho một dòng THEN THE SYSTEM SHALL không tạo đơn và báo tên sản phẩm (HTTP 409).
- IF `phuong_thuc` khác `cod` THEN THE SYSTEM SHALL từ chối (HTTP 400): chưa mở thanh toán online.
- THE SYSTEM SHALL tính phí ship theo vùng và miễn phí khi tạm tính đạt ngưỡng miễn phí của vùng.
- WHEN gửi lại cùng `khoa_chong_trung` THE SYSTEM SHALL trả đơn đã tạo, không tạo thêm.
- WHEN khách hủy đơn `pending_payment` hoặc `pending_confirm` THE SYSTEM SHALL chuyển `cancelled`, ghi lý do, ghi phiếu `release` nhả toàn bộ hàng đang giữ.
- IF đơn đã `confirmed` trở đi THEN THE SYSTEM SHALL không cho khách hủy (HTTP 409).
- WHEN chủ shop duyệt đơn `pending_confirm` THE SYSTEM SHALL chuyển `confirmed`. WHEN từ chối THE SYSTEM SHALL bắt buộc lý do, chuyển `rejected` và nhả hàng.
- WHEN khách xác nhận đã nhận đơn `delivered` THE SYSTEM SHALL chuyển `completed`.
- THE SYSTEM SHALL chỉ cho khách xem và thao tác đơn của chính mình (HTTP 404 với đơn của người khác).

## 3. API

Ghi ở `docs/api/CRMS-API.md`, mục "Đã làm: giỏ hàng, đơn hàng, xuất kho, giao hàng": `/api/ho-so/dia-chi`, `/api/ho-so/tuy-chon-giao-hang`, `/api/gio-hang`, `/api/gio-hang/dong`, `/api/don-hang`, `/api/don-hang/{id}/huy`, `/xac-nhan-da-nhan`, `/api/quan-tri/don-hang`, `/duyet`, `/tu-choi`. Quyền duyệt và từ chối: chỉ chủ shop.

## 4. Dữ liệu

- Ghi: `addresses`, `carts`, `cart_items`, `orders`, `order_items`, `stock_documents` (`reserve`, `release`), `stock_document_lines`. Đọc: `v_current_prices`, `v_zone_effective`, `delivery_slots`, `v_slot_usage`, `v_stock_by_lot_variant`, `v_order_totals`.
- `order_status_history` do trigger tự ghi. Không đổi schema.
- Đổi trạng thái bằng `UPDATE orders SET status_code = ? ... WHERE id = ? AND status_code = ?`; 0 dòng thì trả 409.
- Trước khi đọc tồn, khóa các lô của sản phẩm (`FOR UPDATE`) để hai đơn cùng lúc không giữ trùng hàng.

## 5. Gọi sang người khác

Chưa gọi hàm nào trong `shared_context.md`. Tự ghi phiếu `reserve`, `release` thay cho hàm của Tấn; tự đổi trạng thái đơn thay cho `OrderStatusService.changeStatus` của Long. Cần Long và Tấn xác nhận cách gom lại.

## 6. Trường hợp biên

- Bấm đặt hai lần: cùng khóa nên chỉ một đơn.
- Hai khách cùng đặt món cuối: đơn sau chờ khóa, rồi báo không đủ hàng.
- Giá đổi giữa lúc xem giỏ và đặt: đơn chốt giá hiện hành lúc đặt.
- Hai người cùng duyệt một đơn: người sau nhận 409.

## 7. Ngoài phạm vi

Voucher, điểm thưởng, thanh toán online VNPay, job hủy đơn quá hạn thanh toán, job tự hoàn tất đơn, đơn Guest, gộp giỏ guest, ẩn COD khi giao thất bại nhiều lần, thông báo đổi trạng thái.

## 8. Câu hỏi còn mở

- Q1: `business.md` ghi "Giỏ không kiểm tồn". Code hiện kiểm tồn khi thêm giỏ và đổi số lượng (báo "Chỉ còn N"). Giữ hay bỏ kiểm này? Người trả lời: Long.
- Q2: `business.md` ghi ngoài giờ mở cửa không vào checkout và không đặt được đơn (`store_open_time`, `store_close_time`). Code chưa kiểm giờ. Làm trong spec này hay tách? Người trả lời: Long.
- Q3: Giỏ guest và gộp giỏ (`CartService.mergeGuestCart`) chưa làm. Hiện chỉ có giỏ của khách đã đăng nhập. Người trả lời: Long, Hiếu.
