# SRS sections for F4/F5: Shopping Cart, Checkout, Payment

Sources: code in `src/main/java/com/group6/freshfruit` and `src/main/resources`, schema `docs/DB/freshfruit-schema-20261216.sql`, `.sdd/specs/feat-dat-hang/SPEC.md`, `docs/api/CRMS-API.md`. UC IDs, BR IDs and MSG IDs that already exist come from the SRS template (B_SRS_Document). IDs marked *(proposed)* are new and must be approved by the team. "chưa có" means the item is not in the code or documents.

Diagrams (open with diagrams.net): `diagrams/order-processing-swimlane.drawio` (1.2.1), `diagrams/usecase-guest-system.drawio`, `diagrams/usecase-customer.drawio`, `diagrams/usecase-shop.drawio` (1.3.2), `diagrams/screens-flow-f4f5.drawio` (1.4.1), `diagrams/erd-f4f5.drawio` (1.5).

---

## 1.4.2 Screen Authorization (F4/F5 rows)

Source: `config/SecurityConfig.java`. "X" = can open the screen and call its APIs. Page URLs without their own rule fall to `anyRequest().authenticated()` (any logged-in role can open the page). The data on the page comes from APIs that only `CUSTOMER` may call, so other roles see an error.

| Screen | URL (template) | Guest | Customer | Shop Owner | Warehouse Staff | Farm Owner | Field Staff | Delivery Staff | Admin |
|---|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| Guest Shopping Cart Screen | `GET /gio-hang` (`customer/cart/gio-hang.html`) | X | | | | | | | |
| Customer Account Cart Screen | `GET /gio-hang` (same template) | | X | | | | | | |
| Checkout Screen | `GET /thanh-toan` (`customer/checkout/thanh-toan.html`) | | X | | | | | | |
| Order Placed Screen (COD) | `GET /dat-hang/thanh-cong?id=` (`customer/checkout/dat-hang-thanh-cong.html`) | | X | | | | | | |
| Payment Gateway Redirect Screen (VNPay) | `GET /thanh-toan/vnpay?ma=` (`customer/payment/cong-gia-lap.html`) | | X | | | | | | |
| Payment Result Screen | `GET /thanh-toan/ket-qua?ma=` (`customer/payment/ket-qua-thanh-toan.html`) | | X | | | | | | |
| My Orders List Screen | `GET /don-hang-cua-toi` (`customer/order/don-hang.html`) | | X | | | | | | |
| Order Details & Tracking Timeline Screen (customer) | `GET /don-hang-cua-toi/{id}` (`customer/order/don-hang-chi-tiet.html`) | | X | | | | | | |
| Shop Order List & Approval Screen (list + detail `?id=`) | `GET /shop-owner/don-hang` (`shop-owner/order/don-hang.html`) | | | X | | | | | |
| Payment Exception Handling Screen | chưa có (removed, `CRMS-API.md:209-210`) | | | | | | | | |

Notes:
- Guest cart APIs are public: `GET /api/gio-hang`, `POST /api/gio-hang/dong`, `POST /api/gio-hang/dong/combo`, `POST /api/gio-hang/chap-nhan-gia-moi`, `PATCH /api/gio-hang/dong/*`, `DELETE /api/gio-hang`, `DELETE /api/gio-hang/dong/*` (`SecurityConfig.java:56-59`). `POST /api/gio-hang/gop` needs login.
- `/api/dat-hang/**`, `/api/don-hang/**`, `/api/thanh-toan/**`: `CUSTOMER` only (`SecurityConfig.java:63`), except the public VNPay callbacks `GET /api/thanh-toan/vnpay-ipn` and `GET /thanh-toan/vnpay-tra-ve` (`SecurityConfig.java:61`).
- Shop APIs: `GET /api/quan-tri/**` = Shop Owner, Staff, Warehouse Staff (`:89`); `POST /api/quan-tri/don-hang/{id}/duyet`, `/tu-choi` = Shop Owner only (`:100`). `/shop-owner/**` pages = Shop Owner only (`:106`).

## 1.4.3 Non-UI Functions (F4/F5 rows)

| # | Feature | System Function | Description (from code) |
|:-:|---|---|---|
| 1 | Payment & Order Management | `OverdueOrderCancelJob.chay()` (`@Scheduled`, every 60 s) | Calls `OrderService.donQuaHan()` then `huyQuaHan(id)`: online orders still `pending_payment` after `payment_due_at` (order time + `freshfruit.thanh-toan.han-phut`, default 5 min) become `cancelled` with reason "Thanh toán quá hạn", `payment_status` = `expired`; writes a `release` stock document, refunds points, notifies the customer. Also run when the customer opens My Orders. |
| 2 | Payment & Order Management | Auto-complete delivered orders job | chưa có. Only the customer can move `delivered` → `completed` (`POST /api/don-hang/{id}/xac-nhan-da-nhan`). |
| 3 | Product & Inventory Management | FEFO reservation (`OrderService.reserve`, `OrderRepository.lotsFor`) | At order time, locks lots (`FOR UPDATE`) and reserves from the lot with the nearest `expires_on` (`status_code` = `passed`); writes `stock_documents` (`doc_type_code` = `reserve`) and `stock_document_lines`. Cancel or reject writes `release`. |
| 4 | Payment Gateway Integration | `PaymentService.vnpayBaoKetQua()` (IPN and Return URL) | Checks HMAC-SHA512 signature (`CongVnpay.dungChuKy`), transaction, amount, then `PaymentResult.quyetDinh`. Writes `payment_transactions` once (`status_code`, `exception_code`, `signature_valid` = 1, `payload`). Answers VNPay with `RspCode` 97/01/04/02/00. |
| 5 | Shopping Cart Management | Guest cart merge after login (`CartService.sauDangNhap`, `CartMerge`) | Called from `SecurityConfig.dangNhapThanhCong`. Account cart empty: moves the guest cart. Came from Checkout: merges. Otherwise asks the customer (merge or drop). Merge sums duplicate lines, max 99. Deletes guest cart and cookie `ff_guest`. |
| 6 | Checkout & Logistics | Shipping fee (`ShippingFee`) | Fixed base fee 15,000 VND for every order and zone (`ShippingFee.PHI_CO_DINH`), plus 20,000 VND bulk surcharge when total weight ≥ 30 kg (`freshfruit.ship.phu-phi-lo`, `freshfruit.ship.nguong-lo-kg`, defaults in `@Value`). No free shipping, no district fee, no time slot. |
| 7 | Notification Management | `NotificationService` calls in `OrderService` | COD: notify customer and shop at order time. Online: notify customer of the payment deadline; notify shop only after payment. Approve, reject, cancel, overdue cancel and confirm-received send `order_status` notifications. |

## 1.5 Entity Relationship Diagram: entity descriptions

ERD: `diagrams/erd-f4f5.drawio`.

| # | Entity | Description |
|---|---|---|
| 1 | `users` | Account of every role. Customer rows have `shop_id` = NULL. `email`, `phone` unique. |
| 2 | `carts` | One cart per account (`user_id` unique) or per guest (`guest_token` unique, cookie `ff_guest`). Exactly one of the two is set. |
| 3 | `cart_items` | Cart line: one SKU (`variant_id`) or one combo (`combo_id`), `quantity` > 0, `unit_price_when_added`. One line per SKU/combo per cart. |
| 4 | `orders` | Order header: ship-to snapshot, `zone_id`, `delivery_date` (order date), `ship_fee_snapshot`, voucher and point discounts, `status_code` (lookup `order_status`), `payment_method_code` (`cod`/`online`), `payment_status_code`, `payment_due_at`, unique `idempotency_key`. Not editable after insert (trigger). |
| 5 | `order_items` | Order line snapshot: `quantity`, `unit_price_snapshot`, `discount_snapshot` (= 0), `net_paid_snapshot` (line amount after voucher and point split). |
| 6 | `payment_transactions` | One VNPay payment attempt: `gateway_txn_ref`, `amount`, `status_code` (`created`/`success`/`failed`/`expired`), `exception_code` (`late_payment`/`paid_after_cancel`/`amount_mismatch`), `signature_valid`, `payload`, `expires_at`. |
| 7 | `vouchers` | Shop voucher: `code`, discount type and value, `max_discount`, `min_order_value`, `total_quantity`, validity period, private voucher (`recipient_user_id`). |
| 8 | `loyalty_transactions` | Point ledger: `txn_type_code` (`earn`, `redeem`, `refund_on_cancel`, `adjust`), signed `points`, optional `order_id`. |
| 9 | `stock_documents` | Stock document header. F4/F5 writes `reserve` (place order) and `release` (cancel, reject, overdue) linked by `order_id`. |
| 10 | `stock_document_lines` | Per-lot movement: `lot_id`, `variant_id`, `quantity_delta`, cost and price snapshots. |
| 11 | `lots` | Stock lot with `expires_on` and `status_code`; FEFO picks the nearest `expires_on`. |
| 12 | `product_variants` | Sellable SKU (`sku` unique) with pack size `quantity` and `weight_unit_id`. |

---

## 2.3.3 Guest & Customer Shopping Cart Management (UC-34, UC-35)

| Primary Actors | Guest, Customer | Secondary Actors | System (guest cart merge) |
|---|---|---|---|
| Description | As a Guest or Customer, I want to add SKUs or combos to a cart, change quantities, accept new prices and keep my guest cart after login, so that I can check out. | | |
| Preconditions | The SKU is on sale and has a current price, or the combo is on sale and has components. | | |
| Postconditions | • `cart_items` saved for the account cart (`carts.user_id`) or guest cart (`carts.guest_token`, cookie `ff_guest`, 7 days). • No stock is held by the cart. | | |
| Normal Sequence/Flow | 1. User clicks add to cart on a product or combo. 2. System calls `POST /api/gio-hang/dong` `{sku_id, so_luong}` or `POST /api/gio-hang/dong/combo` `{combo_id, so_luong}`. 3. System adds to the existing line (same SKU/combo) and checks max 99 per line and available stock (SKU), then saves `unit_price_when_added` = current price. 4. User opens Cart (`GET /gio-hang`); System shows price when added, current price, available stock, price-change and stopped-selling flags. 5. User types a quantity or clicks +/- (`PATCH /api/gio-hang/dong/{id}`, integer 1–99) or deletes a line after confirming (`DELETE /api/gio-hang/dong/{id}`). 6. User clicks Thanh toán: if not logged in, System redirects to `/dang-nhap`. 7. After login, System merges the guest cart (see 1.4.3 #5). | | |
| Alternative Sequences/Flows | Step 3.1_Over stock: System returns 409 "Sản phẩm tạm hết hàng." or "Chỉ còn N sản phẩm trong kho." and does not change the cart (no auto-cap). Step 3.2_Over 99: 409 "Mỗi sản phẩm trong giỏ tối đa 99, hãy giảm số lượng." Step 3.3_SKU stopped or no price: 409 "Sản phẩm đã ngừng bán hoặc chưa có giá." Step 4.1_Price changed: User clicks accept (`POST /api/gio-hang/chap-nhan-gia-moi`); System sets `unit_price_when_added` to the current price. Step 4.2_Bigger pack is cheaper: System suggests "Đổi" or "Mua thêm"; "Đổi" removes the old line and adds the same pack count to the new SKU; no longer cheaper → 409 "Ưu đãi đổi gói đã thay đổi, giỏ hàng vừa được cập nhật lại." Step 7.1_Both carts have items and login was not from Checkout: System asks "Gộp vào giỏ của bạn" or "Bỏ giỏ tạm" (`POST /api/gio-hang/gop` `{lua_chon: gop|bo}`). | | |

## 2.4.1 Checkout & Place Order (UC-36, UC-37)

| Primary Actors | Customer | Secondary Actors | FEFO reservation, Voucher service, Reward point service |
|---|---|---|---|
| Description | As a Customer, I want to choose a delivery address, voucher, points and payment method and place my order, so that the shop reserves the goods for me. | | |
| Preconditions | Customer is logged in (role `CUSTOMER`), the account cart is not empty, the customer has an address in an open delivery zone. | | |
| Postconditions | • One `orders` row: COD → `pending_confirm`; online → `pending_payment` with `payment_due_at` = now + 5 min. • `order_items` with `net_paid_snapshot`. • Points deducted (`loyalty_transactions` `redeem`). • `reserve` stock document by FEFO. • Cart cleared. • Notifications as in 1.4.3 #7. | | |
| Normal Sequence/Flow | 1. Customer clicks Thanh toán in the cart. 2. System opens Checkout with step 1 Địa chỉ giao hàng, step 2 Ưu đãi (voucher, points), step 3 Phương thức thanh toán, and the Đơn hàng summary. 3. Each time the customer changes address, voucher, points or cart, System calls `POST /api/dat-hang/tinh-tam` and shows subtotal, shipping fee with explanation, voucher discount, point discount, total. No delivery date or time slot. 4. Customer clicks Đặt hàng. 5. System sends `POST /api/don-hang` `{dia_chi_id, phuong_thuc, khoa_chong_trung, voucher_id?, diem_su_dung?, tam_tinh?}`. 6. In one transaction System locks cart → voucher → user (points) → lots, re-reads the cart, checks prices and stock, creates the order, deducts points, reserves stock, clears the cart. 7. COD: System opens Order Placed (`/dat-hang/thanh-cong?id=`). Online: System creates a payment transaction (`POST /api/thanh-toan/tao-link`) and opens the VNPay screen (UC-42). | | |
| Alternative Sequences/Flows | Step 3.1_Address zone closed: 409 "Vùng giao của địa chỉ đã đóng." Step 3.2_Voucher invalid: "Voucher không tồn tại, đã hết hiệu lực hoặc không dành cho bạn." / "Voucher đã hết lượt sử dụng." / "Bạn đã sử dụng voucher này đủ số lần cho phép." Step 3.3_Points over balance: "Bạn chỉ còn N điểm." Step 4.1_No address: "Hãy chọn hoặc thêm địa chỉ giao hàng." Step 6.1_Cart empty (another tab already ordered): 409 "Giỏ hàng đang trống." Step 6.2_Price changed since preview: 409 `PRICE_CHANGED` "Giá sản phẩm đã thay đổi. Vui lòng kiểm tra lại tổng tiền." Step 6.3_Not enough stock: 409 "{tên} không đủ hàng trong kho." Step 6.4_COD over 5,000,000 VND: 400 "Đơn trên 5.000.000 đ không thanh toán khi nhận hàng được. Vui lòng chọn VNPay." Step 5.1_Same `khoa_chong_trung` sent again (double click, retry): System returns the existing order id, no new order. | | |

## 2.4.2 Pay via Online Payment Gateway (VNPay) (UC-42, UC-43, UC-41)

| Primary Actors | Customer | Secondary Actors | VNPay, System (overdue job) |
|---|---|---|---|
| Description | As a Customer, I want to pay an online order through VNPay before the deadline, so that the shop receives my order. | | |
| Preconditions | Order is `online`, `pending_payment`, before `payment_due_at`. VNPay TMN code and hash secret are configured. | | |
| Postconditions | • Success: `payment_transactions.status_code` = `success`, `signature_valid` = 1; order `pending_payment` → `pending_confirm`, `payment_status_code` = `paid`; shop notified. • Failure: transaction `failed`, order unchanged until the deadline. | | |
| Normal Sequence/Flow | 1. System shows the VNPay screen with a countdown to `payment_due_at`. 2. Customer clicks Thanh toán qua VNPay; System calls `POST /api/thanh-toan/vnpay/{ma}` and redirects to the signed VNPay 2.1.0 URL (`vnp_ExpireDate` = deadline). 3. Customer pays on VNPay. 4. VNPay calls `GET /api/thanh-toan/vnpay-ipn`; System checks signature, transaction, amount, then records the result once. 5. VNPay sends the customer to `GET /thanh-toan/vnpay-tra-ve`; System records the same result if IPN has not arrived and redirects to `/thanh-toan/ket-qua?ma=`. 6. Result screen reads `GET /api/thanh-toan/ket-qua?ma=` and shows "Thanh toán thành công". | | |
| Alternative Sequences/Flows | Step 3.1_Payment failed: transaction `failed`; result screen "Chưa thanh toán thành công" with retry before the deadline (`POST /api/thanh-toan/tao-link`). Step 3.2_Customer switches to COD (`POST /api/thanh-toan/doi-sang-cod`, total ≤ 5,000,000 VND): open transactions → `expired`, order → `pending_confirm`. Step 4.1_Wrong signature: RspCode 97, nothing written. Step 4.2_Wrong amount: RspCode 04. Step 4.3_Same result sent again: RspCode 02, nothing written twice. Step 4.4_Paid after deadline: `success` + `late_payment`, order not reopened ("Thanh toán sau hạn"). Step 4.5_Paid after cancel: `success` + `paid_after_cancel` ("Đơn đã bị hủy"). Step 4.6_Paid after switching to COD: `success` + `late_payment`, order unchanged. Step 1.1_Deadline passes (UC-43): job cancels the order "Thanh toán quá hạn", releases stock, refunds points; page shows "Thanh toán quá hạn. Đơn hàng đã bị hủy." UC-41 (manual exception handling screen): chưa có; exceptions are only recorded in `exception_code`. | | |

## 2.4.3 Order Tracking & Customer Order Cancellation (UC-38, UC-39)

| Primary Actors | Customer | Secondary Actors | System (stock release, point refund) |
|---|---|---|---|
| Description | As a Customer, I want to see my orders and their status history, cancel an order before approval, confirm receipt and buy again. | | |
| Preconditions | Customer is logged in. Only own orders are visible (other orders → 404 "Không có đơn này."). | | |
| Postconditions | • Cancel: order `cancelled` with reason, `release` stock document, points refunded, voucher use returned (status `cancelled` has `counts_voucher_usage` = false). • Confirm receipt: `delivered` → `completed`, points earned once. | | |
| Normal Sequence/Flow | 1. Customer opens Đơn hàng của tôi (`GET /api/don-hang`): order code, date, items, total, payment method, status badge, cancel reason; filter by status and search by code. 2. Customer opens an order (`GET /api/don-hang/{id}`): items, subtotal, shipping fee, discounts, total, recipient, address, payment status, status history (`order_status_history`). 3. For `pending_payment` / `pending_confirm`, Customer clicks Hủy đơn, picks a reason ("Đổi ý, không muốn mua nữa", "Đặt nhầm sản phẩm", "Muốn đổi địa chỉ giao hàng", "Lý do khác") and optional note (max 400 characters on screen, 500 on server). 4. System cancels (`POST /api/don-hang/{id}/huy`) and shows "Đã hủy đơn". 5. For `delivered`, Customer clicks confirm received (`POST /api/don-hang/{id}/xac-nhan-da-nhan`). | | |
| Alternative Sequences/Flows | Step 3.1_Order already approved: 409 "Đơn đã được duyệt, không hủy được." Step 5.1_Order not delivered: 409 "Chỉ xác nhận được đơn đã giao." Step 2.1_Online order pending payment: "Tiếp tục thanh toán" with countdown (UC-42). Step 2.2_Buy again (`cancelled`, `rejected`, `delivery_failed`, `delivered`, `completed`): `POST /api/don-hang/{id}/mua-lai` adds available items to the cart at current price (max 99, not over stock) and lists skipped items. | | |

## 2.4.4 Shop Order Approval & Order Fulfillment (UC-40)

| Primary Actors | Shop Owner | Secondary Actors | Staff, Warehouse Staff (notified) |
|---|---|---|---|
| Description | As a Shop Owner, I want to review new orders and approve or reject them, so that the warehouse can pick and ship approved orders. | | |
| Preconditions | Order is `pending_confirm` (COD order, or online order already paid). | | |
| Postconditions | • Approve: `pending_confirm` → `confirmed`; customer, Staff and Warehouse Staff notified. • Reject: `rejected` with reason, `release` stock document, points refunded, voucher use returned (status `rejected` has `counts_voucher_usage` = false), customer notified. | | |
| Normal Sequence/Flow | 1. Shop Owner opens Đơn hàng (`/shop-owner/don-hang`); System lists orders (`GET /api/quan-tri/don-hang?trangThai=`) with search by code or customer name and filters by status and payment method. 2. Shop Owner opens an order (`GET /api/quan-tri/don-hang/{id}`) and may see a cost warning (`GET /api/quan-tri/don-hang/{id}/canh-bao-gia-von`). 3. Shop Owner clicks Duyệt (`POST /api/quan-tri/don-hang/{id}/duyet`). 4. System shows "Đã duyệt đơn, đơn chuyển sang kho." Warehouse then moves `confirmed` → `picking` → `shipped_out` (`POST /api/quan-tri/don-hang/{id}/xuat-kho`, outside F4/F5). | | |
| Alternative Sequences/Flows | Step 3.1_Reject: Shop Owner enters a reason (required, max 500) and clicks Từ chối (`POST /api/quan-tri/don-hang/{id}/tu-choi`); System shows "Đã từ chối đơn, hàng giữ được nhả về kho." Empty reason → 400 "Cần ghi lý do từ chối." Step 3.2_Another user already changed the order: 409 (conditional update). | | |

---

## 3. Functional Requirements (F4/F5 screens)

Common: every changing call goes through `postJson()` in `static/js/main.js` (CSRF token). Errors come back as JSON `{errorCode, message, requestId, field?}` (`ApiExceptionHandler`) and are shown as a toast.

### 3.x.1 Shopping Cart (guest and customer)

[chụp màn hình: Giỏ hàng]

URL `/gio-hang`, template `customer/cart/gio-hang.html`, JS `static/js/customer/gio-hang.js`. UC-34, UC-35. Shows lines, price changes, pack-change suggestions, summary, checkout button, merge dialog.

| Field Name | Description |
|---|---|
| Quantity (per line) | Integer, min 1, max 99 (`MAX_QTY`, `@Min(1) @Max(99)` in `CartItemRequest`). Initial: current line quantity. Outside 1–99: toast "Số lượng phải từ 1 đến 99." and the old value returns. Also +/- buttons. |
| Delete line | Asks for confirmation, then `DELETE /api/gio-hang/dong/{id}`. |
| Accept new prices (`acceptPrices`) | Hidden unless some line changed price. `POST /api/gio-hang/chap-nhan-gia-moi`. |
| Pack suggestion: Đổi / Mua thêm / Từ chối | Shown when a bigger pack of the same product is not more expensive per unit and has stock. |
| Thanh toán (`goCheckout`) | Disabled when the cart is empty, a line stopped selling, or a line is over available stock. Goes to `/thanh-toan` (login first for guests). |
| ***Merge dialog*** | |
| Gộp vào giỏ của bạn / Bỏ giỏ tạm | `POST /api/gio-hang/gop` `{lua_chon}`: `gop` or `bo`, other value → 400 "Chọn gop hoặc bo." |

### 3.x.2 Checkout

[chụp màn hình: Thanh toán]

URL `/thanh-toan`, template `customer/checkout/thanh-toan.html`, JS `static/js/customer/thanh-toan.js`. UC-36, UC-37. Also used with `?don=` to retry payment or switch to COD for an existing order.

| Field Name | Description |
|---|---|
| ***1 Địa chỉ giao hàng*** | |
| Address (`name="addr"` radio) | Required (`@NotNull dia_chi_id`). Initial: customer's default address. Button "Thêm địa chỉ" (`addAddress`). Must belong to the customer and an open zone. |
| ***2 Ưu đãi*** | |
| Voucher (`ckVoucher` select) | Optional (`voucher_id` may be null). Options: vouchers valid for the customer. |
| Points (`ckPoints`) | Integer, min 0 (`@PositiveOrZero diem_su_dung`), default 0. Max = point balance ("Bạn chỉ còn {N} điểm.") and the per-order cap ("Đơn này chỉ được dùng tối đa {N} điểm ({P}% giá trị hàng)."), `RewardPointService`. Disabled until loaded. |
| ***3 Phương thức thanh toán*** | |
| Payment method (`name="pay"` radio) | `cod` (default) or `online` (`@Pattern "cod|online"`). COD not allowed when total > 5,000,000 VND. |
| ***Đơn hàng (summary)*** | |
| Subtotal, shipping fee + explanation, voucher discount, point discount, total | Read-only, from `POST /api/dat-hang/tinh-tam`. Shipping: 15,000 VND, + 20,000 VND when ≥ 30 kg. |
| Đặt hàng (`placeOrder`) | Sends `khoa_chong_trung` (browser-generated, required) and `tam_tinh` (subtotal the customer saw). |

### 3.x.3 Order Placed (COD)

[chụp màn hình: Đặt hàng thành công]

URL `/dat-hang/thanh-cong?id=`, template `customer/checkout/dat-hang-thanh-cong.html`. UC-37. Shows "Đặt hàng thành công" and a link to `/don-hang-cua-toi`. No input fields.

### 3.x.4 VNPay Payment (redirect)

[chụp màn hình: Thanh toán VNPay]

URL `/thanh-toan/vnpay?ma=`, template `customer/payment/cong-gia-lap.html`, JS `static/js/customer/cong-gia-lap.js`. UC-42. Shows amount and countdown to the deadline ("Đã hết hạn" at 0) and the button that calls `POST /api/thanh-toan/vnpay/{ma}` then goes to VNPay. No input fields. VNPay not configured → 409 "Thanh toán VNPay đang tạm gián đoạn. Bạn vui lòng thử lại sau ít phút."

### 3.x.5 Payment Result

[chụp màn hình: Kết quả thanh toán]

URL `/thanh-toan/ket-qua?ma=`, template `customer/payment/ket-qua-thanh-toan.html`, JS `static/js/customer/ket-qua-thanh-toan.js`. UC-42. Read-only (`GET /api/thanh-toan/ket-qua?ma=`).

| Field Name | Description |
|---|---|
| Title + message | One of: "Thanh toán thành công", "Chưa thanh toán thành công" (retry before the deadline), "Thanh toán sau hạn", "Đơn đã bị hủy", "Đơn không còn chờ thanh toán", "Không tìm thấy giao dịch". |
| Thanh toán lại | Only while retry is allowed (`co_the_tra_lai`). `POST /api/thanh-toan/tao-link`. |
| Xem chi tiết đơn hàng | Link to `/don-hang-cua-toi/{id}`. |

### 3.x.6 My Orders

[chụp màn hình: Đơn hàng của tôi]

URL `/don-hang-cua-toi`, template `customer/order/don-hang.html`, JS `static/js/customer/don-hang.js`. UC-38. No paging; filter and search in the browser.

| Field Name | Description |
|---|---|
| Search (`orderSearch`) | Free text, matches order code. |
| Status filter | Only statuses the customer has. Labels: Chờ thanh toán, Chờ xác nhận, Đã xác nhận, Đang nhặt hàng, Đã xuất kho, Đang giao, Đã giao, Hoàn tất, Đã hủy, Bị từ chối, Giao thất bại, đã nhận hàng hoàn (`STATUS` in `static/js/demo/cua-hang.js`). |
| Row | Order code (link), order date, items, total, payment method, status badge, cancel reason; buttons Thanh toán (with countdown), Mua lại. |

### 3.x.7 Order Details

[chụp màn hình: Chi tiết đơn hàng]

URL `/don-hang-cua-toi/{id}`, template `customer/order/don-hang-chi-tiet.html`, JS `static/js/customer/don-hang.js`. UC-38, UC-39.

| Field Name | Description |
|---|---|
| Items, amounts, recipient, address, payment method and status, status history | Read-only from `GET /api/don-hang/{id}`. Combo lines list components. |
| ***Cancel dialog*** | |
| Lý do hủy (`cancelReason`) | Required select: "Đổi ý, không muốn mua nữa", "Đặt nhầm sản phẩm", "Muốn đổi địa chỉ giao hàng", "Lý do khác". |
| Ghi chú thêm (`cancelNote`) | Optional, max 400 characters on screen; server accepts `ly_do` up to 500 (`ReasonRequest`). |
| Xác nhận đã nhận | Only for `delivered`. |

### 3.x.8 Shop Order List & Detail

[chụp màn hình: Shop - Đơn hàng]

URL `/shop-owner/don-hang` (detail with `?id=`), template `shop-owner/order/don-hang.html`, JS `static/js/shop-owner/don-hang.js`. UC-40.

| Field Name | Description |
|---|---|
| Search (`adminOrderSearch`) | Order code or customer name. |
| Status (`adminOrderStatus`) | Statuses present in the list plus `pending_confirm`, `pending_payment`, `confirmed`, `rejected`. |
| Payment (`adminOrderPay`) | Mọi phương thức / COD / VNPay. |
| Duyệt | Only `pending_confirm`. |
| ***Reject dialog*** | |
| Lý do từ chối (`rejectReason`) | Required, max 500. Screen also asks for at least 5 characters ("Nhập lý do từ chối (ít nhất 5 ký tự)"); server only checks not blank. |

---

## 4. Non-Functional Requirements (F4/F5)

| ID *(proposed)* | Area | Requirement (measurable) | Source |
|---|---|---|---|
| NFR-F4-01 | Security: roles | 100% of calls to `/api/dat-hang/**`, `/api/don-hang/**`, `/api/thanh-toan/**` (except the 2 VNPay callbacks) from a non-`CUSTOMER` role return 403. Approve/reject from any role except Shop Owner returns 403. | `SecurityConfig.java:61-63, 100`; `OrderApiPermissionTest` |
| NFR-F4-02 | Security: CSRF | Every POST/PATCH/DELETE from the browser carries the CSRF token (`postJson()`); a request without it is rejected with 403. CSRF is never turned off. | `static/js/main.js`, `AGENTS.md §6` |
| NFR-F4-03 | Security: VNPay | 100% of VNPay callbacks with a wrong HMAC-SHA512 signature write nothing (RspCode 97). Hash secret is never in the repo. | `PaymentService.vnpayBaoKetQua` |
| NFR-F4-04 | Data ownership | A customer reading or changing another customer's order gets 404; retry with another customer's `khoa_chong_trung` gets 409. | `OrderService.chuDon`, `OrderPlaceRetryTest` |
| NFR-F4-05 | No duplicate orders | Sending the same `khoa_chong_trung` N times creates exactly 1 order (unique `uq_orders_idem`). Two tabs ordering from one cart create 1 order; the other gets 409 "Giỏ hàng đang trống." | `OrderService.place`, `CartRepository.khoaGio` |
| NFR-F4-06 | Concurrency: stock | Two orders for the last unit: exactly one succeeds, the other gets 409 (lots locked `FOR UPDATE`). Available stock never goes below 0. | `OrderRepository.lotsFor` |
| NFR-F4-07 | Concurrency: payment | IPN and Return URL arriving together record the result exactly once. | `PaymentRepository.khoaGiaoDich`, `ghiKetQua` |
| NFR-F4-08 | Limits | Each cart line holds 1–99 units on every path (add, add combo, change quantity, change pack, merge, buy again). | `CartService.checkMax`, `CartMerge.TOI_DA` |
| NFR-F4-09 | Payment deadline | Online orders unpaid after `payment_due_at` (5 min) are cancelled within 1 job cycle (60 s) or when the customer opens My Orders. | `OverdueOrderCancelJob` |
| NFR-F4-10 | Error response | Every API error returns JSON `{errorCode, message, requestId, field?}` with 400 (validation), 404 (not found or not owner) or 409 (state/stock conflict), and a Vietnamese message shown to the user. | `ApiExceptionHandler` |
| NFR-F4-11 | Money and time | Money is `BigDecimal`/VND, never `double`. Times are stored UTC and shown in `Asia/Ho_Chi_Minh`. | `AGENTS.md §3` |
| NFR-F4-12 | Performance | chưa có (no measured target in code or documents). | — |

---

## 5.1 Business Rules (F4/F5)

Existing SRS IDs are kept; rows marked *(proposed)* are new IDs.

| ID | Rule Name | Rule Definition (as implemented) |
|---|---|---|
| BR-03 | FEFO Stock Allocation | Stock is reserved at order placement (not at approval) from `passed` lots with the nearest `expires_on`. |
| BR-06 | Unpaid Online Order Auto-Cancellation | Online orders unpaid after `payment_due_at` = order time + 5 minutes (`freshfruit.thanh-toan.han-phut`) are cancelled with reason "Thanh toán quá hạn", stock released, points refunded, voucher use returned (status `cancelled` is not counted). |
| BR-08 | Automatic Order Completion | chưa có in code. Orders reach `completed` only when the customer confirms receipt. |
| BR-10 | Delivery Area Restriction | An address must be in an open `delivery_zones` zone; closed zone → "Vùng giao của địa chỉ đã đóng." |
| BR-16 *(proposed)* | Cart line limit | Each cart line: integer 1–99. Over-stock add or change is rejected (409), not capped. |
| BR-17 *(proposed)* | Guest cart | Guest cart lives in `carts.guest_token` (cookie `ff_guest`, 7 days). Ordering requires login. Merge sums duplicate lines up to 99. |
| BR-18 *(proposed)* | Shipping fee | Fee = 15,000 VND fixed + 20,000 VND if total weight ≥ 30 kg. No free shipping. Fee is frozen in `orders.ship_fee_snapshot`. |
| BR-19 *(proposed)* | COD limit | COD is not allowed when the order total > 5,000,000 VND. |
| BR-20 *(proposed)* | Idempotent order placement | Same `khoa_chong_trung` returns the same order. |
| BR-21 *(proposed)* | Price at order time | The order uses the current price at placement; if it differs from the subtotal the customer saw, 409 `PRICE_CHANGED`. |
| BR-22 *(proposed)* | Discount split | Voucher + point discount is split over lines by amount (rounded down to 1 VND, remainder from the first line) into `net_paid_snapshot`; `discount_snapshot` = 0. |
| BR-23 *(proposed)* | Customer cancellation | Customer may cancel only `pending_payment` or `pending_confirm`. Cancel releases stock and refunds points. The voucher use is returned. Voucher usage counts only orders whose status has `counts_voucher_usage` = true in `lookup_values.meta` (`fn_meta_flag`, voucher code owned by the voucher feature; F4/F5 only calls it). On the local DB `cancelled`, `rejected` and `delivery_failed` are not counted, so the customer can use the voucher again. |
| BR-24 *(proposed)* | Shop rejection | Reject only from `pending_confirm`, reason required; releases stock, refunds points and returns the voucher use (status `rejected` has `counts_voucher_usage` = false). No automatic money refund. |
| BR-25 *(proposed)* | Payment exceptions | Money arriving after the deadline, after switching to COD → `late_payment`; after cancel → `paid_after_cancel`. Order is never reopened; handled by the shop outside the system. |
| BR-26 *(proposed)* | Signature flag | `payment_transactions.signature_valid` = 1 only for results whose VNPay signature was verified. Refund and revenue count only those as collected. |

## 5.2 System Messages (F4/F5)

MSG26–MSG31 are referenced by the SRS template (2.3.3–2.4.4) but are not defined in its 5.2; they are filled here from code. MSG32 onward are *(proposed)*. Content is the exact Vietnamese text in code.

| Message Code | Message Type | Trigger Context | Displayed Content |
|---|---|---|---|
| MSG12 | Toast (Error) | Not enough stock at order placement | "{tên sản phẩm} không đủ hàng trong kho." |
| MSG13 | Toast (Error) | Address zone closed | "Vùng giao của địa chỉ đã đóng." |
| MSG14 | Page | COD order placed | "Đặt hàng thành công" |
| MSG15 | Page (Warning) | VNPay payment failed, still before deadline | "Chưa thanh toán thành công" + "Vui lòng thanh toán lại trước {hạn}." |
| MSG16 | Toast (Error) | Payment deadline passed | "Thanh toán quá hạn. Đơn hàng đã bị hủy." |
| MSG26 | Toast (Error) | Add/change quantity over available stock | "Sản phẩm tạm hết hàng." / "Chỉ còn {N} sản phẩm trong kho." |
| MSG27 | Toast (Error) | Stock gone at checkout | same as MSG12 |
| MSG28 | Page (Warning) | Payment failed | same as MSG15 |
| MSG29 | Toast (Success) | Customer cancelled order | "Đã hủy đơn" |
| MSG30 | Toast (Error) | Cancel an approved order | "Đơn đã được duyệt, không hủy được." |
| MSG31 | Toast (Success) | Shop rejected order | "Đã từ chối đơn, hàng giữ được nhả về kho." |
| MSG32 *(proposed)* | Toast (Error) | Line over 99 | "Mỗi sản phẩm trong giỏ tối đa 99, hãy giảm số lượng." |
| MSG33 *(proposed)* | Toast (Error) | Quantity typed outside 1–99 | "Số lượng phải từ 1 đến 99." |
| MSG34 *(proposed)* | Toast (Error) | SKU stopped or no price | "Sản phẩm đã ngừng bán hoặc chưa có giá." |
| MSG35 *(proposed)* | Toast (Error) | Cart empty at order (e.g. second tab) | "Giỏ hàng đang trống." |
| MSG36 *(proposed)* | Toast (Error) | Price changed between preview and order | "Giá sản phẩm đã thay đổi. Vui lòng kiểm tra lại tổng tiền." |
| MSG37 *(proposed)* | Toast (Error) | Price changed in cart | "Giá sản phẩm có sự thay đổi, xin vui lòng kiểm tra lại đơn hàng trước khi thanh toán." |
| MSG38 *(proposed)* | Under field (Red) | COD over 5,000,000 VND | "Đơn trên 5.000.000 đ không thanh toán khi nhận hàng được. Vui lòng chọn VNPay." |
| MSG39 *(proposed)* | Toast (Error) | No address chosen | "Hãy chọn hoặc thêm địa chỉ giao hàng." |
| MSG40 *(proposed)* | Toast (Error) | Voucher invalid | "Voucher không tồn tại, đã hết hiệu lực hoặc không dành cho bạn." |
| MSG41 *(proposed)* | Toast (Error) | Voucher used up | "Voucher đã hết lượt sử dụng." / "Bạn đã sử dụng voucher này đủ số lần cho phép." |
| MSG42 *(proposed)* | Under field (Red) | Points over balance | "Bạn chỉ còn {N} điểm." |
| MSG43 *(proposed)* | Toast (Error) | VNPay not configured | "Thanh toán VNPay đang tạm gián đoạn. Bạn vui lòng thử lại sau ít phút." |
| MSG44 *(proposed)* | Page (Success) | VNPay paid | "Thanh toán thành công" + "Cửa hàng đã nhận {số tiền} cho đơn {mã}. Đơn đang chờ cửa hàng xác nhận." |
| MSG45 *(proposed)* | Page (Warning) | Paid after deadline / after switching to COD | "Thanh toán sau hạn" |
| MSG46 *(proposed)* | Page (Error) | Paid after cancel | "Đơn đã bị hủy" + "Cửa hàng sẽ liên hệ để hoàn tiền." |
| MSG47 *(proposed)* | Toast (Error) | Confirm receipt of a not-delivered order | "Chỉ xác nhận được đơn đã giao." |
| MSG48 *(proposed)* | Toast (Success) | Shop approved order | "Đã duyệt đơn, đơn chuyển sang kho." |
| MSG49 *(proposed)* | Under field (Red) | Reject without reason | "Cần ghi lý do từ chối." |
| MSG50 *(proposed)* | Toast (Error) | Pack change no longer cheaper | "Ưu đãi đổi gói đã thay đổi, giỏ hàng vừa được cập nhật lại." |
| MSG51 *(proposed)* | Toast (Error) | Order of another customer / missing | "Không có đơn này." |
