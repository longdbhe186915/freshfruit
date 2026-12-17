# Quy ước giao diện FreshFruit

Quy ước này áp dụng cho mọi actor. Mọi trang mới phải nhìn và hoạt động giống các trang cùng khung đã có. Không tự thiết kế lại.

Nguồn chuẩn (đọc trước khi làm trang):

| File | Vai trò |
|---|---|
| `static/css/main.css` | Màu, khoảng cách, component dùng chung. Nạp trước các file riêng. |
| `static/css/customer/customer.css` | CSS riêng guest, customer, field-staff. Nạp sau `main.css` bởi `layout/customer.html`. |
| `static/css/admin/admin.css` | CSS riêng admin, shop-owner, staff (sidebar, header admin, back-office). Nạp sau `main.css` bởi `layout/admin.html`. |
| `templates/layout/customer.html` | Fragment `head`, `header`, `footer`, `scripts` cho guest, customer, field-staff. |
| `templates/layout/admin.html` | Fragment `head`, `sidebar`, `header`, `scripts` cho admin, shop-owner, staff. ||
| `static/js/shared/ui.js` | Tiện ích dùng chung (`toast`, `openModal`, `money`...). |
| `static/js/demo/` | JS mock của các trang demo. Xóa khi backend xong. |
| `static/js/main.js` | `postJson()` gửi dữ liệu kèm CSRF. |

Trang mẫu nên copy: khách → `customer/cart/gio-hang.html`; quản trị có bảng + modal → `shop-owner/voucher/voucher.html`. Trang cũ có thể còn viết JS hoặc `style` trong HTML, không copy phần đó.

## 1. Luật bắt buộc

1. Chỉ dùng class có sẵn trong `main.css` và file CSS của khu mình. Thiếu component: dùng chung nhiều khu thì thêm vào `main.css`, chỉ một khu dùng thì thêm vào `customer.css` hoặc `admin.css` (đúng mục, dùng biến `var(--...)`).
2. Không viết mã màu, bóng, bo góc trực tiếp. Dùng biến ở mục 2.
3. Local outline SVG icons are allowed in admin/sidebar and delivery UI by user request (17/12/2026). Use shared/icons.html and images/ui/admin-icons.svg, currentColor, aria-hidden=true when accompanied by text. No emoji, icon font or external CDN. Keep functional controls labelled.
4. Không thêm Bootstrap, Tailwind. Font chỉ dùng Inter có sẵn trong dự án (mục 2), không thêm font khác, không nạp từ CDN.
5. Mọi trang dùng fragment của `layout/`, không copy header, sidebar, footer.
6. HTML, CSS, JS để riêng file. HTML không chứa `<style>`, `style="..."`, `onclick="..."` (và các thuộc tính `on...` khác) hay code trong thẻ `<script>`.
7. Chữ trên giao diện tiếng Việt có dấu. URL tiếng Việt không dấu, kebab-case (`/admin/khuyen-mai`).
8. Tiền hiển thị bằng `money(n)` → `120.000 đ`. Ngày bằng `fmtDate(d)` → `09/12/2026`.

## 2. Biến thiết kế (`:root` trong `main.css`)

| Biến | Giá trị | Dùng cho |
|---|---|---|
| `--color-primary` | `#2e7d32` | Nút chính, link, giá, trạng thái active |
| `--color-primary-dark` | `#1b5e20` | Hover nút chính, chữ trên nền xanh nhạt |
| `--color-primary-light` | `#e8f5e9` | Nền mục đang chọn, nền hover |
| `--color-accent` | `#f9a825` | Cảnh báo (toast `warning`) |
| `--color-danger` / `-light` | `#c62828` / `#ffebee` | Xóa, lỗi |
| `--color-text` / `--color-muted` | `#1f2933` / `#667085` | Chữ chính / chữ phụ |
| `--color-border` | `#e4e7ec` | Viền card, bảng, input |
| `--color-bg-soft` | `#f6f8f7` | Nền trang admin, header bảng |
| `--radius` / `--radius-sm` | `12px` / `8px` | Card, modal / nút, input |
| `--shadow-sm`, `--shadow`, `--shadow-lg` | | Card / dropdown, hover / modal |

Font: Inter (variable, weight 100–900), file `static/css/fonts/InterVariable.woff2`, giấy phép OFL (`LICENSE.txt` cùng thư mục). Khai báo `@font-face` trong `main.css`, dùng qua `var(--font)`; dự phòng là font hệ thống. Ô nhập, nút dùng `font: inherit`.

Màn hình: `1024px`, `900px` (sidebar admin thành menu trượt), `768px` (mobile).

## 3. Khung trang

### Khung khách hàng (guest, customer, field-staff)

```html
<!DOCTYPE html>
<html lang="vi" xmlns:th="http://www.thymeleaf.org">
<head th:replace="~{layout/customer :: head('Tiêu đề tab')}"></head>
<body data-page="ten-trang">
<header th:replace="~{layout/customer :: header('shop')}"></header>  <!-- home | shop | orders -->

<main class="container">
    <div class="page-head mt-24">
        <div>
            <h1>Tiêu đề trang</h1>
            <p class="muted">Mô tả một dòng.</p>
        </div>
    </div>
    <!-- nội dung -->
</main>

<footer th:replace="~{layout/customer :: footer}"></footer>
<th:block th:replace="~{layout/customer :: scripts}"></th:block>
</body>
</html>
```

### Khung quản trị (admin, shop-owner, staff)

```html
<!DOCTYPE html>
<html lang="vi" xmlns:th="http://www.thymeleaf.org">
<head th:replace="~{layout/admin :: head('Tiêu đề tab')}"></head>
<body data-page="admin-ten-trang">
<div class="admin-shell">
    <aside th:replace="~{layout/admin :: sidebar('khoa-menu')}"></aside>
    <div class="admin-main">
        <header th:replace="~{layout/admin :: header('Tiêu đề trên thanh header')}"></header>
        <main class="admin-content">
            <div class="page-head">
                <div>
                    <h1>Tiêu đề trang</h1>
                    <p>Mô tả một dòng.</p>
                </div>
                <button class="btn btn-primary" type="button">+ Thêm mới</button>
            </div>
            <!-- toolbar + card bảng -->
        </main>
    </div>
</div>
<th:block th:replace="~{layout/admin :: scripts}"></th:block>
</body>
</html>
```

Trang admin mới cần mục menu: thêm một dòng `<a class="nav-item">` vào `layout/admin.html`, đúng nhóm (`Tổng quan`, `Bán hàng`, `Hàng hoá`, `Khác`), với khóa `active` mới.

## 4. Component

| Cần | Dùng |
|---|---|
| Nút | `btn` + `btn-primary` (hành động chính, 1 nút/khu vực), `btn-outline` (phụ, Hủy), `btn-ghost` (ít quan trọng), `btn-danger` (xóa). Cỡ: `btn-sm`, `btn-block`. Nút trên header (Giỏ hàng, Menu, Thông báo): `header-btn`. |
| Khung nội dung | `card` > `card-header` (có `h3`) + `card-body` |
| Bảng | `card` > `table-wrap` > `table.data-table`; cột thao tác `td.cell-actions`; dưới bảng `div.pagination` |
| Thanh lọc | `toolbar` > `div.search` > `input.input`, `select.select`, `span.spacer`, đếm `span.muted.small` |
| Form | `form-grid` (2 cột, `.full` chiếm cả dòng) > `field` > `label` + `input/select/textarea` + `small` gợi ý |
| Trạng thái | `badge` + `badge-success` / `-warning` / `-danger` / `-info` |
| Hộp thoại | `modal-backdrop#id` > `modal` (`modal-sm` nếu ngắn) > `modal-header`, `modal-body`, `modal-footer` (Hủy `btn-outline` trước, Lưu `btn-primary` sau). Nút đóng ở header modal: `<button class="btn btn-ghost btn-sm" type="button" data-modal-close>Đóng</button>` |
| Rỗng | `empty-state` > câu ngắn + nút hành động |
| Số liệu admin | `stat-grid` > `card.stat-card` > `div` chứa `.value` + `.label` |
| Tổng tiền | `summary-list` > `summary-row`, dòng cuối `summary-row total` |
| Chữ phụ | `muted`, `small`, `text-danger`, `text-success`; khoảng cách `mt-16`, `mt-24` |

Ví dụ bảng có thao tác:

```html
<div class="card">
    <div class="table-wrap">
        <table class="data-table">
            <thead><tr><th>Tên</th><th>Trạng thái</th><th>Thao tác</th></tr></thead>
            <tbody>
            <tr>
                <td>Táo Envy</td>
                <td><span class="badge badge-success">Đang bán</span></td>
                <td class="cell-actions">
                    <button class="btn btn-outline btn-sm" type="button">Sửa</button>
                    <button class="btn btn-danger btn-sm" type="button">Xóa</button>
                </td>
            </tr>
            </tbody>
        </table>
    </div>
    <div class="pagination"></div>
</div>
```

### Popup và màn riêng

- Popup chỉ chứa tối đa 1 giao dịch (một thao tác ghi dữ liệu).
- Từ 2 giao dịch trở lên thì tách thành màn riêng.
- Không mở popup chồng popup.

## 5. JavaScript

- JavaScript thuần, không jQuery, không framework.
- Mỗi trang có `<body data-page="...">`. JS của feature mới viết trong file riêng `static/js/<actor>/<feature>.js` (ví dụ `static/js/shop-owner/voucher.js`), không thêm vào `js/demo/` để tránh xung đột khi merge. Nạp sau fragment `scripts`:

  ```html
  <th:block th:replace="~{layout/admin :: scripts}"></th:block>
  <script th:src="@{/js/shop-owner/voucher.js}"></script>
  ```

  ```js
  document.addEventListener('DOMContentLoaded', () => {
      if (document.body.dataset.page !== 'admin-vouchers') return;
      // ...
  });
  ```
- Gắn sự kiện bằng `addEventListener` trong file JS.
- Dùng lại tiện ích của `shared/ui.js`: `$`, `$$`, `money`, `fmtDate`, `esc`, `toast(msg, 'success'|'warning'|'error')`, `openModal(id)`, `closeModalFrom(el)`, `openConfirm(msg, onOk)`, `renderPagination(el, trang, tongTrang, onChange)`.
- Kết quả thao tác báo bằng `toast`, xóa phải qua `openConfirm`.

## 6. Gửi và hiển thị dữ liệu

- Ưu tiên `<form th:action="@{...}" method="post">` (Thymeleaf tự gắn CSRF). Chỉ dùng JS khi cần đổi màn hình mà không tải lại trang.
- Khi dùng JS, gửi bằng `postJson(url, body)` (có CSRF), không gọi `fetch` POST trực tiếp.
- Trong template hiển thị dữ liệu bằng `th:text`, không dùng `th:utext`.
- Trong JS, chèn dữ liệu vào HTML luôn qua `esc()` để tránh XSS.

## 7. Truy cập

- `<label for>` cho mọi input; mọi nút phải có chữ hiển thị (không có nút chỉ có icon).
- Modal có `role="dialog" aria-modal="true" aria-labelledby`.
- Không bỏ viền focus (`:focus-visible` đã có sẵn).

## 8. Tự kiểm tra trước khi mở PR

- [ ] Trang dùng fragment của `layout/`, có `data-page`.
- [ ] Không có `<style>`, `style="..."`, thuộc tính `on...` hay code trong thẻ `<script>`.
- [ ] Không có mã màu hex mới ngoài `main.css`.
- [ ] Không có emoji hay ký hiệu icon (tìm nhanh: dán regex `[\x{2190}-\x{2BFF}\x{1F000}-\x{1FAFF}]` vào ô tìm kiếm của VS Code, bật Regex).
- [ ] Chỉ dùng class ở mục 4, hoặc class mới đã thêm vào `main.css` bằng biến.
- [ ] Xem ở chiều rộng 375px và 1280px không vỡ bố cục.
- [ ] Popup không quá 1 giao dịch.
- [ ] Tiền bằng `money()`, dữ liệu chèn HTML qua `esc()`, POST qua form hoặc `postJson()`.
