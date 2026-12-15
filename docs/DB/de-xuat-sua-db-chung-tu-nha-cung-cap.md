# Đề xuất sửa DB: link Drive hợp đồng và chứng từ nhà cung cấp

Ngày: 2026-12-15 | Người đề xuất: TanPTH | Trạng thái: chờ nhóm duyệt, chưa sửa gì
Người duyệt: Tấn (kho), người giữ database. Theo `AGENTS.md`, agent không tự sửa schema; tài liệu này mô tả điều cần sửa, người giữ DB viết DDL theo cách các bảng hiện có đang làm.

Phạm vi: **chỉ thêm cột vào hai bảng có sẵn** (`suppliers`, `purchase_receipts`). Không thêm bảng, không thêm dòng `lookup_values`, không đổi cột nào đang có.

## 1. Vì sao cần sửa

| Thiếu gì | Đang xử lý tạm thế nào | Hạn chế |
|---|---|---|
| Link hợp đồng với nhà cung cấp | Chưa có chỗ lưu | Chủ shop không đính kèm được |
| Link chứng từ từng lần nhập (hoá đơn, phiếu giao hàng) | Ghi vào `purchase_receipts.note` (mỗi dòng một link, tối đa 5) | `note` là ghi chú chung 500 ký tự, lẫn với ghi chú thường |
| Ngày nhà cung cấp giao hàng | Không có. `receipt_date` là ngày shop lập phiếu | Không đối chiếu được phiếu với hoá đơn hay phiếu giao của nhà cung cấp |
| Hiệu lực hợp đồng | Không có | Không biết hợp đồng ký ngày nào, hết hạn khi nào |

## 2. Yêu cầu sửa

Mỗi nơi lưu **một link Google Drive** (thư mục hoặc file). Các ảnh, trang scan nằm trong thư mục đó, người dùng tự quản lý trên Drive.

### 2.1. `suppliers`: thêm cột

- `contract_url varchar(500)?` — link Drive hợp đồng; NULL = chưa có
- `contract_signed_on date?` — ngày ký; NULL = chưa ghi
- `contract_valid_to date?` — hợp đồng có hiệu lực đến ngày; NULL = không ghi hoặc không thời hạn
- CHECK: `((contract_url is null) or (contract_url like 'https://%'))`
- CHECK: `((contract_signed_on is null) or (contract_valid_to is null) or (contract_valid_to >= contract_signed_on))`

### 2.2. `purchase_receipts`: thêm cột

- `document_url varchar(500)?` — link Drive chứng từ của phiếu (hoá đơn, phiếu giao hàng); NULL = chưa có
- `supplier_delivered_on date?` — ngày nhà cung cấp giao hàng thực tế; NULL = chưa ghi (phiếu cũ). `receipt_date` giữ nguyên nghĩa là ngày shop lập phiếu; không thêm CHECK so sánh hai ngày.
- CHECK: `((document_url is null) or (document_url like 'https://%'))`

## 3. Dữ liệu cũ

- Link đang nằm trong `purchase_receipts.note` chuyển sang `document_url` bằng một lần chạy riêng do người giữ DB thực hiện (phiếu nào có nhiều link thì giữ link đầu, ghi lại số còn lại để xử lý tay), sau đó dừng ghi link vào `note`.
- Cột mới cho phép NULL nên phiếu và nhà cung cấp hiện có không bị ảnh hưởng.
- Chưa bắt buộc có link trước khi kiểm chất lượng: nhà vườn nhỏ thường không có hợp đồng hay hoá đơn.

## 4. Phía ứng dụng (TanPTH làm sau khi DB sửa xong)

1. Cập nhật `docs/DB/database.md` mục 8 (người giữ DB).
2. Viết endpoint vào `docs/api/CRMS-API.md` trước khi code:
   - `PATCH /api/quan-tri/nha-cung-cap/{id}` nhận thêm `hop_dong_url`, `ngay_ky`, `het_han` (chủ shop).
   - `PUT /api/quan-tri/phieu-mua/{id}/chung-tu` thân `{url}` ghi vào `document_url`; `POST /phieu-mua` nhận thêm `ngay_ncc_giao`.
3. Màn:
   - `shop-owner/nha-cung-cap.js`: ô "Link hợp đồng (Drive)", ngày ký, hiệu lực; bảng có cột Hợp đồng bấm mở link.
   - `staff/nhap-hang.js`: ô "Link chứng từ (Drive)" và ô "Ngày nhà cung cấp giao" trong form lập phiếu.
   - Lịch sử mua của nhà cung cấp hiện ngày giao và link chứng từ.
4. Test: quyền (chủ shop ghi hợp đồng, nhân viên ghi chứng từ), kiểm link `https://`, kiểm `contract_valid_to >= contract_signed_on`.

## 5. Đánh đổi

- **Ưu:** đơn giản nhất: vài cột chữ và ngày, không JSON, không bảng. Người dùng quản lý nhiều file trong một thư mục Drive.
- **Nhược:**
  - Mỗi nơi chỉ một link, chỉ một ngày ký và một ngày hết hạn; muốn nhiều hợp đồng riêng thì phải gộp vào cùng thư mục Drive.
  - Link ngoài có thể hỏng, đổi quyền hoặc bị xoá; hệ thống chỉ lưu link, không kiểm còn mở được.
  - Hệ thống không biết bên trong thư mục có gì, nên không hiện được ảnh hay đếm số tệp.

## 6. Câu hỏi để nhóm chốt

1. Một nhà cung cấp có cần nhiều hợp đồng với ngày ký, hết hạn riêng không? Nếu có, cột một bộ là không đủ.
2. Chủ shop có được ghi link chứng từ phiếu mua trên giao diện không (hiện chỉ nhân viên nhập hàng)?
3. Có cần cảnh báo hợp đồng sắp hết hạn (`contract_valid_to`) trên màn Nhà cung cấp không?
4. Mức tối thiểu để dùng được: `suppliers.contract_url` và `purchase_receipts.document_url`. Các cột ngày duyệt riêng được.

## 7. Phương án đã loại

- Thêm bảng riêng cho tài liệu: nhóm không muốn thêm bảng.
- Mảng JSON URL ảnh (kiểu `photos`) hoặc JSON đối tượng có loại, số, ngày: không cần khi người dùng chỉ dán một link Drive.
- Tải file lên thư mục `uploads/`: file nằm trên từng máy, DB thì dùng chung nên người khác không thấy.
- Mượn `app_settings`: không có khoá ngoại tới nhà cung cấp, dễ mồ côi.
