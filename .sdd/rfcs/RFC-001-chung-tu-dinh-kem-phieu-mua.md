# RFC-001: Link Drive hợp đồng và chứng từ nhà cung cấp

Status: Proposed (chờ nhóm duyệt, chưa sửa schema) | Ngày: 2026-12-15 | Người đề xuất: TanPTH

Nội dung đầy đủ nằm ở `docs/DB/de-xuat-sua-db-chung-tu-nha-cung-cap.md`. File này chỉ giữ tóm tắt để không có hai bản mâu thuẫn.

## Tóm tắt

Chỉ thêm cột, không thêm bảng, không thêm dòng `lookup_values`. Mỗi nơi lưu một link Drive:

- `suppliers.contract_url varchar(500)?`, `contract_signed_on date?`, `contract_valid_to date?`: link hợp đồng, ngày ký, hiệu lực.
- `purchase_receipts.document_url varchar(500)?`: link chứng từ của phiếu, thay cho việc ghi link vào `note`.
- `purchase_receipts.supplier_delivered_on date?`: ngày nhà cung cấp giao hàng.

## Hiện trạng đang chạy (không đổi schema)

Link chứng từ của phiếu mua ghi vào `purchase_receipts.note`, mỗi dòng một link https, tối đa 5. Nhân viên nhập ở `/staff/nhap-hang`, chủ shop xem trong Lịch sử mua của màn Nhà cung cấp. Hợp đồng nhà cung cấp chưa có chỗ lưu.
