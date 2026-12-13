'use strict';
/*
 * Khối "Mã giảm giá đang phát" ở trang sản phẩm (templates/guest/product/*.html).
 * LUỒNG: GET /api/voucher/cong-khai -> voucher công khai còn hiệu lực (không cần đăng nhập).
 *        Khách đã đăng nhập bấm "Lưu" -> POST /api/voucher/{id}/luu; chưa đăng nhập thì layout tự mở hộp thoại
 *        đăng nhập (shared/ui.js chặn link, main.js gắn sự kiện).
 * Dùng bởi: <div class="voucher-grid" data-voucher-strip></div>; không có khối này thì file không làm gì.
 */
(() => {
    const host = $('[data-voucher-strip]');
    if (!host) return;

    const conHieuLuc = (v) => v.da_dung < v.total_quantity;

    function card(v) {
        const giam = v.discount_type_code === 'percent'
            ? `Giảm ${Number(v.discount_value)}%${v.max_discount ? ` · tối đa ${money(v.max_discount)}` : ''}`
            : `Giảm ${money(v.discount_value)}`;
        return `<article class="voucher-card${conHieuLuc(v) ? '' : ' is-muted'}">
            <span class="voucher-code">${esc(v.code)}</span>
            <h3>${esc(v.name)}</h3>
            <p class="voucher-value">${giam}</p>
            <p class="small muted">Đơn tối thiểu ${money(v.min_order_value)} · còn ${num(v.total_quantity - v.da_dung)} lượt</p>
            <p class="small muted">Hạn dùng ${fmtDate(String(v.ends_at).slice(0, 10))}</p>
            ${v.da_luu
                ? '<span class="badge badge-success">Đã lưu</span>'
                : `<a class="btn btn-primary btn-sm" href="/kho-voucher">Lưu voucher</a>`}
        </article>`;
    }

    fetch('/api/voucher/cong-khai')
        .then((r) => (r.ok ? r.json() : []))
        .then((rows) => {
            host.innerHTML = rows.length ? rows.map(card).join('')
                : '<p class="muted">Cửa hàng chưa phát mã giảm giá nào.</p>';
        })
        .catch(() => { host.innerHTML = '<p class="muted">Không tải được danh sách mã giảm giá.</p>'; });
})();
