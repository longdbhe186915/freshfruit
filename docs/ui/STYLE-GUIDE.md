
# Quy ước giao diện FreshFruit

Mọi trang mới phải nhìn và hoạt động giống các trang đã có trong `templates/customer/` và `templates/admin/`. Không tự thiết kế lại.

Nguồn chuẩn (đọc trước khi làm trang):

| File | Vai trò |
|---|---|
| `static/css/main.css` | Toàn bộ màu, khoảng cách, component. File CSS duy nhất. |
| `templates/layout/customer.html` | Fragment `head`, `header`, `footer`, `scripts` cho trang khách. |
| `templates/layout/admin.html` | Fragment `head`, `sidebar`, `header`, `scripts` cho trang quản trị. |
| `static/js/shared/ui.js` | Tiện ích dùng chung (`toast`, `openModal`, `money`...). |
| `static/js/demo/` | JS mock của các trang demo. Xóa khi backend xong. |
| `static/js/main.js` | `postJson()` gửi dữ liệu kèm CSRF. |

Trang mẫu nên copy: khách → `customer/cart/gio-hang.html`; quản trị có bảng + modal → `admin/kho.html`.

## 1. Luật bắt buộc

1. Chỉ dùng class có sẵn trong `main.css`. Thiếu component thì thêm vào `main.css` (đúng mục, dùng biến `var(--...)`), không viết `<style>` trong trang.
2. Không viết mã màu, bóng, bo góc trực tiếp. Dùng biến ở mục 2.
3. **Không dùng icon.** Không emoji, không ký hiệu trang trí (☰ ✕ ⌕ → ✅...), không thư viện icon, không ảnh SVG làm icon. Mọi nút, menu, tiêu đề chỉ có chữ. Ngoại lệ duy nhất: dấu `−` / `+` của ô tăng giảm số lượng.
4. Không thêm Bootstrap, Tailwind hay font ngoài.
5. Mọi trang dùng fragment của `layout/`, không copy header, sidebar, footer.
6. Hạn chế `style="..."`. Chỉ chấp nhận cho căn chỉnh một lần (`display:flex;gap:8px`).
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

Font hệ thống (`system-ui`). Màn hình: `1024px`, `900px` (sidebar admin thành menu trượt), `768px` (mobile).

## 3. Khung trang

### Trang khách hàng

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

### Trang quản trị

```html
<!DOCTYPE html>
<html lang="vi" xmlns:th="http://www.thymeleaf.org">
<head th:replace="~{layout/admin :: head('Tiêu đề tab')}"></head>
<body data-page="admin-ten-trang" style="margin:0">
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

## 5. JavaScript

- JavaScript thuần, không jQuery, không framework.
- Mỗi trang có `<body data-page="...">`. JS của feature mới viết trong file riêng `static/js/<feature>.js` (ví dụ `voucher.js`), không thêm vào `js/demo/` để tránh xung đột khi merge. Nạp sau fragment `scripts`:

  ```html
  <th:block th:replace="~{layout/admin :: scripts}"></th:block>
  <script th:src="@{/js/voucher.js}"></script>
  ```

  ```js
  document.addEventListener('DOMContentLoaded', () => {
      if (document.body.dataset.page !== 'admin-vouchers') return;
      // ...
  });
  ```
- Dùng lại tiện ích của `shared/ui.js`: `$`, `$$`, `money`, `fmtDate`, `esc`, `toast(msg, 'success'|'warning'|'error')`, `openModal(id)`, `closeModalFrom(el)`, `openConfirm(msg, onOk)`, `renderPagination(el, trang, tongTrang, onChange)`.
- Chèn dữ liệu vào HTML luôn qua `esc()` để tránh XSS.
- Gửi dữ liệu lên server bằng `postJson(url, body)` (có CSRF), không gọi `fetch` POST trực tiếp.
- Kết quả thao tác báo bằng `toast`, xóa phải qua `openConfirm`.

## 6. Truy cập

- `<label for>` cho mọi input; mọi nút phải có chữ hiển thị (không có nút chỉ có icon).
- Modal có `role="dialog" aria-modal="true" aria-labelledby`.
- Không bỏ viền focus (`:focus-visible` đã có sẵn).

## 7. Tự kiểm tra trước khi mở PR

- [ ] Trang dùng fragment của `layout/`, có `data-page`.
- [ ] Không có `<style>`, không có mã màu hex mới ngoài `main.css`.
- [ ] Không có emoji hay ký hiệu icon (tìm nhanh: dán regex `[\x{2190}-\x{2BFF}\x{1F000}-\x{1FAFF}]` vào ô tìm kiếm của VS Code, bật Regex).
- [ ] Chỉ dùng class ở mục 4, hoặc class mới đã thêm vào `main.css` bằng biến.
- [ ] Xem ở chiều rộng 375px và 1280px không vỡ bố cục.
- [ ] Tiền bằng `money()`, dữ liệu chèn HTML qua `esc()`, POST qua `postJson()`.
