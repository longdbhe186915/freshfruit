# Feature: Kho: phiếu mua, lô hàng, tồn kho, phiếu kho

Status: Draft | Author: TanPTH | Reviewer: Tấn (chủ package `inventory`) | Màn: nhập hàng, lô, tồn kho, phiếu kho, tổng quan kho

## 1. Bối cảnh

Nhân viên kho cần ghi hàng nhập, kiểm chất lượng, đóng gói thành SKU bán được và ghi hao hụt, hủy, điều chỉnh. Mọi số tồn lấy từ sổ kho của DB (`stock_documents`, `stock_document_lines`, view `v_stock_by_lot_variant`); code không giữ cột tồn. Spec này viết bổ sung sau khi code đã làm xong, để duyệt cùng PR.

## 2. Acceptance Criteria

- WHEN nhân viên lập phiếu mua có nhà cung cấp đang hoạt động và ít nhất một dòng THE SYSTEM SHALL tạo phiếu `PM-yyMMdd-XXXXXX` và các dòng, chưa sinh lô.
- IF hạn dùng không sau ngày thu hoạch, hoặc ngày thu hoạch ở tương lai THEN THE SYSTEM SHALL từ chối (HTTP 400, `field` = `dong[i].han_dung` hoặc `dong[i].ngay_thu_hoach`).
- WHEN nhân viên kiểm chất lượng một dòng chưa kiểm THE SYSTEM SHALL ghi kg đạt, kg không đạt một lần duy nhất và, nếu kg đạt lớn hơn 0, sinh một lô trạng thái `passed` với giá nhập lấy từ dòng phiếu và `qr_code` = `FF-<mã lô>`.
- IF kg đạt cộng kg không đạt vượt khối lượng nhập, hoặc có kg không đạt mà thiếu lý do THEN THE SYSTEM SHALL từ chối (HTTP 400).
- IF dòng đã kiểm hoặc không tồn tại THEN THE SYSTEM SHALL trả HTTP 409.
- WHEN chủ shop nhập giá nhập cho lô thu hoạch chưa có giá THE SYSTEM SHALL ghi giá một lần; lô đã có giá hoặc lô mua ngoài trả HTTP 409.
- WHEN nhân viên lập phiếu đóng gói THE SYSTEM SHALL ghi `quantity_delta` = số gói, `kg_delta` = số gói × kg mỗi gói, giá vốn = giá nhập mỗi kg × kg mỗi gói.
- IF lô không ở trạng thái `passed`, SKU khác sản phẩm của lô, hoặc kg đóng vượt kg còn lại của lô THEN THE SYSTEM SHALL từ chối (HTTP 400 hoặc 409) và không ghi phiếu.
- WHEN lập phiếu hao hụt THE SYSTEM SHALL ghi `kg_delta` âm, không gắn SKU, bắt buộc có lý do; vượt kg còn lại bị từ chối.
- WHEN lập phiếu hủy THE SYSTEM SHALL ghi số lượng âm, bắt buộc có lý do, không vượt tồn khả dụng (tồn thực tế trừ đang giữ).
- WHEN lập phiếu điều chỉnh THE SYSTEM SHALL ghi chênh lệch giữa số đếm và tồn thực tế, bắt buộc có lý do; số đếm trùng tồn hoặc thấp hơn số đang giữ bị từ chối.
- THE SYSTEM SHALL không sửa, không xóa phiếu kho đã lập (trigger DB chặn).
- WHEN gọi tác vụ khóa lô hết hạn THE SYSTEM SHALL khóa các lô quá hạn dùng và trả số lô đã khóa.

## 3. API

Ghi ở `docs/api/CRMS-API.md`, mục "Kho, đóng gói, xuất kho": GET và POST `/api/quan-tri/phieu-mua`, GET `/phieu-mua/{id}`, PATCH `/phieu-mua/dong/{id}`, GET `/lo`, `/lo/{id}`, `/lo/{id}/tem?sku_id=`, PATCH `/lo/{id}`, POST `/tac-vu/khoa-lo-het-han`, GET `/ton-kho`, `/ton-kho/tong-quan`, GET và POST `/phieu-kho`, GET `/phieu-kho/{id}`. Mã lỗi: 400 dữ liệu sai, 403 sai quyền, 404 không có, 409 xung đột trạng thái.

Quyền: GET dành cho chủ shop và nhân viên kho. POST `/phieu-mua`, `/phieu-kho`, PATCH `/phieu-mua/dong/*` cho cả hai vai. PATCH `/lo/{id}` và khóa lô chỉ chủ shop.

Phân vai trên giao diện: nhân viên kho làm thao tác kho hằng ngày (nhập, kiểm, đóng gói, hao hụt, hủy). Chủ shop xem toàn bộ, điều chỉnh tồn, sửa giá nhập và khóa lô; màn của chủ shop ẩn nút đóng gói, hao hụt, hủy. Đây là ẩn nút, không phải chặn quyền: `POST /phieu-kho` vẫn nhận chủ shop ở mọi loại phiếu. Muốn chặn ở backend thì phải sửa spec và báo chủ feature kho.

## 4. Dữ liệu

- Ghi: `purchase_receipts`, `purchase_receipt_lines`, `lots`, `stock_documents`, `stock_document_lines`. Đọc: `suppliers`, `products`, `product_variants`, view `v_stock_by_lot_variant`, hàm `fn_lot_*`.
- Không đổi schema. Lô chỉ được tạo sau khi dòng phiếu có kg đạt (trigger DB), nên lô sinh lúc kiểm chất lượng, không phải lúc lập phiếu.
- Mỗi thao tác là một transaction. Service kiểm trước để báo lỗi rõ; trigger DB (`STOCK_INSUFFICIENT`, `PACK_EXCEEDS_LOT`, `LOT_BLOCKED`, `REASON_REQUIRED`) là lớp chặn cuối.

## 5. Gọi sang người khác

Không gọi. Người khác gọi vào: đặt đơn ghi phiếu `reserve`, `release`, `issue` (xem `feat-dat-hang`, `feat-giao-hang`) trên cùng sổ kho.

## 6. Trường hợp biên

- Hai người kiểm cùng một dòng: lần hai trả 409.
- Hai phiếu đóng gói cùng lúc vượt kg lô: trigger DB chặn phiếu sau.
- Lô chưa có giá nhập: không đóng gói được (`LOT_NO_COST`).
- Lô hết hạn mà còn tồn: hiện cờ cần hủy, nhân viên lập phiếu hủy.

## 7. Ngoài phạm vi

Ảnh mã QR của tem (cần thêm thư viện vào `pom.xml`), hoàn hàng nhập kho, kiểm kê (`stocktakes`), mùa vụ và canh tác, tự khóa lô theo lịch, `lo/lich-su-khoa`.

## 8. Câu hỏi còn mở

- Q1 (trùng `shared_context.md` Q1): hàm giữ và nhả hàng của Tấn nhận tham số gì. Hiện đặt đơn tự ghi phiếu `reserve` và `release` qua `DonHangRepository`, chưa gọi hàm của Tấn. Người trả lời: Tấn.
