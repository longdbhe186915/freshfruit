# Screen field descriptions: Product and Inventory

Source: the 14 distinct screens in the screenshots (the Categories screen was sent twice).
Format follows the sample: Field Name | Description, grouped by Field Group.
Only what is visible on the screens is described. Database column names, MSG codes and BR codes are not shown on screen, so they are not stated here; fill them in from the SRS.

---

## 1. Categories (Danh mục) - Shop Owner

**Field Group: Header**

| Field Name | Description |
|---|---|
| Danh mục | Title, read-only. |
| Ẩn hiện và thứ tự danh mục trên web | Subtitle, read-only. |
| Số dòng | Text, read-only. Number of categories shown, for example "9 dòng". |
| Thêm danh mục (button) | Opens the add-category form. |

**Field Group: Category list**

| Field Name | Description |
|---|---|
| Tên | Text, read-only. Category name. |
| Số sản phẩm | Number, read-only. Count of products in the category. |
| Hiển thị | Badge, read-only. "Đang hiện" when the category is shown on the web store. |
| Thứ tự | Number, read-only. Display order on the web store. |

**Field Group: Actions (per row)**

| Field Name | Description |
|---|---|
| Sửa (button) | Opens the edit form for the category. |
| Lên (button) | Moves the category one position up and updates Thứ tự. |
| Xuống (button) | Moves the category one position down and updates Thứ tự. |
| Xóa (button) | Red button. Shown only for a category with 0 products. Deletes the category after confirmation. |

---

## 2. Products (Sản phẩm) - Shop Owner

**Field Group: Header and filters**

| Field Name | Description |
|---|---|
| Sản phẩm | Title, read-only. |
| Tìm theo tên | Text input. Filters the list by product name. |
| Mọi danh mục | Dropdown. Filters by category. Default: all categories. |
| Mọi trạng thái | Dropdown. Filters by selling status. Default: all. |
| Số dòng | Text, read-only. Number of products returned, for example "50 dòng". |
| Thêm sản phẩm (button) | Opens the add-product form. |

**Field Group: Product list**

| Field Name | Description |
|---|---|
| ID | Text, read-only. Product id, shown as "#2913". |
| Ảnh | Image, read-only. Product photo; blank when the product has none. |
| Tên | Text, read-only. Product name. |
| Danh mục | Text, read-only. Category of the product. |
| Trạng thái | Badge, read-only. "Đang bán" (green) or "Đã tắt bán" (yellow). |

**Field Group: Actions (per row)**

| Field Name | Description |
|---|---|
| Chi tiết (button) | Opens the product detail. |
| Sửa (button) | Opens the Edit Product dialog (screen 3). |
| Bật bán / Tắt bán (button) | Toggles the selling status. Shows "Bật bán" when the product is off, "Tắt bán" when it is on sale. |
| Xóa (button) | Red button. Deletes the product after confirmation. |

---

## 3. Edit Product dialog (Sửa sản phẩm) - Shop Owner

**Field Group: Product information**

| Field Name | Description |
|---|---|
| Tên sản phẩm | Text input, required. Product name. |
| Danh mục | Dropdown, required. Category of the product. |
| Mô tả | Multi-line text. Product description. |
| Mùa | Check boxes Xuân, Hạ, Thu, Đông. Seasons the product is tagged with; several can be ticked. |
| Ảnh sản phẩm | File chooser. Choose a new image to replace the current one. |

**Field Group: Actions**

| Field Name | Description |
|---|---|
| Lưu (button) | Saves the product and closes the dialog. |
| Hủy (button) | Closes the dialog without saving. |
| Đóng (button) | Closes the dialog. |

---

## 3A. Add Product dialog (Thêm sản phẩm) - Shop Owner

**Field Group: Product information**

| Field Name | Description |
|---|---|
| Tên sản phẩm | Text input, required. Product name. |
| Danh mục | Dropdown, required. Category of the product. Default "Chọn". |
| Mô tả | Multi-line text. Product description. |
| Mùa | Check boxes Xuân, Hạ, Thu, Đông, all unticked by default. Seasons the product is tagged with. |
| Ảnh sản phẩm | File chooser. Hint "Mỗi sản phẩm một ảnh." Only one image per product. |

**Field Group: Actions**

| Field Name | Description |
|---|---|
| Lưu (button) | Validates and saves the product. A new product starts as "Đã tắt bán" until it has a variant and price. |
| Hủy (button) | Closes the dialog without saving. |
| Đóng (button) | Closes the dialog. |

---

## 4. Variants and prices (Biến thể và giá) - Shop Owner

**Field Group: Header and filters**

| Field Name | Description |
|---|---|
| Biến thể và giá | Title, read-only. |
| Đơn vị cân (chỉ xem) | Text, read-only. Weight unit and factor, for example "kg (hệ số 1)". |
| Tìm theo tên sản phẩm hoặc SKU | Text input. Filters the list. |
| Mọi sản phẩm | Dropdown. Filters by product. |
| Mọi trạng thái | Dropdown. Filters by selling status. |
| Số dòng | Text, read-only. Number of variants, for example "37 dòng". |
| Thêm biến thể (button) | Opens the Add Variant dialog (screen 5). |

**Field Group: Variant list**

| Field Name | Description |
|---|---|
| ID | Text, read-only. Variant id. |
| SKU | Text, read-only. Generated code, for example "FF-2893-01". |
| Sản phẩm | Text, read-only. Product the variant belongs to. |
| Biến thể | Text, read-only. Pack size, for example "10 kg", "0,5 kg". |
| Giá bán | Money, read-only. Price of the pack, with the price per kg in brackets. |
| Còn bán được (kg) | Number, read-only. Sellable stock in kg. |
| Trạng thái | Badge, read-only. "Đang bán". |

**Field Group: Actions (per row)**

| Field Name | Description |
|---|---|
| Sửa (button) | Opens the edit dialog for the variant. |
| Lịch sử giá (button) | Shows the price changes of the variant. |
| Ngừng bán (button) | Stops selling the variant. |

---

## 5. Add Variant dialog (Thêm biến thể) - Shop Owner

**Field Group: Variant information**

| Field Name | Description |
|---|---|
| Sản phẩm | Dropdown, required. Product the variant is added to. Default "Chọn". |
| Tên biến thể | Text input, required. Pack size name, for example "1 kg". |
| Đơn vị cân | Dropdown. Weight unit. Default "kg". |
| Giá vốn tối đa/kg (đ) | Money input, optional. Cost ceiling per kg; the selling price cannot be below it. Empty means no limit. |
| Giá bán/kg (đ) | Money input, required. Selling price per kg. |

**Field Group: Actions**

| Field Name | Description |
|---|---|
| Lưu (button) | Validates and saves the variant, generates the SKU. Rejected when the product or price is missing, or the price breaks the cost ceiling. |
| Hủy (button) | Closes the dialog without saving. |
| Đóng (button) | Closes the dialog. |

---

## 6. Suppliers (Nhà cung cấp) - Shop Owner

**Field Group: Header and filters**

| Field Name | Description |
|---|---|
| Nhà cung cấp | Title, read-only. Subtitle "Nhà cung cấp bên ngoài cho phiếu mua". |
| Mọi sản phẩm | Dropdown. Shows only suppliers that supply the chosen product. |
| Tìm theo tên, số điện thoại hoặc địa chỉ | Text input. Filters the list. |
| Mọi trạng thái | Dropdown. Filters by cooperation status. |
| Số dòng | Text, read-only. Number of suppliers, for example "7 dòng". |
| Thêm nhà cung cấp (button) | Opens the Add Supplier dialog (screen 7). |

**Field Group: Supplier list**

| Field Name | Description |
|---|---|
| Tên | Text, read-only. Supplier name. |
| Số điện thoại | Text, read-only. Supplier phone. |
| Địa chỉ | Text, read-only. Supplier address. |
| Số phiếu mua | Number, read-only. Count of purchase slips from this supplier. |
| Lần mua cuối | Date, read-only. Date of the last purchase; "Chưa mua" when none. |
| Hợp đồng | Link and dates. "Xem hợp đồng" opens the contract link; below it the validity period (from - to). |
| Trạng thái | Badge, read-only. "Đang hợp tác" (green) or "Đã ngừng" (yellow). |

**Field Group: Actions (per row)**

| Field Name | Description |
|---|---|
| Sửa (button) | Opens the edit dialog. |
| Sản phẩm (button) | Manages the products this supplier supplies. |
| Lịch sử mua (button) | Shows purchase slips from this supplier. |
| Ngừng hợp tác (button) | Red button. Stops cooperation; shown for suppliers currently cooperating. |
| Hợp tác lại (button) | Resumes cooperation; replaces the stop button for a stopped supplier. |

---

## 7. Add Supplier dialog (Thêm nhà cung cấp) - Shop Owner

**Field Group: Supplier information**

| Field Name | Description |
|---|---|
| Tên | Text input, required. Supplier name. |
| Số điện thoại | Text input, required. Supplier phone. |
| Địa chỉ | Text input. Supplier address. |
| Link hợp đồng (Drive) | Text input. Link to the contract file on Drive. |
| Ngày ký | Date picker (dd/mm/yyyy). Contract signing date. |
| Hiệu lực đến | Date picker (dd/mm/yyyy). Contract end date. |

**Field Group: Actions**

| Field Name | Description |
|---|---|
| Lưu (button) | Saves the supplier with status "Đang hợp tác". |
| Hủy (button) | Closes the dialog without saving. |
| Đóng (button) | Closes the dialog. |

---

## 8. Purchase slips (Nhập hàng) - Shop Owner

**Field Group: Header and filters**

| Field Name | Description |
|---|---|
| Nhập hàng | Title, read-only. Subtitle "Lập phiếu mua, link hợp đồng và theo dõi nhân viên kiểm chất lượng". |
| Mọi nhà cung cấp | Dropdown. Filters by supplier. |
| Từ ngày / Đến ngày | Date pickers. Filter by purchase date range. |
| Số dòng | Text, read-only. Number of slips, for example "6 dòng". |
| Lập phiếu mua (button) | Opens the Create Purchase Slip screen (screen 9). |

**Field Group: Slip list**

| Field Name | Description |
|---|---|
| Mã phiếu | Text, read-only. Slip code, for example "PM-261218-BB9591". |
| Nhà cung cấp | Text, read-only. |
| Ngày nhập | Date, read-only. |
| Tổng tiền | Money, read-only. Total of all lines. |
| Link hợp đồng mua hàng | Link, read-only. "Xem hợp đồng mua bán", or "Chưa có link" when empty. |
| Kiểm chất lượng | Badge, read-only. "Đã kiểm xong" (green) or "Còn N dòng chưa kiểm" (yellow). |
| Chi tiết (button) | Opens the slip detail. |

---

## 9. Create Purchase Slip (Lập phiếu mua) - Shop Owner

**Field Group: General information**

| Field Name | Description |
|---|---|
| Nhà cung cấp | Dropdown, required. Supplier of the slip. Default "Chọn". |
| Hạn giao hàng | Date picker. Expected delivery date. |
| Link hợp đồng mua bán (Drive) | Text input. Link to the purchase contract. |

**Field Group: Line**

| Field Name | Description |
|---|---|
| Sản phẩm | Dropdown, required. Shows "Chọn nhà cung cấp trước" until a supplier is chosen; then lists that supplier's products only. |
| Khối lượng (kg) | Number input, required. Weight ordered. |
| Đơn giá (đ/kg) | Money input, required. Price per kg. |
| Hạn sử dụng | Date picker, required. Expiry date on the slip. |

**Field Group: Actions**

| Field Name | Description |
|---|---|
| Thêm dòng (button) | Adds another product line. |
| Lưu phiếu mua (button) | Validates and saves the slip. The new slip shows "Còn N dòng chưa kiểm". |
| Về danh sách (button) | Returns to the slip list. |

---

## 10. Inventory (Tồn kho) - Staff and Shop Owner

**Field Group: Toolbar**

| Field Name | Description |
|---|---|
| Sắp xếp | Dropdown. Sort order, for example "Tên A-Z". |
| Mở rộng tất cả (button) | Expands every product row. |
| Hiển thị N sản phẩm | Text, read-only. Number of products shown. |

**Field Group: Product row**

| Field Name | Description |
|---|---|
| Sản phẩm và SKU | Image, name, category and SKU. |
| Biến thể / Lô | Text, read-only. Count of variants and lots, for example "0 biến thể · 1 lô". |
| Tồn thực tế | Number, read-only. Physical stock in kg. |
| Đang giữ | Number, read-only. Stock reserved for orders. |
| Khả dụng | Number, read-only. Sellable stock (physical minus reserved). Red when 0. |
| Trạng thái | Badge, read-only. "Đủ hàng" (green) or "Hết hàng" (red). |
| Hạn sử dụng | Text, read-only. "Còn N ngày" from the nearest lot, or "Chưa có lô". |
| Chi tiết (button) | Opens the stock detail of the product. |
| Mũi tên | Expands or collapses the row. |

**Field Group: Expanded area**

| Field Name | Description |
|---|---|
| Biến thể bán | Text, read-only. Variants of the product, for example "1 kg · FF-019-01", or "Chưa có biến thể". |
| Ngưỡng cảnh báo tồn thấp | Text, read-only. Current threshold, or "Chưa đặt". |
| Đặt ngưỡng (button) | Sets the low-stock warning threshold. |
| Lô | Table: lot code (for example "MN-261218-875AB1"), Ngày nhập, Hạn sử dụng, Giá nhập/kg, Nhập ban đầu, Đã bán, Thực tế, Đang giữ, Còn bán được. All read-only. |
| Thông báo | "Sản phẩm chưa có lô hàng nào." when the product has no lot. |

---

## 11. Stock history (Lịch sử tồn kho) - Staff and Shop Owner

**Field Group: Header and filters**

| Field Name | Description |
|---|---|
| Lịch sử tồn kho | Title, read-only. Subtitle lists the change types: đóng gói, giữ hàng, xuất, hủy, hao hụt, điều chỉnh. Read-only screen. |
| Mọi loại phiếu | Dropdown. Filters by slip type. |
| Từ ngày / Đến ngày | Date pickers. Filter by date range. |
| Số dòng | Text, read-only. Number of slips, for example "44 dòng". |

**Field Group: Slip list**

| Field Name | Description |
|---|---|
| Mã phiếu | Text, read-only. Slip code, for example "PK-261218-6A4D95". |
| Loại | Text, read-only. Slip type, for example Đóng gói, Giữ hàng, Xuất, Nhả hàng. |
| Ngày lập | Date, read-only. |
| Người lập | Text, read-only. Person (or customer) who caused the slip. |
| Chi tiết (button) | Opens the lines of the slip. |

---

## 12. Purchase slips for quality check (Nhập hàng) - Warehouse Staff

**Field Group: Header and filters**

| Field Name | Description |
|---|---|
| Nhập hàng | Title, read-only. Subtitle "Đối chiếu hợp đồng, kiểm chất lượng từng dòng và sinh lô". |
| Mọi nhà cung cấp | Dropdown. Filters by supplier. |
| Từ ngày / Đến ngày | Date pickers. Filter by date range. |
| Số dòng | Text, read-only. Number of slips. |

**Field Group: Slip list**

Same columns as screen 8 (Mã phiếu, Nhà cung cấp, Ngày nhập, Tổng tiền, Link hợp đồng mua hàng, Kiểm chất lượng, Chi tiết). There is no "Lập phiếu mua" button on this screen. "Chi tiết" opens the lines to check; each unchecked line opens the Quality Check dialog (screen 13).

---

## 13. Quality Check dialog (Kiểm chất lượng) - Warehouse Staff

**Field Group: Information**

| Field Name | Description |
|---|---|
| Tiêu đề | "Kiểm chất lượng" followed by the product name, for example "Bơ". |
| Khối lượng nhập | Text, read-only. Weight on the slip, for example "100 kg. Chỉ lô đạt mới bán được." |

**Field Group: Check result**

| Field Name | Description |
|---|---|
| Kg đạt | Number input, required. Weight that passed. Only this weight becomes sellable stock. |
| Kg không đạt | Number input. Weight that failed. Default 0. |
| Hạn sử dụng thật (đọc trên hàng) | Date picker, required. Real expiry date read on the goods; prefilled with the slip date. |
| Lý do (phần không đạt, hoặc hạn thật sớm hơn phiếu) | Text input. Required when Kg không đạt is above 0 or the real expiry is earlier than the slip. |

**Field Group: Actions**

| Field Name | Description |
|---|---|
| Lưu (button) | Saves the result and generates the lot (code "MN-yymmdd-XXXXXX") with the passed weight. The line becomes checked; when all lines are checked the slip shows "Đã kiểm xong". Rejected when passed plus failed weight differs from the slip weight, or the reason is missing. |
| Hủy (button) | Closes the dialog without saving. |
| Đóng (button) | Closes the dialog. |

---

## Not verified
- The rules in the Lưu buttons (cost ceiling, weight total, reason required) come from the business rules and existing tests, not from an error message seen on screen.
- Screens that were not in the screenshots (edit category, edit variant, edit supplier, set threshold, slip detail, stock slip detail) are mentioned only as the target of a button.
