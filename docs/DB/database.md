# CRMS – Mô tả database cho agent viết code

Nguồn: `crms-swp-simplified.sql` (MySQL 8.0.16+, schema `crms_swp`, 53 bảng). File SQL là chuẩn: nếu tài liệu này khác SQL thì theo SQL và báo lại.

## 0. Quy tắc bắt buộc cho agent

- **KHÔNG sửa database trực tiếp.** Không chạy `CREATE`, `ALTER`, `DROP`, `TRUNCATE`; không tự `INSERT`, `UPDATE`, `DELETE` bằng công cụ database; không sửa file `.sql`.
- Chỉ viết code ứng dụng đọc/ghi qua lớp service.
- Thiếu cột, thiếu bảng hoặc ràng buộc chặn nghiệp vụ: **dừng, báo người dùng**, không tự sửa schema và không lách ràng buộc.
- Spring/JPA: không bật `ddl-auto=update` hay `create`; dùng `validate` hoặc `none`.

## 1. Quy ước chung

| Chủ đề | Quy ước |
|---|---|
| Khóa chính | `id BIGINT UNSIGNED AUTO_INCREMENT`; bảng nối dùng khóa ghép |
| Thời gian | `created_at`, `updated_at` do DB tự điền (không ghi trong mục 8). `DATETIME(3)` lưu UTC: kết nối phải đặt `time_zone='+00:00'` |
| Tiền / khối lượng | `DECIMAL(15,2)` VND / `DECIMAL(12,3)` kg. Dùng `BigDecimal` |
| Trạng thái, loại | Cột `<x>_code` + cột sinh `<x>_lk`, FK ghép tới `lookup_values(type_code, code)` |
| Cột sinh | `*_lk`, `*_guard`, `parent_key`: **chỉ đọc** (`insertable=false, updatable=false`) |
| `*_guard` | Ép duy nhất có điều kiện: một địa chỉ mặc định, một ảnh chính, một đề xuất thu hoạch đang chờ... |
| Ảnh | Cột JSON là mảng URL (`photos`, `proof_photos`) |
| Xóa | Phần lớn FK là `RESTRICT`. Dùng trạng thái/`is_active` thay vì xóa |
| Giá trị tính | Không lưu tổng tiền, tồn kho, số dư điểm. Đọc từ view (mục 5) |

## 2. Các module

| Module | Bảng |
|---|---|
| Tài khoản, cấu hình | shops, lookup_values, users, roles, user_roles, auth_tokens, app_settings |
| Địa chỉ, vùng giao | delivery_zones, delivery_slots, addresses |
| Danh mục, sản phẩm | categories, plant_types, weight_units, products, product_images, product_seasons, product_variants, variant_prices |
| Mua hàng, kho | suppliers, purchase_receipts, purchase_receipt_lines, lots, stock_documents, stock_document_lines |
| Khuyến mãi, điểm | vouchers, customer_vouchers, combos, combo_items, campaigns, campaign_products, loyalty_transactions |
| Giỏ, đơn, thanh toán | carts, cart_items, orders, order_items, order_status_history, payment_transactions |
| Trang trại | greenhouses, plant_varieties, cultivation_procedures, procedure_stages, crop_cycles, farm_records, harvest_proposals, harvests, handovers |
| Giao hàng, hậu mãi | shipments, delivery_attempts, complaints, complaint_items, complaint_events, reviews |
| Thông báo | notifications |

## 3. Luồng chính

Database **không** kiểm soát việc chuyển trạng thái và phân quyền; service phải làm. Thứ tự dưới đây suy ra từ dữ liệu danh mục và file API, nhóm cần xác nhận.

### 3.1 Mua ngoài → nhập tồn
1. `purchase_receipts` + `purchase_receipt_lines`.
2. Kiểm hàng: điền cùng lúc `passed_kg`, `failed_kg`, `checked_by`, `checked_at`; có hàng loại thì bắt buộc `fail_reason`.
3. Tạo `lots` (`source_code='purchased'`, `purchase_line_id`, `accepted_kg <= passed_kg`, đúng `product_id`).
4. Đóng gói: phiếu `packing`. Lô phải có `unit_cost_per_kg` và không ở trạng thái bị chặn.

### 3.2 Trồng → thu hoạch → nhập kho
1. `crop_cycles` (nhà kính, giống, quy trình) → duyệt (`approved_by`, `approved_at`).
2. Ghi `farm_records` (`log`, `condition`, `incident`, `incident_action`).
3. `harvest_proposals` → quyết định `approved`/`rejected`.
4. Trong một transaction: tạo `lots` (`source_code='harvested'`) rồi `harvests` (`lot_id` bắt buộc).
5. `handovers`: giao (`handed_*`), kho nhận (`received_*`).
6. Farm Owner chốt `lots.unit_cost_per_kg` trước khi bàn giao lô thu hoạch.

### 3.3 Bán hàng
1. `carts`/`cart_items`: giỏ có **hoặc** `user_id` **hoặc** `guest_token`.
2. Đặt đơn: `orders` + `order_items` với giá chụp tại thời điểm đặt, `idempotency_key` chống trùng; phiếu kho `reserve`.
3. Online: `pending_payment` → `payment_transactions` → IPN hợp lệ → `pending_confirm`. COD: bắt đầu ở `pending_confirm`.
4. `confirmed` → `picking` → phiếu `issue` → `shipped_out`.
5. `shipments` + `delivery_attempts` → `delivering` → `delivered` → `completed`.
6. Cộng điểm bằng `loyalty_transactions` loại `earn`.
7. Nhánh khác: `cancelled`, `rejected` (phiếu `release`), `delivery_failed` (hàng về: `return_in`).

`order_status_history` do trigger tự ghi. **Code không tự insert.** Muốn lưu người đổi và lý do thì đặt `status_changed_by`, `status_reason` trong cùng câu UPDATE đơn.

### 3.4 Khiếu nại
- Khiếu nại: chủ đơn, trong `complaint_window_hours` (24h) kể từ `delivered`; tạo `complaints` (`submitted`) + `complaint_items` + `complaint_events` cùng transaction. `damaged`/`spoiled` bắt buộc có ảnh.
- `submitted` → `reviewing` ⇄ `awaiting_customer` → `compensating` → `resolved`, hoặc `rejected`/`withdrawn`. Đã đóng thì không mở lại.

## 4. Sổ kho (quan trọng nhất)

Tồn kho = tổng các dòng phiếu. Không có cột tồn. `stock_documents` và `stock_document_lines` **chỉ thêm, không sửa, không xóa**; sai thì lập phiếu điều chỉnh.

| `doc_type_code` | `quantity_delta` | `kg_delta` | Tồn thực | Đang giữ | Lưu ý |
|---|---|---|---|---|---|
| `packing` | + | + | tăng | – | Cần giá nhập; không vượt kg còn lại của lô |
| `reserve` | + | 0 | – | tăng | Bị chặn nếu lô khóa |
| `release` | − | 0 | – | giảm | |
| `issue` | − | 0 | giảm | giảm | Tính giá vốn; ghi `unit_price_snapshot` |
| `disposal`, `adjustment` | + hoặc − | tùy | đổi | – | Bắt buộc `reason` (service kiểm tra) |
| `loss` | 0, `variant_id` NULL | − | – | – | Hao hụt hàng chưa đóng gói |
| `return_in` | + | 0 | tăng | – | |
| `receipt` | + | 0 | tăng | – | |
| `expiry_lock` | – | – | – | – | Khóa lô; đổi `lots.status_code` |

`unit_cost_snapshot` bắt buộc trên mọi dòng. Khả dụng = `on_hand - reserved`. Chọn lô theo hạn gần nhất (FEFO) và loại lô hết hạn là việc của service. Khóa lô (`SELECT ... FOR UPDATE`) trước khi đọc tồn rồi ghi.

## 5. View dùng để đọc

| View | Trả về |
|---|---|
| `v_current_prices` | Giá hiện hành mỗi biến thể |
| `v_stock_by_lot_variant` | `on_hand`, `reserved`, `available` theo lô và biến thể |
| `v_low_stock`, `v_expiring_lots` | Cảnh báo tồn thấp, lô sắp hết hạn |
| `v_order_totals` | Tạm tính và tổng đơn |
| `v_voucher_usage`, `v_loyalty_balances` | Lượt voucher còn, số dư điểm |
| `v_cart_price_changes` | Dòng giỏ đã đổi giá |
| `v_slot_usage` | Số đơn theo khung giờ và ngày |
| `v_zone_effective` | Phí ship, lead time sau khi kế thừa vùng cha |
| `v_combo_vs_retail`, `v_active_campaigns` | Combo so giá lẻ, chiến dịch đang chạy |
| `v_crop_progress`, `v_handover_diffs` | Tiến độ mùa vụ, chênh lệch bàn giao |
| `v_public_trace` | Truy xuất QR; chỉ trả cột trong `app_settings.public_trace_fields` |
| `v_product_ratings`, `v_complaint_stats`, `v_revenue_by_day` | Báo cáo |

## 6. Trigger và mã lỗi

Lỗi nghiệp vụ trả `SQLSTATE 45000`, `MESSAGE_TEXT` bắt đầu bằng mã. Service nên kiểm tra trước và đổi mã thành lỗi API dễ hiểu.

| Mã | Khi nào |
|---|---|
| `IMMUTABLE_ROW` | Sửa/xóa phiếu kho, lịch sử giá, sổ điểm |
| `IMMUTABLE_COLUMN` | Sửa snapshot đơn/dòng đơn, `sku`, giá nhập đã có |
| `UNIT_IN_USE` | Đổi hệ số đơn vị đang dùng |
| `LOT_PRODUCT_MISMATCH`, `LOT_VARIANT_MISMATCH` | Sai sản phẩm giữa phiếu, lô, biến thể |
| `LOT_REQUIRES_PURCHASE_LINE`, `LOT_EXCEEDS_PASSED` | Lô mua ngoài sai điều kiện |
| `LOT_NO_COST`, `PACK_EXCEEDS_LOT`, `LOT_BLOCKED` | Đóng gói/giữ/xuất không hợp lệ |
| `STOCK_INSUFFICIENT` | Vượt tồn khả dụng |
| `COMPLAINT_*`, `REFUND_EXCEEDS_PAID`, `COMPENSATION_*` | Khiếu nại sai điều kiện |
| `REVIEW_NOT_ELIGIBLE`, `REVIEW_REPLY_MUST_TARGET_ROOT` | Đánh giá sai điều kiện |

## 7. Chỗ dễ sai (DB không chặn)

- `crop_cycles.occupies_greenhouse`: comment trong SQL ghi "trigger đặt" nhưng **không có trigger nào**. Service phải đặt `1` cho `approved`, `growing`, `harvesting` và `0` cho trạng thái khác, nếu không một nhà kính nhận được nhiều mùa vụ.
- Chuyển trạng thái, phân quyền, quyền sở hữu dữ liệu: service kiểm tra.
- Không có kiểm tra số dư điểm âm, lượt voucher, sức chứa khung giờ: khóa và kiểm tra trong transaction.
- Voucher riêng (`recipient_user_id`): kiểm tra đúng người dùng khi đặt đơn.
- `addresses.zone_id` phải là vùng cấp con.
- `order_status_history`, `complaint_events` là lịch sử: không sửa, không xóa.
- `v_public_trace` không kiểm tra kho đã nhận hàng: kiểm soát bằng `lots.is_public_trace`.

### Khác với file API
- API có đơn Guest (`gan-don-guest`, `gomDonGuest=true`) nhưng `orders.user_id` là `NOT NULL`: **chưa làm được**, hỏi nhóm.
- "Loại cây" (`plant_types`) và "giống cây" (`plant_varieties`) là hai bảng; giống thuộc loại.
- Đăng ký: `users.email` và `users.phone` đều bắt buộc và duy nhất.

## 8. Từ điển dữ liệu

### Bổ sung demo nhận hoàn/hoàn tiền (15/12/2026)

- `shipment_returns`: `id`, `shipment_id` duy nhất/FK shipments, `received_by` FK users, `received_at` UTC, `note varchar(500)`, `line_details JSON` (mảng không rỗng), `stock_document_id` nullable duy nhất/FK stock_documents. JSON lưu từng lô/SKU, đã xuất/thực nhận/đạt/hỏng/thiếu; toàn bộ hỏng vẫn có biên bản, không tạo phiếu nhập tồn rỗng.
- `order_refunds`: `id`, `order_id` duy nhất/FK orders, `complaint_id` nullable duy nhất/FK complaints, `amount decimal(15,2)>0`, `reason varchar(500)`, `status_code approved|completed`, `approved_by/approved_at`, `completed_by/completed_at`, `transfer_ref varchar(100)`, `proof_url varchar(500)`. Completed bắt buộc người/thời điểm/mã giao dịch/bằng chứng. Mỗi đơn một lần hoàn; đơn hủy/nhận hoàn hoàn đủ tiền, khiếu nại tối đa phần hàng thực trả. Duyệt không đồng nghĩa đã chuyển tiền.
- Migration bổ sung: `tools/db/20261215-manual-refunds.sql`; đã áp dụng trên DB dùng chung, không đổi/xóa dữ liệu cũ. Xem [luồng demo](../HOAN-TIEN-DEMO.md).

Đọc: `cột KIỂU` ; `?` = cho phép NULL ; `→` = khóa ngoại ; `lookup:x` = giá trị trong `lookup_values.type_code = x`.

### shops
Cua hang: don vi so huu du lieu va cau hinh

- `id bigint unsigned`
- `name varchar(150)`
- `phone varchar(20)`
- `address varchar(500)`
- `is_active tinyint(1)` =1
- Duy nhất: (name)

### lookup_values
Danh muc gia tri dung chung (trang thai, loai, ly do) kem co hanh vi trong meta

- `id bigint unsigned`
- `type_code varchar(50)`
- `code varchar(50)`
- `label varchar(255)`
- `sort_order int` =0
- `is_active tinyint(1)` =1
- `meta json?` — NULL = khong co thuoc tinh hanh vi
- Duy nhất: (type_code,code)
- CHECK: `((meta is null) or (json_type(meta) = 'OBJECT'))`

### users
Tai khoan nguoi dung (khach, nhan vien, chu shop)

- `id bigint unsigned`
- `shop_id bigint unsigned?` → shops.id — NULL = khach hang, khong thuoc shop
- `full_name varchar(150)`
- `email varchar(255)`
- `phone varchar(20)`
- `password_hash varchar(255)`
- `avatar_url varchar(500)?` — NULL = chua co anh
- `status_code varchar(50)` lookup:user_status
- `email_verified_at datetime(3)?` — NULL = chua kich hoat
- Duy nhất: (email), (phone)

### roles
Vai tro he thong gan cho tai khoan

- `id bigint unsigned`
- `code varchar(50)`
- `name varchar(100)`
- `description varchar(255)?` — NULL = chua co mo ta
- `is_active tinyint(1)` =1
- Duy nhất: (code)

### user_roles
Gan vai tro cho tai khoan (nhieu-nhieu)

- `user_id bigint unsigned` → users.id
- `role_id bigint unsigned` → roles.id

### auth_tokens
Ma xac thuc: OTP, refresh token, dat lai mat khau

- `id bigint unsigned`
- `user_id bigint unsigned` → users.id
- `token_type_code varchar(50)` lookup:auth_token_type
- `token_hash char(64)`
- `device_label varchar(150)?` — NULL = khong gan thiet bi (OTP)
- `expires_at datetime(3)`
- `attempts int` =0
- `consumed_at datetime(3)?` — NULL = chua dung
- `revoked_at datetime(3)?` — NULL = con hieu luc
- Duy nhất: (token_hash)
- CHECK: `(attempts >= 0)`
- CHECK: `(expires_at > created_at)`

### app_settings
Cau hinh he thong theo shop, co kieu va gioi han gia tri

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `setting_key varchar(100)`
- `value_text varchar(1000)`
- `data_type_code varchar(50)` lookup:setting_data_type
- `min_value decimal(20,4)?` — NULL = khong gioi han duoi
- `max_value decimal(20,4)?` — NULL = khong gioi han tren
- `unit varchar(30)?` — NULL = khong don vi
- `description varchar(255)?` — NULL = chua co mo ta
- Duy nhất: (shop_id,setting_key)
- CHECK: `((min_value is null) or (max_value is null) or (min_value <= max_value))`

### delivery_zones
Vung giao hang phan cap, mang phi giao va quy tac khung gio

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `parent_id bigint unsigned?` → delivery_zones.id — NULL = vung cap 1
- `name varchar(150)`
- `ship_fee decimal(15,2)?` — NULL = ke thua vung cha
- `free_ship_threshold decimal(15,2)?` — NULL = ke thua vung cha
- `uses_time_slots tinyint(1)?` — NULL = ke thua vung cha
- `lead_time_days int?` — NULL = ke thua vung cha
- `is_active tinyint(1)` =1
- `parent_key bigint unsigned` (cột sinh)
- Duy nhất: (shop_id,parent_key,name)
- CHECK: `((ship_fee is null) or (ship_fee >= 0))`
- CHECK: `((free_ship_threshold is null) or (free_ship_threshold >= 0))`
- CHECK: `((lead_time_days is null) or (lead_time_days >= 0))`
- CHECK: `((parent_id is not null) or ((ship_fee is not null) and (uses_time_slots is not null) and (lead_time_days is not null)))`

### delivery_slots
Khung gio giao hang va suc chua theo ngay

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `start_time time`
- `end_time time`
- `max_orders int?` — NULL = dung app_settings.max_orders_per_slot
- `is_active tinyint(1)` =1
- Duy nhất: (shop_id,start_time,end_time)
- CHECK: `((max_orders is null) or (max_orders > 0))`
- CHECK: `(end_time > start_time)`

### addresses
Dia chi giao hang cua khach

- `id bigint unsigned`
- `user_id bigint unsigned` → users.id
- `recipient_name varchar(150)`
- `phone varchar(20)`
- `address_line varchar(500)`
- `zone_id bigint unsigned` → delivery_zones.id — phai la vung cap con (kiem o tang ung dung)
- `is_default tinyint(1)` =0
- `default_guard bigint unsigned?` (cột sinh) — VIRTUAL: user_id co FK CASCADE, STORED khong cho phep
- Duy nhất: (default_guard)

### categories
Danh muc san pham

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `name varchar(150)`
- `description varchar(500)?` — NULL = chua mo ta
- `sort_order int` =0
- `is_visible tinyint(1)` =1
- Duy nhất: (shop_id,name)

### plant_types
Loai cay trong va han su dung mac dinh

- `id bigint unsigned`
- `name varchar(150)`
- `shelf_life_days int` — han dung MAC DINH khi nhap lo
- `description varchar(500)?` — NULL = chua mo ta
- `is_active tinyint(1)` =1
- Duy nhất: (name)
- CHECK: `(shelf_life_days > 0)`

### weight_units
Don vi khoi luong va he so quy doi ra kg

- `id bigint unsigned`
- `code varchar(20)`
- `name varchar(50)`
- `factor_to_kg decimal(12,6)`
- `is_active tinyint(1)` =1
- Duy nhất: (code), (name)
- CHECK: `(factor_to_kg > 0)`

### products
San pham ban

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `category_id bigint unsigned` → categories.id
- `plant_type_id bigint unsigned` → plant_types.id
- `name varchar(200)`
- `description text`
- `status_code varchar(50)` lookup:product_status
- `supplier_id bigint unsigned?` → suppliers.id; KHÔNG DÙNG NỮA từ 18/12/2026 (quan hệ nhiều-nhiều nằm ở bảng `supplier_products`), giữ lại để không mất dữ liệu. Bổ sung 17/12/2026, migration `tools/db/20261217-product-supplier.sql`
- Duy nhất: (category_id,name)

### product_images
Anh san pham, co mot anh chinh

- `id bigint unsigned`
- `product_id bigint unsigned` → products.id
- `url varchar(500)`
- `is_primary tinyint(1)` =0
- `sort_order int` =0
- `primary_guard bigint unsigned?` (cột sinh) — VIRTUAL: product_id co FK CASCADE, STORED khong cho phep
- Duy nhất: (primary_guard)

### product_seasons
Mua vu cua san pham

- `product_id bigint unsigned` → products.id
- `season_code varchar(50)` lookup:season

### product_variants
Bien the ban theo quy cach khoi luong cua san pham

- `id bigint unsigned`
- `product_id bigint unsigned` → products.id
- `sku varchar(60)`
- `quantity decimal(12,3)`
- `weight_unit_id bigint unsigned` → weight_units.id
- `status_code varchar(50)` lookup:variant_status
- Duy nhất: (product_id,quantity,weight_unit_id), (sku)
- CHECK: `(quantity > 0)`

### variant_prices
Lich su gia ban theo bien the, khong sua

- `id bigint unsigned`
- `variant_id bigint unsigned` → product_variants.id
- `price decimal(15,2)`
- `effective_from datetime(3)`
- `changed_by bigint unsigned` → users.id
- `reason varchar(500)?` — NULL = khong ghi ly do
- Duy nhất: (variant_id,effective_from)
- CHECK: `(price >= 0)`

### suppliers
Nha cung cap nguyen lieu

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `name varchar(200)`
- `phone varchar(20)`
- `address varchar(500)`
- `is_active tinyint(1)` =1
- `contract_url varchar(500)?` — Link HTTPS den hop dong/thu muc Drive; NULL = chua co
- `contract_signed_on date?` — Ngay ky hop dong; NULL = chua ro
- `contract_valid_to date?` — Ngay het hieu luc; NULL = chua ro
- Duy nhất: (shop_id,phone)
- CHECK: `contract_url IS NULL OR LEFT(CAST(contract_url AS BINARY), 8) = _binary'https://'`
- CHECK: `contract_signed_on IS NULL OR contract_valid_to IS NULL OR contract_valid_to >= contract_signed_on`

### supplier_products
Quan he nhieu-nhieu san pham - nha cung cap. Bo sung 18/12/2026, migration `tools/db/20261218-supplier-products.sql` (`tools/db/UpdateSupplierProducts.java --apply`).

- `supplier_id bigint unsigned` → suppliers.id (RESTRICT)
- `product_id bigint unsigned` → products.id (CASCADE)
- Khoa chinh: (supplier_id, product_id)
- Phieu mua chi nhan san pham da gan voi nha cung cap da chon.

### purchase_receipts
Phieu nhap hang tu nha cung cap

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `supplier_id bigint unsigned` → suppliers.id
- `receipt_no varchar(40)`
- `receipt_date date`
- `created_by bigint unsigned` → users.id
- `note varchar(500)?` — NULL = khong ghi chu
- `document_url varchar(500)?` — Link HTTPS den chung tu/thu muc Drive; NULL = chua co
- `supplier_delivered_on date?` — Ngay NCC giao hang, doc lap voi receipt_date (ngay shop lap phieu)
- Duy nhất: (receipt_no)
- CHECK: `document_url IS NULL OR LEFT(CAST(document_url AS BINARY), 8) = _binary'https://'`

Bo sung ngay 15/12/2026 theo yeu cau cua Tan qua Ngoc. Migration va gioi han: [hop dong/chung tu](../TAN-SUPPLIER-DOCUMENTS.md). Nam cot moi nullable, khong tu suy dien ngay tu du lieu cu.

### purchase_receipt_lines
Dong phieu nhap: so luong, gia, ket qua kiem dinh

- `id bigint unsigned`
- `receipt_id bigint unsigned` → purchase_receipts.id
- `product_id bigint unsigned` → products.id
- `quantity_kg decimal(12,3)`
- `unit_price_per_kg decimal(15,2)`
- `harvested_on date`
- `expires_on date`
- `supplier_lot_code varchar(60)?` — NULL = NCC khong cap ma lo
- `passed_kg decimal(12,3)?` — NULL = chua kiem
- `failed_kg decimal(12,3)?` — NULL = chua kiem
- `fail_reason varchar(500)?` — NULL = khong co hang loi
- `checked_by bigint unsigned?` → users.id — NULL = chua kiem
- `checked_at datetime(3)?` — NULL = chua kiem
- CHECK: `(expires_on >= harvested_on)`
- CHECK: `((failed_kg is null) or (failed_kg = 0) or (fail_reason is not null))`
- CHECK: `(unit_price_per_kg >= 0)`
- CHECK: `(((passed_kg is null) or (passed_kg >= 0)) and ((failed_kg is null) or (failed_kg >= 0)))`
- CHECK: `((passed_kg is null) or ((passed_kg + failed_kg) <= quantity_kg))`
- CHECK: `(((passed_kg is null) = (failed_kg is null)) and ((passed_kg is null) = (checked_at is null)) and ((checked_by is null) = (checked_at is null)))`
- CHECK: `(quantity_kg > 0)`

### lots
Lo hang: don vi theo doi ton kho, gia von va han dung

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `lot_code varchar(60)`
- `source_code varchar(50)` lookup:lot_source
- `purchase_line_id bigint unsigned?` → purchase_receipt_lines.id — NULL = lo thu hoach (khong qua phieu mua)
- `product_id bigint unsigned` → products.id
- `harvested_on date`
- `expires_on date`
- `accepted_kg decimal(12,3)`
- `unit_cost_per_kg decimal(15,2)?` — NULL = Farm Owner chua chot gia (lo thu hoach); nhap 1 lan
- `status_code varchar(50)` lookup:lot_status
- `locked_at datetime(3)?` — NULL = chua khoa
- `qr_code varchar(100)`
- `is_public_trace tinyint(1)` =0
- Duy nhất: (lot_code), (purchase_line_id), (qr_code)
- CHECK: `(accepted_kg >= 0)`
- CHECK: `((unit_cost_per_kg is null) or (unit_cost_per_kg >= 0))`
- CHECK: `(expires_on >= harvested_on)`

### stock_documents
Phieu kho: nhap, giu cho, xuat, dong goi, dieu chinh; khong sua

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `doc_no varchar(40)`
- `doc_type_code varchar(50)` lookup:stock_doc_type
- `order_id bigint unsigned?` → orders.id — NULL = phieu khong gan don
- `reason varchar(500)?` — NULL = loai phieu khong can ly do
- `created_by bigint unsigned` → users.id
- Duy nhất: (doc_no)

### stock_document_lines
Dong phieu kho: bien dong so luong va kg theo lo; so cai ton kho, khong sua

- `id bigint unsigned`
- `document_id bigint unsigned` → stock_documents.id
- `lot_id bigint unsigned` → lots.id
- `variant_id bigint unsigned?` → product_variants.id — NULL = dong theo kg cua lo chua dong goi (hao hut)
- `quantity_delta int` =0
- `kg_delta decimal(12,3)` =0.000
- `unit_cost_snapshot decimal(15,2)`
- `unit_price_snapshot decimal(15,2)?` — NULL = khong phai dong xuat ban
- CHECK: `((quantity_delta <> 0) or (kg_delta <> 0))`
- CHECK: `((unit_cost_snapshot >= 0) and ((unit_price_snapshot is null) or (unit_price_snapshot >= 0)))`

### vouchers
Ma giam gia va dieu kien ap dung

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `code varchar(50)`
- `name varchar(200)`
- `discount_type_code varchar(50)` lookup:discount_type
- `discount_value decimal(15,2)`
- `max_discount decimal(15,2)?` — NULL = khong tran giam
- `min_order_value decimal(15,2)` =0.00
- `total_quantity int`
- `recipient_user_id bigint unsigned?` → users.id — NULL = voucher cong khai; khac NULL = voucher rieng
- `starts_at datetime(3)`
- `ends_at datetime(3)`
- `status_code varchar(50)` lookup:voucher_status
- Duy nhất: (shop_id,code)
- CHECK: `((max_discount is null) or (max_discount > 0))`
- CHECK: `(min_order_value >= 0)`
- CHECK: `(ends_at > starts_at)`
- CHECK: `(total_quantity >= 0)`
- CHECK: `((recipient_user_id is null) or (total_quantity = 1))`
- CHECK: `(discount_value > 0)`

### customer_vouchers
Voucher khach da luu

- `user_id bigint unsigned` → users.id
- `voucher_id bigint unsigned` → vouchers.id
- `saved_at datetime(3)`

### combos
Combo san pham ban tron goi

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `name varchar(200)`
- `description varchar(1000)`
- `price decimal(15,2)`
- `image_url varchar(500)?` — ảnh đại diện combo, lưu đường dẫn `/uploads/...`
- `status_code varchar(50)` lookup:combo_status
- Duy nhất: (shop_id,name)
- CHECK: `(price >= 0)`

### combo_items
Thanh phan bien the trong combo

- `combo_id bigint unsigned` → combos.id
- `variant_id bigint unsigned` → product_variants.id
- `quantity int`
- CHECK: `(quantity > 0)`

### campaigns
Chien dich khuyen mai theo thoi gian

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `name varchar(200)`
- `banner_url varchar(500)`
- `description varchar(1000)`
- `starts_at datetime(3)`
- `ends_at datetime(3)`
- `status_code varchar(50)` lookup:campaign_status
- CHECK: `(ends_at > starts_at)`

### campaign_products
San pham tham gia chien dich va gia khuyen mai

- `campaign_id bigint unsigned` → campaigns.id
- `product_id bigint unsigned` → products.id
- `sort_order int` =0

### loyalty_transactions
So cai diem tich luy, khong sua

- `id bigint unsigned`
- `user_id bigint unsigned` → users.id
- `order_id bigint unsigned?` → orders.id — NULL = giao dich khong gan don (dieu chinh)
- `txn_type_code varchar(50)` lookup:loyalty_txn_type
- `points int` — co dau: cong +, tru -
- CHECK: `(points <> 0)`

### carts
Gio hang cua khach

- `id bigint unsigned`
- `user_id bigint unsigned?` → users.id — NULL = gio khach (guest_token)
- `guest_token char(64)?` — NULL = gio cua tai khoan
- `expires_at datetime(3)`
- Duy nhất: (guest_token), (user_id)
- CHECK: `((user_id is null) <> (guest_token is null))`

### cart_items
Dong trong gio hang

- `id bigint unsigned`
- `cart_id bigint unsigned` → carts.id
- `variant_id bigint unsigned?` → product_variants.id
- `combo_id bigint unsigned?` → combos.id
- `quantity int`
- `unit_price_when_added decimal(15,2)`
- Duy nhất: (cart_id,combo_id), (cart_id,variant_id)
- CHECK: `(unit_price_when_added >= 0)`
- CHECK: `(quantity > 0)`
- CHECK: `((variant_id is null) <> (combo_id is null))`

### orders
Don hang va snapshot giao hang, phi, giam gia

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `order_no varchar(40)`
- `user_id bigint unsigned` → users.id
- `ship_to_name varchar(150)`
- `ship_to_phone varchar(20)`
- `ship_to_line varchar(500)`
- `zone_id bigint unsigned` → delivery_zones.id
- `slot_id bigint unsigned?` → delivery_slots.id — NULL = vung khong dung khung gio
- `delivery_date date`
- `ship_fee_snapshot decimal(15,2)`
- `voucher_id bigint unsigned?` → vouchers.id — NULL = khong dung voucher
- `voucher_discount decimal(15,2)` =0.00
- `points_used int` =0
- `points_discount decimal(15,2)` =0.00
- `status_code varchar(50)` lookup:order_status
- `status_reason varchar(500)?` — ly do cua lan chuyen trang thai gan nhat; NULL = khong co
- `status_changed_by bigint unsigned?` → users.id — nguoi thuc hien lan chuyen gan nhat; NULL = he thong
- `payment_method_code varchar(50)` lookup:payment_method
- `payment_status_code varchar(50)` lookup:payment_status
- `payment_due_at datetime(3)?` — NULL = khong co han thanh toan (COD)
- `idempotency_key varchar(100)`
- Duy nhất: (idempotency_key), (order_no)
- CHECK: `((ship_fee_snapshot >= 0) and (voucher_discount >= 0) and (points_discount >= 0) and (points_used >= 0))`

### order_items
Dong don hang voi gia va so luong luc dat, khong sua

- `id bigint unsigned`
- `order_id bigint unsigned` → orders.id
- `variant_id bigint unsigned?` → product_variants.id
- `combo_id bigint unsigned?` → combos.id
- `quantity int`
- `unit_price_snapshot decimal(15,2)`
- `discount_snapshot decimal(15,2)` =0.00 — tong giam cua dong (VND)
- `net_paid_snapshot decimal(15,2)` — Tien hang thuc tra sau phan bo voucher va diem; khong gom ship
- Duy nhất: (order_id,combo_id), (order_id,variant_id)
- CHECK: `((unit_price_snapshot >= 0) and (discount_snapshot >= 0) and (net_paid_snapshot >= 0) and (net_paid_snapshot <= ((quantity * unit_price_snapshot) - discount_snapshot)))`
- CHECK: `(quantity > 0)`
- CHECK: `((variant_id is null) <> (combo_id is null))`

### order_status_history
Lich su doi trang thai don, khong sua

- `id bigint unsigned`
- `order_id bigint unsigned` → orders.id
- `from_code varchar(50)?` lookup:order_status — NULL = luc tao don
- `to_code varchar(50)` lookup:order_status
- `changed_by bigint unsigned?` → users.id — NULL = he thong
- `reason varchar(500)?` — NULL = khong co ly do
- `changed_at datetime(3)`

### payment_transactions
Giao dich thanh toan qua cong thanh toan va ngoai le doi soat

- `id bigint unsigned`
- `order_id bigint unsigned` → orders.id
- `gateway_code varchar(30)` lookup:payment_gateway
- `gateway_txn_ref varchar(100)`
- `amount decimal(15,2)`
- `status_code varchar(50)` lookup:txn_status
- `signature_valid tinyint(1)?` — NULL = chua nhan IPN
- `exception_code varchar(50)?` lookup:txn_exception — NULL = binh thuong
- `handled_by bigint unsigned?` → users.id — NULL = chua xu ly ngoai le
- `handled_note varchar(500)?` — NULL = chua xu ly ngoai le
- `handled_at datetime(3)?` — NULL = chua xu ly ngoai le
- `payload json?` — NULL = chua nhan IPN
- `expires_at datetime(3)`
- Duy nhất: (gateway_code,gateway_txn_ref)
- CHECK: `(amount >= 0)`
- CHECK: `((handled_at is null) or (handled_note is not null))`

### greenhouses
Nha kinh trong cay

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `code varchar(40)`
- `name varchar(150)`
- `area_m2 decimal(10,2)`
- `description varchar(1000)`
- `status_code varchar(50)` lookup:greenhouse_status
- Duy nhất: (shop_id,code)
- CHECK: `(area_m2 > 0)`

### plant_varieties
Sau migration tools/db/UpdateFarmStages.java (17/12), bổ sung product_id BIGINT UNSIGNED tham chiếu products.id, density DECIMAL(10,4) dương và default_procedure_id BIGINT UNSIGNED tham chiếu cultivation_procedures.id. Các cột cho phép NULL để tương thích mã cũ. Ứng dụng yêu cầu sản phẩm và mật độ khi lưu giống.
Giong cay thuoc mot loai cay

- `id bigint unsigned`
- `plant_type_id bigint unsigned` → plant_types.id
- `name varchar(150)`
- `traits varchar(1000)`
- `expected_growth_days int`
- `suitable_conditions varchar(1000)`
- `is_active tinyint(1)` =1
- Duy nhất: (plant_type_id,name)
- CHECK: `(expected_growth_days > 0)`

### cultivation_procedures
Quy trinh canh tac theo loai cay va phien ban

- `id bigint unsigned`
- `plant_type_id bigint unsigned` → plant_types.id
- `name varchar(200)`
- `version int`
- `standards_note varchar(1000)` — vd VietGAP
- `status_code varchar(50)` lookup:procedure_status
- Duy nhất: (plant_type_id,name,version)
- CHECK: `(version > 0)`

### procedure_stages
Giai doan cua quy trinh canh tac

- `id bigint unsigned`
- `procedure_id bigint unsigned` → cultivation_procedures.id
- `seq int`
- `name varchar(150)`
- `expected_days int`
- `watering_guide varchar(1000)`
- `fertilizing_guide varchar(1000)`
- `pest_guide varchar(1000)`
- `environment_guide varchar(1000)`
- Duy nhất: (procedure_id,seq)
- CHECK: `((expected_days > 0) and (seq > 0))`

### crop_cycles
Mua vu: mot lan trong tai nha kinh theo quy trinh

- `id bigint unsigned`
- `shop_id bigint unsigned` → shops.id
- `greenhouse_id bigint unsigned` → greenhouses.id
- `variety_id bigint unsigned` → plant_varieties.id
- `procedure_id bigint unsigned` → cultivation_procedures.id
- `area_m2 decimal(10,2)`
- `planned_plants int`
- `start_date date`
- `expected_harvest_date date`
- `status_code varchar(50)` lookup:crop_cycle_status
- `occupies_greenhouse tinyint(1)` =0 — trigger dat theo lookup meta.occupies_greenhouse
- `occupy_guard bigint unsigned?` (cột sinh)
- `approved_by bigint unsigned?` → users.id — NULL = chua duyet
- `approved_at datetime(3)?` — NULL = chua duyet
- Duy nhất: (occupy_guard)
- CHECK: `((approved_by is null) = (approved_at is null))`
- CHECK: `((area_m2 > 0) and (planned_plants > 0))`
- CHECK: `(expected_harvest_date > start_date)`

### crop_cycle_stages

Lịch thực tế sau migration tools/db/UpdateFarmStages.java. Mỗi dòng tham chiếu crop_cycles.id và đúng một trong hai cột procedure_stage_id hoặc harvest_id, duy nhất theo (crop_cycle_id,seq) và (crop_cycle_id,procedure_stage_id). planned_start_date, planned_end_date, actual_start_date, actual_end_date lưu ngày dự kiến và thực tế. status_code dùng lookup cycle_stage_status gồm pending, in_progress, completed, skipped và cancelled. active_cycle là cột sinh bảo đảm mỗi vụ chỉ có một giai đoạn đang mở. note ghi lý do bỏ qua.

Migration UpdateFarmStages.java --after-harvest cho phép procedure_stage_id trống và thêm harvest_id tham chiếu harvests.id, duy nhất cho mỗi đợt thu. Bước chăm sóc bắt đầu vào ngày thu, hai mốc kế hoạch dùng cùng ngày này, không đặt hạn hoàn thành. Chạy --apply cho cài đặt mới cũng bao gồm thay đổi trên.

### farm_records
Sau migration 17/12, cycle_stage_id BIGINT UNSIGNED nullable. FK ghép (crop_cycle_id,cycle_stage_id) bảo đảm liên kết đúng vụ. Nhật ký mới nhận giai đoạn thực tế, máy chủ tự xác định stage_id của quy trình.
Ghi nhan hoat dong, su co tren mua vu

- `id bigint unsigned`
- `crop_cycle_id bigint unsigned` → crop_cycles.id
- `record_type_code varchar(50)` lookup:farm_record_type
- `stage_id bigint unsigned?` → procedure_stages.id — NULL = khong gan giai doan
- `parent_record_id bigint unsigned?` → farm_records.id — NULL = khong phai hanh dong xu ly su co
- `recorded_by bigint unsigned` → users.id
- `recorded_at datetime(3)`
- `health_note varchar(1000)?` — NULL = khong phai ban ghi tinh trang
- `soil_moisture decimal(5,2)?` — NULL = khong do
- `pest_note varchar(1000)?` — NULL = khong co sau benh
- `environment_note varchar(1000)?` — NULL = khong ghi
- `inputs_used varchar(1000)?` — NULL = khong dung phan/thuoc
- `incident_status_code varchar(50)?` lookup:incident_status — NULL = khong phai su co
- `note varchar(2000)`
- `photos json?` — NULL = khong co anh; mang URL
- CHECK: `((soil_moisture is null) or (soil_moisture between 0 and 100))`
- CHECK: `((photos is null) or (json_type(photos) = 'ARRAY'))`

### harvest_proposals
De xuat thu hoach cho mua vu va quyet dinh duyet

- `id bigint unsigned`
- `crop_cycle_id bigint unsigned` → crop_cycles.id
- `proposed_by bigint unsigned` → users.id
- `proposed_at datetime(3)`
- `note varchar(1000)`
- `decision_code varchar(50)?` lookup:harvest_decision — NULL = dang cho quyet dinh
- `decided_by bigint unsigned?` → users.id — NULL = dang cho
- `decided_at datetime(3)?` — NULL = dang cho
- `decision_reason varchar(1000)?` — NULL = khong ly do (bat buoc khi tu choi)
- `pending_guard bigint unsigned?` (cột sinh)
- Duy nhất: (pending_guard)
- CHECK: `(((decision_code is null) = (decided_at is null)) and ((decided_by is null) = (decided_at is null)))`

### harvests
Dot thu hoach da duyet, nguon cua lo thu hoach

- `id bigint unsigned`
- `crop_cycle_id bigint unsigned` → crop_cycles.id
- `proposal_id bigint unsigned` → harvest_proposals.id
- `lot_id bigint unsigned` → lots.id — lo nguon harvested; ung dung tao cung transaction
- `harvested_on date`
- `quantity_kg decimal(12,3)`
- `harvested_by bigint unsigned` → users.id
- `photos json?` — NULL = khong co anh; mang URL
- Duy nhất: (lot_id)
- CHECK: `((photos is null) or (json_type(photos) = 'ARRAY'))`
- CHECK: `(quantity_kg > 0)`

### handovers
Ban giao san pham tu trai sang kho

- `id bigint unsigned`
- `harvest_id bigint unsigned` → harvests.id
- `handed_kg decimal(12,3)`
- `handed_by bigint unsigned` → users.id
- `handed_at datetime(3)`
- `received_kg decimal(12,3)?` — NULL = kho chua nhan
- `received_by bigint unsigned?` → users.id — NULL = kho chua nhan
- `received_at datetime(3)?` — NULL = kho chua nhan
- `condition_note varchar(1000)?` — NULL = chua ghi tinh trang
- CHECK: `(handed_kg > 0)`
- CHECK: `((received_kg is null) or (received_kg >= 0))`
- CHECK: `(((received_kg is null) = (received_at is null)) and ((received_by is null) = (received_at is null)))`

### shipments
Van don giao cho don hang

- `id bigint unsigned`
- `order_id bigint unsigned` → orders.id
- `tracking_no varchar(60)`
- `delivery_staff_id bigint unsigned?` → users.id — NULL = chua phan cong
- `assigned_at datetime(3)?` — NULL = chua phan cong
- `handed_over_at datetime(3)?` — NULL = chua ban giao cho shipper
- `rescheduled_at datetime(3)?` — Lich giao lai neu co
- `returned_at datetime(3)?` — Kho xac nhan nhan hang hoan
- `status_code varchar(50)` lookup:shipment_status
- Duy nhất: (order_id), (tracking_no)
- CHECK: `((delivery_staff_id is null) = (assigned_at is null))`
- CHECK: `((handed_over_at is null) or ((assigned_at is not null) and (handed_over_at >= assigned_at)))`
- CHECK: `((status_code <> 'rescheduled') or (rescheduled_at is not null))`
- CHECK: `((status_code <> 'returned') or ((returned_at is not null) and (handed_over_at is not null) and (returned_at >= handed_over_at)))`

### delivery_attempts
Cac lan giao hang, ly do that bai va anh minh chung

- `id bigint unsigned`
- `shipment_id bigint unsigned` → shipments.id
- `attempt_no int`
- `started_at datetime(3)`
- `ended_at datetime(3)?` — NULL = dang giao
- `result_code varchar(50)?` lookup:attempt_result — NULL = dang giao
- `failure_reason_code varchar(50)?` lookup:delivery_failure_reason — NULL = khong that bai
- `cod_collected decimal(15,2)?` — NULL = khong thu COD
- `proof_photos json?` — NULL = chua co anh minh chung; mang URL
- `delivery_staff_id bigint unsigned` → users.id
- `open_attempt_guard bigint unsigned?` (cột sinh)
- `note varchar(1000)?` — NULL = khong ghi chu
- Duy nhất: (open_attempt_guard), (shipment_id,attempt_no)
- CHECK: `((cod_collected is null) or (cod_collected >= 0))`
- CHECK: `((cod_collected is null) or (result_code <=> 'success'))`
- CHECK: `((ended_at is null) or (ended_at >= started_at))`
- CHECK: `((result_code is null) = (ended_at is null))`
- CHECK: `((result_code <=> 'failed') = (failure_reason_code is not null))`
- CHECK: `(attempt_no > 0)`
- CHECK: `((proof_photos is null) or (json_type(proof_photos) = 'ARRAY'))`
- CHECK: `((not((result_code <=> 'success'))) or ((proof_photos is not null) and (json_length(proof_photos) > 0)))`

### complaints
Khieu nai cua khach ve don da giao

- `id bigint unsigned`
- `order_id bigint unsigned` → orders.id
- `user_id bigint unsigned` → users.id
- `reason_code varchar(50)` lookup:complaint_reason
- `description varchar(2000)`
- `status_code varchar(50)` lookup:complaint_status
- `photos json` — mang URL anh minh chung (co the rong)
- `resolution_type_code varchar(50)?` lookup:resolution_type — NULL = chua xu ly
- `refund_amount decimal(15,2)?` — So tien hoan duoc duyet; chi tinh doanh thu khi compensated_at co gia tri
- `resolution_note varchar(2000)?`
- `compensation_proof_url varchar(500)?`
- `compensated_at datetime(3)?` — Thoi diem da hoan tien ngoai he thong / cap voucher thanh cong
- `compensation_voucher_id bigint unsigned?` → vouchers.id — NULL = khong boi thuong bang voucher
- `resolved_by bigint unsigned?` → users.id — NULL = chua xu ly
- `resolved_at datetime(3)?` — NULL = chua xu ly
- Duy nhất: (compensation_voucher_id)
- CHECK: `((status_code not in ('rejected','withdrawn')) or ((resolution_type_code is null) and (compensated_at is null)))`
- CHECK: `((compensated_at is null) or ((status_code = 'resolved') and (resolution_type_code is not null) and (resolution_type_code in ('refund','compensation_voucher'))))`
- CHECK: `((status_code <> 'compensating') or ((resolution_type_code is not null) and (resolution_note is not null) and (char_length(trim(resolution_note)) > 0)))`
- CHECK: `((status_code <> 'resolved') or ((resolved_at is not null) and (resolution_type_code is not null) and (compensated_at is not null) and (resolution_note is not null) and (char_length(trim(resolution_note)) > 0)))`
- CHECK: `(json_type(photos) = 'ARRAY')`
- CHECK: `((refund_amount is null) or (refund_amount > 0))`
- CHECK: `((compensated_at is null) or (resolution_type_code <> 'refund') or ((compensation_proof_url is not null) and (char_length(trim(compensation_proof_url)) > 0)))`
- CHECK: `((status_code <> 'rejected') or ((resolution_note is not null) and (char_length(trim(resolution_note)) > 0) and (resolved_at is not null) and (compensated_at is null)))`
- CHECK: `(((resolution_type_code is null) and (refund_amount is null) and (compensation_voucher_id is null)) or ((resolution_type_code is not null) and (((resolution_type_code = 'refund') and (refund_amount is not null) and (compensation_voucher_id is null)) or ((resolution_type_code = 'compensation_voucher') and (refund_amount is null) and (compensation_voucher_id is not null)))))`
- CHECK: `((resolved_by is null) = (resolved_at is null))`

### complaint_items
Dong don bi khieu nai va so luong

- `id bigint unsigned`
- `complaint_id bigint unsigned` → complaints.id
- `order_item_id bigint unsigned` → order_items.id
- `quantity int`
- `blocks_new_claim tinyint(1)` =1 — Chan khieu nai trung khi dang xu ly hoac da boi thuong
- `open_guard bigint unsigned?` (cột sinh)
- Duy nhất: (complaint_id,order_item_id), (open_guard)
- CHECK: `(quantity > 0)`

### complaint_events
Dong thoi gian xu ly khieu nai, khong sua

- `id bigint unsigned`
- `complaint_id bigint unsigned` → complaints.id
- `actor_id bigint unsigned` → users.id
- `event_type_code varchar(50)` lookup:complaint_event_type
- `note varchar(2000)`
- `photos json?` — NULL = khong co anh; mang URL
- CHECK: `((photos is null) or (json_type(photos) = 'ARRAY'))`

### reviews
Tái sử dụng bảng `reviews` cho tính năng đánh giá sản phẩm (khách gửi cho dòng mua lẻ trong đơn `completed`, Shop Owner ẩn/hiện lại). Trước khi chạy tính năng trên DB tạo từ snapshot cũ cần chạy migration `tools/db/20261216-reviews-order-product.sql` (hoặc `tools/db/UpdateReviewsSchema.java --apply`) để thêm `order_id`, `product_id`, `moderated_at`, `uq_reviews_order_product` và các index.

- `id bigint unsigned`
- `order_item_id bigint unsigned?` → order_items.id — NULL = dong tra loi (phan hoi)
- `order_id bigint unsigned?` → orders.id *(thêm bởi migration 20261216-reviews-order-product.sql)*
- `product_id bigint unsigned?` → products.id *(thêm bởi migration 20261216-reviews-order-product.sql)*
- `parent_review_id bigint unsigned?` → reviews.id — NULL = danh gia goc
- `author_id bigint unsigned` → users.id
- `rating tinyint?` — 1..5 cho danh gia goc
- `content varchar(2000)` — ứng dụng giới hạn tối đa 500 ký tự sau khi `trim()`
- `photos json?` — không sử dụng ở phiên bản hiện tại (NULL)
- `is_hidden tinyint(1)` =0
- `deleted_at datetime(3)?` — Khach xoa mem danh gia (cột sẵn có)
- `moderated_by bigint unsigned?` → users.id — NULL = chua kiem duyet
- `moderation_reason varchar(500)?` — Bắt buộc khi `is_hidden = 1`
- `moderated_at datetime(3)?` — Thời điểm kiểm duyệt *(thêm bởi migration 20261216-reviews-order-product.sql)*
- Duy nhất: `(order_item_id)`, `(parent_review_id)`, `(order_id, product_id)` (`uq_reviews_order_product` — 1 đánh giá cho mỗi sản phẩm trong 1 đơn)
- CHECK: `((is_hidden = 0) or ((moderation_reason is not null) and (moderated_by is not null)))`
- CHECK: `((photos is null) or (json_type(photos) = 'ARRAY'))`
- CHECK: `(((parent_review_id is null) and (order_item_id is not null) and (rating is not null) and (rating between 1 and 5)) or ((parent_review_id is not null) and (order_item_id is null) and (rating is null)))`

### notifications
Thong bao gui toi nguoi dung

- `id bigint unsigned`
- `user_id bigint unsigned` → users.id
- `type_code varchar(50)` lookup:notification_type
- `title varchar(200)`
- `body varchar(1000)`
- `payload json?` — NULL = khong co lien ket (tham chieu da hinh)
- `read_at datetime(3)?` — NULL = chua doc

## 9. Giá trị danh mục (`lookup_values`)

| type_code | code (theo thứ tự) |
|---|---|
| attempt_result | `success`, `failed` |
| auth_token_type | `otp_activate`, `otp_reset`, `refresh` |
| campaign_status | `draft`, `active`, `ended` |
| combo_status | `draft`, `active`, `inactive` |
| complaint_event_type | `submitted`, `supplement`, `response`, `withdrawn`, `resolved`, `rejected`, `compensation` |
| complaint_reason | `damaged`, `spoiled`, `wrong_item`, `missing`, `other` |
| complaint_status | `submitted`, `reviewing`, `awaiting_customer`, `resolved`, `rejected`, `withdrawn`, `compensating` |
| crop_cycle_status | `planned`, `approved`, `growing`, `harvesting`, `completed`, `cancelled` |
| delivery_failure_reason | `customer_absent`, `wrong_address`, `refused`, `other` |
| discount_type | `percent`, `fixed` |
| farm_record_type | `log`, `condition`, `incident`, `incident_action` |
| greenhouse_status | `active`, `maintenance`, `inactive` |
| harvest_decision | `approved`, `rejected` |
| incident_status | `open`, `handling`, `resolved` |
| lot_source | `purchased`, `harvested` |
| lot_status | `pending_qc`, `passed`, `locked`, `depleted` |
| loyalty_txn_type | `earn`, `redeem`, `refund_on_cancel`, `adjust` |
| notification_type | `order_status`, `promotion`, `stock_alert`, `system` |
| order_status | `pending_payment`, `pending_confirm`, `confirmed`, `picking`, `shipped_out`, `delivering`, `delivered`, `completed`, `cancelled`, `rejected`, `delivery_failed` |
| payment_gateway | `vnpay`, `momo` |
| payment_method | `cod`, `online` |
| payment_status | `unpaid`, `paid`, `expired`, `refunded_outside` |
| procedure_status | `draft`, `active`, `retired` |
| product_status | `draft`, `on_sale`, `off_sale` |
| resolution_type | `refund`, `compensation_voucher` |
| season | `spring`, `summer`, `autumn`, `winter` |
| setting_data_type | `int`, `decimal`, `bool`, `time`, `text` |
| shipment_status | `created`, `assigned`, `handed_over`, `in_transit`, `delivered`, `failed`, `rescheduled`, `returning`, `returned` |
| stock_doc_type | `packing`, `receipt`, `reserve`, `release`, `issue`, `disposal`, `loss`, `adjustment`, `return_in`, `expiry_lock` |
| txn_exception | `late_payment`, `amount_mismatch`, `paid_after_cancel` |
| txn_status | `created`, `success`, `failed`, `expired` |
| user_status | `active`, `inactive`, `locked` |
| variant_status | `on_sale`, `stopped` |
| voucher_status | `scheduled`, `active`, `paused`, `ended` |

## 10. Cấu hình mặc định (`app_settings`)

| setting_key | mặc định | đơn vị |
|---|---|---|
| store_open_time | 07:00 |  |
| store_close_time | 21:00 |  |
| free_ship_threshold | 300000 | VND |
| order_hold_minutes | 30 | phut |
| auto_complete_after_hours | 48 | gio |
| max_orders_per_slot | 20 | don |
| low_stock_threshold | 10 | don vi |
| expiry_warning_days | 2 | ngay |
| price_floor_enabled | 1 |  |
| points_earn_per_amount | 10000 | VND/diem |
| points_redeem_value | 1000 | VND/diem |
| points_max_pct_per_order | 20 | % |
| points_tier_member_multiplier | 1.0 | he so |
| points_tier_silver_min_points | 500 | diem |
| points_tier_silver_multiplier | 1.2 | he so |
| points_tier_gold_min_points | 1000 | diem |
| points_tier_gold_multiplier | 1.5 | he so |
| points_tier_diamond_min_points | 2000 | diem |
| points_tier_diamond_multiplier | 2.0 | he so |
| otp_ttl_minutes | 5 | phut |
| otp_max_attempts | 5 | lan |
| password_min_length | 8 | ky tu |
| max_addresses_per_user | 10 | dia chi |
| public_trace_fields | lot_code,product_name,harvested_on,expires_on,greenhouse_code,variety_name |  |
| complaint_window_hours | 24 | gio |
| review_edit_window_days | 7 | ngay |

Vai trò (`roles.code`): `customer`, `admin`, `shop_owner`, `staff`, `warehouse_staff`, `field_staff`, `delivery_staff`

### Migration Nhà vườn 18/12
Sau UpdateFarmStages.java, chạy tools/db/UpdateGarden.java với --add-fields rồi --stage-rules. Không cần chạy lại trên DB chung đã cập nhật ngày 18/12. Thông tin này thay thế ràng buộc cũ ở phần trên.
- plant_varieties.product_id duy nhất, expected_growth_days cho phép trống, harvest_type là single/multiple hoặc NULL khi chờ bổ sung, aftercare_procedure_id tham chiếu cultivation_procedures.
- cultivation_procedures.procedure_type là initial/aftercare. harvest_proposals.final_harvest do chủ vườn chốt khi duyệt.
- crop_cycle_stages giữ khóa thứ tự và một bước đang chạy. Khóa uq_round_step theo mùa vụ, bước mẫu và đợt thu (0 khi chưa có đợt). ck_stage_source cho phép liên kết đồng thời bước và đợt, giữ được dòng chăm sóc cũ chỉ có harvest_id.
- plant_types dùng nội bộ. Ảnh và mô tả lấy từ sản phẩm liên kết. Lô thu hoạch nhận expires_on từ Field Staff và unit_cost_per_kg từ Farm Owner.
