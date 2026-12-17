'use strict';
/*
 * Inventory voucher của khách (templates/customer/voucher/kho-voucher.html).
 * LUỒNG: GET /api/ho-so/voucher -> voucher công khai phù hợp hạng + voucher riêng/bồi thường.
 * Thẻ voucher vẽ tại chỗ; mọi số liệu (còn lượt, hạn dùng) lấy từ server, không tự tính.
 */
(() => {
    // status_code do server tính theo giờ; con_luot_cua_toi = khách chưa dùng hết số lần cho phép mỗi khách.
    const cam = (v) => v.status_code === 'active' && v.da_dung < v.total_quantity && Boolean(v.con_luot_cua_toi);

    function card(v) {
        const loaiGiam = v.discount_type_code === 'percent'
            ? `Giảm ${Number(v.discount_value)}%${v.max_discount ? ` · tối đa ${money(v.max_discount)}` : ''}`
            : `Giảm ${money(v.discount_value)}`;
        const conLai = v.total_quantity - v.da_dung;
        const hetHan = !cam(v);
        return `<article class="voucher-card${hetHan ? ' is-muted' : ''}">
            <div class="voucher-code">${esc(v.code)}</div>
            <h3>${esc(v.name)}</h3>
            <p class="voucher-value">${loaiGiam}</p>
            <p class="small muted">Đơn tối thiểu ${money(v.min_order_value)} · còn ${num(conLai)} lượt${v.con_luot_cua_toi ? '' : ' · bạn đã dùng hết lượt'}</p>
            <p class="small muted">HSD ${fmtDate(String(v.ends_at).slice(0, 10))}${v.voucher_rieng ? ' · voucher riêng' : ''}</p>
            <a class="btn btn-outline btn-sm" href="/thanh-toan">Dùng khi thanh toán</a>
        </article>`;
    }

    async function draw() {
        const wallet = await fetch('/api/ho-so/voucher').then((r) => r.json());
        $('#walletList').innerHTML = wallet.length ? wallet.map((v) => card(v)).join('')
            : '<p class="muted">Kho voucher đang trống.</p>';
    }

    draw().catch((err) => toast(err.message, 'error'));
})();
