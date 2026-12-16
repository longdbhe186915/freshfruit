# Quy tắc tính báo cáo doanh thu và lãi/lỗ gộp (`/shop-owner/doanh-thu`)

Tài liệu mô tả nguồn dữ liệu, công thức `BigDecimal`, múi giờ và cách kiểm tra đang triển khai cho `GET /api/quan-tri/doanh-thu` (quyền `SHOP_OWNER`, khóa theo `shop_id` của tài khoản đang đăng nhập).

## 1. Múi giờ và ngày báo cáo (`Asia/Ho_Chi_Minh`)

Mọi cột `DATETIME(3)` trong DB lưu giờ UTC; tham số `tu` (`tu_ngay`) và `den` (`den_ngay`) của giao diện được hiểu là ngày lịch theo múi giờ Việt Nam `[00:00:00 VN ngày tu, 00:00:00 VN ngày den + 1)` đổi sang UTC để lọc:

- **Bán hàng (doanh thu hàng & giá vốn hàng bán):** thời điểm đơn chuyển sang `delivered` lần đầu tiên (`MIN(order_status_history.changed_at)` với `to_code = 'delivered'`). Đơn chuyển từ `delivered` sang `completed` giữ nguyên mốc giao đầu tiên, không ghi nhận thêm doanh thu lần hai.
- **Hoàn tiền:** `order_refunds.completed_at` cho các phiếu `completed`; phiếu `approved` được tách riêng ở mục `Chờ hoàn` (`approved_at < mốc cuối kỳ`).
- **Tổn thất kho (`disposal`, `loss`):** `stock_documents.created_at`.
- **Hàng đạt nhận lại & tổn thất nhận hoàn:** `shipment_returns.received_at`.

## 2. Nguồn giá vốn và kiểm soát dữ liệu

- Công thức chuẩn cho 1 đơn vị bán (kể cả gói theo gram như `500g`):
  `Giá vốn mỗi gói = ROUND(lots.unit_cost_per_kg * product_variants.quantity * weight_units.factor_to_kg, 2)`
- Đã thống nhất cùng công thức ở đóng gói (`OrderRepository.insertPackLine`), giữ/nhả/xuất (`OrderRepository.insertDocLine`), hủy/điều chỉnh kho (`InventoryService.perUnit`), và nhận hoàn từ phiếu xuất (`ReturnToStockRepository.lines` -> `InventoryService.nhanHoan`).
- Khi lập báo cáo lấy `stock_document_lines.unit_cost_snapshot` đã chốt theo đúng lô. Ngoại lệ đối soát lỗi lịch sử g/kg: chỉ khi đơn vị g/hệ số 0.001, snapshot khớp chính xác công thức lỗi thiếu hệ số, và có phiếu packing cùng shop/lô/SKU trước đó ghi đúng giá vốn chuẩn, dùng giá đối soát cho báo cáo và nhận hoàn. Không ghi đè snapshot, không sửa trigger. API công khai giá gốc và giá đối soát trong `canh_bao.gia_von_da_doi_soat`; giao diện có mục mở rộng để xem từng dòng. Sai lệch khác vẫn được cảnh báo, không tự suy đoán.
- Nếu phát hiện thiếu giá vốn (`unit_cost_snapshot <= 0`, `lots.unit_cost_per_kg IS NULL`, đơn đã giao nhưng thiếu dòng `issue`) hoặc nghi sai (`|unit_cost_snapshot - ROUND(unit_cost_per_kg * quantity * factor_to_kg, 2)| > 0.05` trên dữ liệu lịch sử trước khi sửa `insertDocLine`), hệ thống **không mặc định về 0** mà bật cảnh báo **`Chưa đủ dữ liệu giá vốn`** kèm danh sách chứng từ/lô/SKU bị ảnh hưởng.

## 3. Doanh thu, hoàn tiền, giá vốn và tổn thất

1. **Doanh thu hàng bán đã ghi nhận (`doanh_thu_hang`):**
   - Tính từ `order_items.net_paid_snapshot` (đã trừ `voucher_discount` và `points_discount` theo quy tắc chia khi đặt đơn, **không gồm** `ship_fee_snapshot`) của đơn `delivered`/`completed`.
   - Đơn `online` đã trả tiền nhưng chưa giao (`pending_confirm`, `confirmed`, `picking`, `shipped_out`, `delivering`, `delivery_failed`), hoặc đơn hủy/từ chối trước khi giao: **doanh thu hàng bán = 0**.
2. **Hoàn tiền (`order_refunds` — không cộng trùng với `complaints`):**
   - Chỉ lấy từ `order_refunds`. Bảng `complaints`/`complaint_items` chỉ dùng để phân bổ phần hoàn tiền hàng theo từng dòng khiếu nại.
   - Chỉ phiếu `completed` tính vào `Tiền thực hoàn` và giảm doanh thu. Phiếu `approved` hiển thị ở `Chờ hoàn` và tính thêm `Lãi gộp dự kiến sau chờ hoàn`.
   - **Đơn đã giao (`delivered`/`completed`):** tách phần hoàn tiền hàng `hoan_tien_hang = MIN(r.amount, tong_net_paid_cua_don)` và phần hoàn phí ship `phi_ship_hoan = r.amount - hoan_tien_hang`. Phần `hoan_tien_hang` làm giảm `Doanh thu thuần`.
   - **Đơn chưa từng giao (`cancelled`, `rejected`, `returned`/`delivery_failed` chưa có mốc `delivered`):** chỉ tính vào dòng tiền `Tiền thực hoàn` (và trừ khỏi `Khách trả trước chưa giao` / tách `phi_ship_hoan`), **không làm doanh thu bán hàng âm**.
   - **Hoàn khác ngày/tháng bán:** giảm trừ vào ngày/kỳ `completed_at`. Nếu kỳ lọc chỉ có hoàn của đơn kỳ trước nên `doanh_thu_thuan < 0`, API trả cờ giải thích rõ nguyên nhân.
   - **Phân bổ hoàn tiền khiếu nại theo SKU/combo:** dựa theo trọng số `oi.net_paid_snapshot * ci.quantity / oi.quantity` của `complaint_items`, chia theo phương pháp phần dư lớn nhất (scale `0.01`) để tổng chi tiết khớp tuyệt đối `hoan_tien_hang`. Nếu không có `complaint_items` đủ xác định khi đơn có nhiều dòng khác nhau, đưa vào dòng **`Chưa phân bổ`**.
3. **Giá vốn hàng bán (`gia_von`) & Tổn thất hàng (`ton_that_hang`):**
   - **Hàng đã giao:** `SUM((-issue.quantity_delta) * issue.unit_cost_snapshot)` của các đơn giao thành công trong kỳ. Combo được phân bổ giá vốn từ các phiếu xuất thành phần đúng một lần vào đúng dòng combo (không tính trùng vừa ở SKU vừa ở combo).
   - **Khách khiếu nại được hoàn tiền nhưng không nhập lại kho:** giữ nguyên `gia_von` và giảm `doanh_thu_thuan`; **không** cộng thêm chính phần giá vốn đó vào `ton_that_hang` lần thứ hai.
   - **Đơn giao thất bại hoàn hàng về kho (`shipment_returns`):** không có doanh thu bán hàng, không có giá vốn hàng bán cuối cùng; phần hàng đạt (`dat`) nhập lại tồn theo giá vốn gốc (`return_in`, ghi nhận chỉ số tham khảo `Hàng đạt nhập hoàn`); phần không thu hồi được `MAX(0, da_xuat - dat)` (`hong + thieu`) tính vào `Tổn thất hoàn kho` theo đơn giá vốn trên phiếu xuất gốc. Khi mọi hàng đều hỏng (`dat = 0`), hệ thống không sinh `stock_documents(return_in)` nhưng vẫn tính đủ tổn thất từ `shipment_returns`.
   - **Đơn đang vận chuyển (`created`, `assigned`, `handed_over`, `in_transit`, `failed`, `rescheduled`, `returning`):** theo dõi riêng ở chỉ số `Hàng đang đi giao / chờ hoàn kho`, không coi toàn bộ là tổn thất.
   - **Hao hụt / hủy trong kho:** `disposal` tính `ABS(quantity_delta) * unit_cost_snapshot`; `loss` hàng thô tính `ROUND(ABS(kg_delta) * unit_cost_snapshot, 2)`.
   - **Loại trừ:** `reserve`, `release`, `packing`, `adjustment`, và `expiry_lock` (khóa lô hết hạn chưa lập phiếu `disposal`/`loss` chỉ cảnh báo tham khảo, không cộng vào tổn thất để tránh tính trùng khi hủy).
4. **Công thức tổng hợp:**
   - `Doanh thu thuần = Doanh thu hàng bán − Hoàn tiền hàng (đơn đã giao)`
   - `Lãi/lỗ gộp sau tổn thất = Doanh thu thuần − Giá vốn hàng bán − Tổn thất hàng`
   - Luôn hiển thị lưu ý: **`Chưa bao gồm chi phí vận hành và chi phí giao hàng thực tế`**.

## 4. Khối dòng tiền và phí giao hàng (tách riêng)

- **Tiền thực thu trong kỳ:** COD (`delivery_attempts.result_code = 'success'` trong kỳ, đơn COD) + Online xác thực (`payment_transactions.status_code = 'success'`, `exception_code IS NULL`, có `signature_valid = 1` hoặc dấu mô phỏng FreshFruit Pay hợp lệ) trong kỳ.
- **Tiền thực hoàn trong kỳ:** tổng `order_refunds` `completed` trong kỳ.
- **Chờ hoàn:** tổng `order_refunds` `approved` tính tới cuối kỳ (tách rõ phần đơn đã giao và đơn chưa giao).
- **Khách trả trước chưa giao:** các đơn `online` đã thu tiền hợp lệ (`payment_status_code = 'paid'`), chưa giao thành công tính tới cuối kỳ, trừ đi phần đã hoàn thành chuyển trả nếu có.
- **Phí vận chuyển:** tách riêng `Phí ship thu (đơn giao)`, `Phí ship thực thu (dòng tiền)`, `Phí ship hoàn` và chênh lệch thuần; không gọi là lợi nhuận giao hàng.

## 5. Giới hạn dữ liệu lịch sử trên DB dùng chung (kiểm tra chỉ đọc 16/12/2026)

- Trước khi sửa `OrderRepository.insertDocLine()`, hệ thống cũ bỏ quên `weight_units.factor_to_kg`, làm 5 SKU `500g` bị nhân giá vốn gấp `1000` lần trên 11 dòng `issue`, 17 `reserve`, 3 `release` và 1 `return_in`. Đối chiếu chỉ đọc ngày 16/12/2026 xác nhận cả 32 dòng đều có phiếu packing gốc cùng lô/SKU trước đó làm bằng chứng. Báo cáo và nhận hoàn dùng giá đã đối soát, giữ nguyên toàn bộ dữ liệu lịch sử.
- Có **2 lô thu hoạch** trạng thái `passed` chưa nhập `unit_cost_per_kg` (chưa phát sinh xuất bán).
- Có **2 phiếu khiếu nại demo cũ** (`#4` trạng thái `compensating`, `#5` trạng thái `resolved`) được tạo trước khi có bảng `order_refunds` nên không nằm trong `order_refunds`; báo cáo không tự cộng từ `complaints` để tránh lệch nguồn và liệt kê rõ ở cảnh báo dữ liệu cũ.

## 6. Đối chiếu sau khi sửa cách đọc giá vốn (16/12/2026)

API kỳ 10–16/12/2026 trên dữ liệu demo: doanh thu thuần 6.800.000đ, giá vốn hàng bán 2.460.150đ, tổn thất 63.000đ (hoàn kho 52.500đ + hủy/hao hụt 10.500đ), lãi gộp sau tổn thất 4.276.850đ. Hàng đạt nhập hoàn 105.000đ, hàng đang giao/chờ hoàn 1.057.700đ. Chi tiết ngày/sản phẩm khớp tổng. Đối chiếu bản sao trước/sau xác nhận cả 32 dòng giá vốn gốc và trigger DB không thay đổi. Đây là đối soát giá vốn có chứng từ đóng gói làm bằng chứng; không điều chỉnh doanh thu hoặc tạo giao dịch hoàn tiền mới.
