# Feature: Gắn sản phẩm với nhà cung cấp
Status: Draft (chờ thành viên khác duyệt) | Author: Tấn | Màn: shop-owner/catalog/nha-cung-cap, shop-owner/purchase/nhap-hang, staff/purchase

## User Story
As a chủ shop, I want gắn cố định từng sản phẩm với một nhà cung cấp so that phiếu mua chỉ nhập đúng sản phẩm mà nhà cung cấp đó giao.

## Quy tắc
- Một sản phẩm có tối đa một nhà cung cấp. Một nhà cung cấp có nhiều sản phẩm.
- Sản phẩm chưa gắn nhà cung cấp thì không nhập được qua phiếu mua.
- Gắn và sửa chỉ ở trang nhà cung cấp, chỉ chủ shop. Nhân viên kho chỉ xem.

## Acceptance Criteria
- WHEN chủ shop mở nhà cung cấp THE SYSTEM SHALL hiện danh sách sản phẩm đã gắn và cho thêm/bỏ sản phẩm.
- WHEN chủ shop gắn sản phẩm đang thuộc nhà cung cấp khác THE SYSTEM SHALL báo rõ nhà cung cấp hiện tại và chuyển sản phẩm sang nhà cung cấp này sau khi xác nhận.
- WHEN bỏ hoặc chuyển sản phẩm đã từng có dòng phiếu mua (da_nhap) THE SYSTEM SHALL trả 409: đã nhập thì nhà cung cấp cố định, không sửa nữa. Sản phẩm chưa từng nhập vẫn sửa tự do. Sản phẩm cũ chưa gắn mà đã từng nhập vẫn gắn được một lần.
- WHEN gắn sản phẩm không thuộc shop hoặc nhà cung cấp không thuộc shop THE SYSTEM SHALL trả 404.
- WHEN lập phiếu mua THE SYSTEM SHALL cho chọn nhà cung cấp trước; ô sản phẩm chỉ liệt kê sản phẩm đã gắn với nhà cung cấp đó (chưa chọn nhà cung cấp thì chưa có sản phẩm để chọn).
- WHEN đổi nhà cung cấp khi đã chọn sản phẩm THE SYSTEM SHALL hỏi xác nhận rồi bỏ các sản phẩm đã chọn.
- WHEN POST phiếu mua có dòng không thuộc `ncc_id` (hoặc sản phẩm chưa gắn) THE SYSTEM SHALL trả 400 lỗi ở `dong[i].san_pham_id`, dù giao diện đã lọc.
- WHEN nhân viên kho gọi gắn/bỏ sản phẩm THE SYSTEM SHALL trả 403; GET danh sách thì được.
- Phiếu mua đã tạo trước đây giữ nguyên, không kiểm lại.

## Ghi chú
- API (cần thêm vào `docs/api/CRMS-API.md` trước khi code):
  - GET `/api/quan-tri/nha-cung-cap/{id}/san-pham` (chủ shop, nhân viên kho): `[{id, ten}]`.
  - PUT `/api/quan-tri/nha-cung-cap/{id}/san-pham` (chủ shop): `{san_pham_ids:[...]}` thay toàn bộ tập sản phẩm của nhà cung cấp.
  - GET `/api/quan-tri/nha-cung-cap/san-pham` (thay cho thêm trường vào GET /san-pham): mọi sản phẩm `{id, ten, ncc_id, ten_ncc, da_nhap}`.
  - POST `/api/quan-tri/phieu-mua`: thêm kiểm sản phẩm thuộc `ncc_id`.
- Bảng: ghi `products.supplier_id` (cột mới, NULL, FK `suppliers.id`, không thêm bảng); đọc `purchase_receipt_lines`.
- DB: migration `tools/db/<ngày>-product-supplier.sql` + `UpdateProductSupplier.java` chạy lại được; cập nhật `docs/DB/database.md`, `HUONG-DAN-IMPORT-SCHEMA.md`. Không tự chạy lên Railway khi chưa nhóm xác nhận.
- Dữ liệu cũ: sản phẩm hiện có `supplier_id` NULL, chủ shop gắn tay.

## Đã chốt (17/12/2026)
- Đã nhập hàng từ nhà cung cấp thì không sửa nữa (bỏ, chuyển đều bị chặn).
- Luồng nhập hàng: chọn nhà cung cấp trước, sản phẩm lọc theo nhà cung cấp (đổi ý ngày 17/12/2026, thay cho "chọn sản phẩm trước"). Đổi nhà cung cấp thì bỏ sản phẩm đã chọn sau khi xác nhận.
- Giao diện nhân viên kho chưa có trang nhà cung cấp; nhân viên kho xem qua GET API. Thêm trang khi nhóm cần.
