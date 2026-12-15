# Ngọc: yêu cầu hoàn kho sau giao thất bại (15/12/2026)

Phạm vi người dùng yêu cầu: kho hoặc chủ shop yêu cầu hoàn kho khi vận đơn đang ở trạng thái `failed` (`failed → returning`), chưa thực hiện bước kho nhận hàng hoàn (`returning → returned`) hay nhập tồn `return_in`.

- **API:** `POST /api/quan-tri/van-don/{id}/hoan-kho` (CSRF bắt buộc; quyền `SHOP_OWNER`, `STAFF`, `WAREHOUSE_STAFF` trong `BaoMatConfig`).
  - Body (`ReturnToStockRequest`): `{ly_do, lan_giao}` (`ly_do` bắt buộc, không rỗng sau trim, tối đa 500 ký tự; `lan_giao > 0` là snapshot số lần giao đang xác nhận).
  - Thành công trả `{ok: true}`; sai input trả 400; thiếu vận đơn trả 404; sai trạng thái (`created`, `assigned`, `handed_over`, `in_transit`, `rescheduled`, `delivered`, `returning`, `returned`), snapshot `lan_giao` cũ hoặc yêu cầu trùng/đồng thời trả 409.
- **Dữ liệu & giao dịch (`GiaoHangService.requestReturn`, `GiaoHangRepository.requestReturn`):**
  - `UPDATE shipments SET status_code = 'returning'` có điều kiện: đang `failed`, đã phân công và bàn giao hợp lệ (`handed_over_at >= assigned_at`), `returned_at IS NULL`, `MAX(attempt_no) = lan_giao`, lần giao đó đã kết thúc với `result_code = 'failed'`, không có lần giao đang mở.
  - Giữ nguyên `delivery_staff_id`, `assigned_at`, `handed_over_at`, `returned_at` (vẫn `NULL`), `delivery_attempts` (ghi chú, ảnh, COD), trạng thái đơn và thanh toán.
  - Không sửa schema/SQL: ghi lý do, `nguoi_yeu_cau` và sự kiện `delivery_return_requested` qua `NotificationService.gui` (`notifications.type_code = 'order_status'`) gửi người giao được phân công trong cùng `@Transactional`; thời điểm `yeu_cau_hoan_luc` đọc từ `notifications.created_at` (ISO UTC `Z`). Lỗi ghi thông báo rollback trạng thái vận đơn.
  - Khi vận đơn ở `returning`: `GiaoHangService.start()` và `GiaoHangService.reschedule()` đều từ chối (409).
- **Giao diện:**
  - `/staff/giao-hang` (`static/js/staff/giao-hang.js`): thêm bộ lọc và badge `Chờ hoàn kho` (`returning`), chỉ hiện nút `Yêu cầu hoàn kho` cho vận đơn `failed`, mở modal `#ngocModal` có mã vận đơn, người giao, ô nhập lý do có `<label for="returnReason">`, chặn lý do rỗng, khóa nút khi gửi, tải lại khi thành công và hiển thị lỗi rõ.
  - `/field-staff/giao-hang` (`static/js/field-staff/giao-hang.js`): vận đơn `returning` hiện badge `Chờ hoàn kho`, lý do hoàn (đã escape) và hướng dẫn mang hàng về kho, ẩn nút bắt đầu/giao thành công/giao thất bại.
  - Màn chi tiết (`static/js/shared/giao-hang-chi-tiet.js`): hiển thị thẻ `Yêu cầu hoàn kho` (thời điểm theo `Asia/Ho_Chi_Minh`, người yêu cầu, lý do đã escape), giữ nguyên lịch sử giao, COD và nút `Quay lại danh sách`.

## Hợp đồng bàn giao cho Tấn (bước kho nhận hàng & nhập tồn)

Khi làm bước nhận hàng hoàn (`returning → returned` và `return_in`):

1. **Điều kiện nhận hoàn trên `shipments`:**
   - Khóa/cập nhật có điều kiện: `WHERE id = ? AND status_code = 'returning' AND handed_over_at IS NOT NULL AND returned_at IS NULL`.
   - Khi nhận xong: `SET status_code = 'returned', returned_at = NOW(3)` (ràng buộc DB đòi `returned_at IS NOT NULL AND returned_at >= handed_over_at`).
2. **Đọc hàng đã xuất để không nhập vượt lượng xuất:**
   - Nguồn sự thật từng lô/SKU đã xuất của đơn là các dòng phiếu `issue` trong `stock_documents` / `stock_document_lines` (`doc_type_code = 'issue'`, `order_id = shipments.order_id`, `quantity_delta` âm) kết hợp bảng `order_items` (`variant_id` hoặc mở rộng `combo_items` theo `combo_id`).
   - Ghi phiếu kho mới `doc_type_code = 'return_in'` (`stock_documents` gắn `order_id`) với `quantity_delta > 0` đúng bằng số lượng hàng đạt thực nhận theo từng `lot_id` + `variant_id`, không vượt lượng đã `issue` của đơn đó; hàng hỏng không đạt không cộng vào tồn khả dụng.
3. **Thông tin yêu cầu hoàn & điều phối với Long:**
   - Dữ liệu yêu cầu hoàn kho hiện nằm ở `shipments.status_code = 'returning'` và thông báo `notifications` có `type_code = 'order_status'`, `payload.event = 'delivery_return_requested'`, `payload.shipment_id = shipments.id` (gồm `ly_do`, `nguoi_yeu_cau`, `lan_giao`, `created_at`).
   - Bước kết thúc đơn (`orders`: `delivering → delivery_failed`) và xử lý hoàn tiền ngoài hệ thống/điểm thưởng thuộc phạm vi phối hợp với Long sau khi `return_in` hoàn tất; `orders` vẫn đang giữ ở `delivering`.

## Giao diện giao hàng cho chủ shop (`/shop-owner/giao-hang`)

- Đã thêm route `GET /shop-owner/giao-hang` (`GiaoHangDemoController`), view [shop-owner/delivery/giao-hang.html](file:///c:/Users/Admin/Desktop/freshfruit/src/main/resources/templates/shop-owner/delivery/giao-hang.html), mục menu `Giao hàng` cho nhóm `owner-` trong `layout/admin.html`, fragment dùng chung [shared/giao-hang.html](file:///c:/Users/Admin/Desktop/freshfruit/src/main/resources/templates/shared/giao-hang.html) và JS dùng chung [shared/giao-hang-quan-ly.js](file:///c:/Users/Admin/Desktop/freshfruit/src/main/resources/static/js/shared/giao-hang-quan-ly.js).
- Giữ nguyên phân quyền riêng của từng actor: `/shop-owner/giao-hang` chỉ cho `SHOP_OWNER` (trả 403 với `STAFF`/`WAREHOUSE_STAFF` và các vai trò khác); `/staff/giao-hang` vẫn chặn `SHOP_OWNER` (403). `SHOP_OWNER` dùng toàn bộ API `/api/quan-tri/van-don/**` hiện có (xem danh sách/chi tiết, phân công, bàn giao, hẹn giao lại, yêu cầu hoàn kho).

## Phần còn thiếu trước khi triển khai Task 2 (`returning → returned` & `return_in`)

**Cập nhật sau khi người dùng giao triển khai luồng demo:** các điểm chặn dưới đây đã được giải quyết bằng `shipment_returns`, `KhoService.nhanHoan`, `DonHangService.markReturned` và luồng [HOAN-TIEN-DEMO.md](HOAN-TIEN-DEMO.md). Kho nhập thực nhận/đạt, phần còn lại được lưu hỏng/thiếu; hàng khóa/hết hạn không nhập lại hàng đạt, toàn bộ hỏng vẫn có biên bản mà không tạo phiếu rỗng. Vận đơn chuyển returned, đơn chuyển delivery_failed. Nội dung dưới đây giữ làm bối cảnh rà soát trước triển khai, không còn là trạng thái chờ của Task 2.

Qua kiểm tra `KhoService`, `KhoRepository`, `KhoController`, `staff/hoan-hang.html`, `staff/hoan-hang.js`, `.sdd/specs/feat-kho/SPEC.md`, `.sdd/shared_context.md` và `docs/DB/database.md`:

1. **Chưa có hàm/hợp đồng `return_in` từ Tấn (`inventory`):** `KhoService.create()` hiện chỉ hỗ trợ `dong_goi`, `hao_hut`, `huy`, `dieu_chinh` (`KhoRepository.insertDoc` chưa nhận `order_id`, `KhoController` chưa có endpoint `hoan-ve`, `shared_context.md` chưa có hàm nhận hoàn của Tấn). Theo `ARCH-02`, `GiaoHangService` không tự ghi thẳng sổ kho thay `KhoService`.
2. **Schema hiện tại chưa đủ lưu số lượng thực nhận / đạt / hỏng / chênh lệch theo từng dòng hoàn:** `stock_document_lines` chỉ có `quantity_delta` (lượng đạt cộng lại vào tồn) với ràng buộc `CHECK ((quantity_delta <> 0) or (kg_delta <> 0))` nên không lưu được dòng đạt bằng `0` (toàn bộ hỏng/thiếu) hoặc tách riêng số `thực nhận`, `đạt`, `hỏng`, `thiếu`; `shipments` chỉ có `returned_at` (không có `returned_by` hay trường ghi nhận chênh lệch).
3. **Các điểm nghiệp vụ cần Tấn và Long chốt trước khi code:**
   - Quy tắc kiểm tra lô khi nhập lại `return_in`: xử lý thế nào nếu lô đã xuất chuyển `depleted`, `locked`, hoặc hết hạn (`expires_on`) trong thời gian giao hàng.
   - Khi mọi dòng thực nhận đều hỏng hoặc thiếu (`tổng đạt = 0`): có tạo phiếu `stock_documents` không dòng hay chỉ chuyển `shipments` sang `returned` + lưu biên bản nhận hoàn.
   - Sau khi `returned`: hợp đồng gọi Long để chuyển đơn `delivering → delivery_failed`, hoàn tiền ngoài hệ thống và xử lý điểm (nếu có).

## Kiểm tra và chạy thử

- Kiểm tra: `mvn -o verify` và `node --test src/test/js/giao-hang-chi-tiet.test.cjs src/test/js/giao-hang-ui.test.cjs`, `node --check`, `git diff --check`.
- Thử bằng tài khoản demo (mật khẩu chung `FreshFruit@123`):
  1. Đăng nhập `staff@freshfruit.test` tại `/staff/giao-hang`, lọc `Giao thất bại`, bấm `Yêu cầu hoàn kho`, nhập lý do và xác nhận → trạng thái chuyển `Chờ hoàn kho`.
  2. Đăng nhập `giaohang@freshfruit.test` tại `/field-staff/giao-hang` → thấy vận đơn `Chờ hoàn kho`, lý do hoàn và hướng dẫn mang hàng về kho, không có nút giao lại/bắt đầu/hoàn tất.
  3. Mở `Xem chi tiết` trên cả hai màn → thấy mục `Yêu cầu hoàn kho` (thời điểm, người yêu cầu, lý do) và toàn bộ lịch sử giao cũ giữ nguyên.
