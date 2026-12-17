# Tách xác nhận bàn giao khỏi bắt đầu giao hàng

## Màn xuất kho và giao hàng gộp (16/12/2026)

- Kho thao tác tại `/staff/giao-hang`; chủ shop có màn tương ứng `/shop-owner/giao-hang`. Có các nhóm Tất cả, Chờ xuất kho, Chờ bàn giao, Đang giao, Hoàn kho và Hoàn tất.
- Đơn mới nhất xếp trước theo `orders.created_at DESC`, trùng thời điểm dùng `orders.id DESC`, cả trước và sau khi tạo vận đơn. Giao diện hiển thị giờ đặt theo Việt Nam và giữ thứ tự khi lọc/tìm kiếm/làm mới.
- Đơn confirmed hiện nút `Kiểm hàng và xuất kho`. Mở phiếu nhặt để đối chiếu SKU, lô, hạn và số lượng; bấm `Xác nhận xuất kho` gọi API hiện có với `{}`. Server tự lấy hàng đang giữ, ghi phiếu issue và tạo vận đơn trong transaction hiện có. Sau thành công chuyển sang nhóm Chờ bàn giao để phân công, rồi xác nhận bàn giao.
- Không tự xuất lúc chủ shop duyệt, không tự bàn giao khi vừa xuất; chặn gửi xuất trùng trên giao diện, giữ kiểm tra trạng thái/CSRF tại server. `/staff/xuat-kho?don=...` cũ chuyển sang màn mới và mở phiếu nhặt nếu đơn còn chờ xuất.

## Bàn giao vận đơn (15/12/2026)

Hoàn thành ngày 15/12/2026 trên phạm vi phần Ngọc (không thay đổi schema/SQL, không tắt trigger hoặc CSRF, bảo toàn các thay đổi quay lại và màn chi tiết vận đơn đang có).

## Luồng và thay đổi chính

- **Luồng mới:** Kho phân công (`created → assigned`) → Kho xác nhận bàn giao (`assigned → handed_over`, ghi `handed_over_at = NOW(3)`) → Nhân viên giao bắt đầu giao (`handed_over → in_transit`, tạo `delivery_attempt`, chuyển đơn `shipped_out → delivering` ở lần giao đầu) → Ghi kết quả (`delivered` / `failed`).
- **Giao lại từ `failed`:** Vẫn cho phép nhân viên được phân công bắt đầu giao lại nếu vận đơn đã có dấu phân công và `handed_over_at` hợp lệ trước đó.
- **API mới:** `POST /api/quan-tri/van-don/{id}/ban-giao`
  - Body bắt buộc: `{nhan_vien_id, phan_cong_luc}` lấy từ bản ghi mà kho đang xác nhận, không tạo lại thời gian bằng JavaScript. ID phải dương, thời gian ISO UTC phải hợp lệ; thiếu/sai trả 400.
  - UPDATE so khớp cả `delivery_staff_id` và `assigned_at` với body. Nếu đã đổi phân công (kể cả đổi về cùng người với mốc mới), trả 409 và yêu cầu tải lại/xác nhận lại. Điều kiện nằm trong UPDATE để không lọt thay đổi đồng thời giữa lúc đọc và ghi.
  - Quyền trong `BaoMatConfig`: `SHOP_OWNER`, `STAFF`, `WAREHOUSE_STAFF` (chặn `CUSTOMER`, `DELIVERY_STAFF`, `FIELD_STAFF`, `ADMIN`, `FARM_OWNER` trả 403).
  - Câu `UPDATE` có điều kiện kiểm tra `status_code = 'assigned'`, `delivery_staff_id IS NOT NULL`, `assigned_at IS NOT NULL`, `handed_over_at IS NULL`; không đổi người giao/`assigned_at`, không ghi đè mốc đã có; kiểm tra số dòng cập nhật (không tồn tại 404, sai trạng thái hoặc trùng 409).
- **`GiaoHangService.start()`:** Bỏ gọi `markHandedOver()`; chỉ cho phép từ `handed_over` hoặc `failed` (có `ban_giao_luc` và `phan_cong_luc` hợp lệ) của chính người giao; chặn `assigned` (409); kiểm tra kết quả `startDelivery(...)` trước khi gọi `startAttempt(...)`; mọi thao tác nằm trong `@Transactional`.
- **Giao diện:**
  - `/staff/giao-hang` (`static/js/staff/giao-hang.js`): thêm trạng thái `Đã bàn giao`, lọc trạng thái `handed_over`, hiện nút `Xác nhận bàn giao` khi đủ điều kiện, xác nhận qua `#ngocModal`, khóa nút khi gửi qua `postJson()`, tải lại danh sách và báo lỗi qua `toast`.
  - `/field-staff/giao-hang` (`static/js/field-staff/giao-hang.js`): `assigned` hiển thị `Chờ kho bàn giao` và ẩn nút bắt đầu; `handed_over` hiện `Bắt đầu giao`; `failed` giữ `Giao lại`; `in_transit` giữ `Giao thành công` / `Giao thất bại`.
  - Chi tiết (`static/js/shared/giao-hang-chi-tiet.js`): dùng lại hiển thị trạng thái `Đã bàn giao`, `Bàn giao lúc`, nút `Xem chi tiết`, `Quay lại danh sách` và lịch sử giao.

## Phạm vi chưa làm trong task này

- Hẹn giao lại (`rescheduled`), phân công/bàn giao lại sau thất bại, xác nhận COD thực thu, hoàn kho và khiếu nại.

## Kiểm tra sau sửa xác nhận cũ (15/12/2026)

- `mvn -o verify`: 157 test qua; `node --test src/test/js/giao-hang-ui.test.cjs src/test/js/giao-hang-chi-tiet.test.cjs`: 9 test qua.
- DB fixture kiểm A đổi B và A đổi B rồi về A với mốc phân công mới: hộp cũ nhận 409, chưa ghi bàn giao; tải đúng phân công mới thì bàn giao được. Các fixture rollback sau test.
- HTTP thật: thiếu/sai payload nhận 400; mốc cũ nhận 409. Đối chiếu trước/sau xác nhận vận đơn mẫu vẫn giữ trạng thái, người giao, mốc phân công và chưa có mốc bàn giao.
- Client gọi endpoint cũ không có body cần tải lại script mới để gửi snapshot phân công. Không cho phép server tự điền snapshot hiện tại vì sẽ bỏ qua việc kiểm phân công mà kho đang xác nhận.

## Cách thử nhanh trên ứng dụng

1. Đăng nhập tài khoản kho (`staff@freshfruit.test` / `FreshFruit@123`) tại `/staff/giao-hang`:
   - Tìm vận đơn `created`, phân công cho `giaohang@freshfruit.test` → trạng thái `Đã phân công`, xuất hiện nút `Xác nhận bàn giao`.
2. Đăng nhập tài khoản giao hàng (`giaohang@freshfruit.test` / `FreshFruit@123`) tại `/field-staff/giao-hang` (trình duyệt/phiên khác):
   - Trước khi kho bàn giao: vận đơn `assigned` hiển thị `Chờ kho bàn giao`, không có nút `Bắt đầu giao`.
3. Quay lại phiên kho ở `/staff/giao-hang`:
   - Bấm `Xác nhận bàn giao` → xác nhận trong hộp thoại → trạng thái chuyển `Đã bàn giao`, có mốc `Bàn giao lúc` theo giờ Việt Nam, không còn chọn đổi nhân viên; bấm `Xem chi tiết` để kiểm tra mốc bàn giao và nút `Quay lại danh sách`.
4. Tải lại `/field-staff/giao-hang`:
   - Vận đơn chuyển `Đã bàn giao` và hiện nút `Bắt đầu giao` → bấm để chuyển `Đang giao`, sau đó ghi thành công/thất bại như luồng hiện có.
