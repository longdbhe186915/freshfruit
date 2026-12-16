'use strict';
/*
 * Inventory voucher của khách (templates/customer/voucher/kho-voucher.html).
 * LUỒNG: GET /api/voucher -> voucher đang phát (kèm `da_luu`); POST /api/voucher/{id}/luu -> lưu;
 *        GET /api/ho-so/voucher -> kho cá nhân (đã lưu + voucher riêng).
 * Thẻ voucher vẽ tại chỗ; mọi số liệu (còn lượt, hạn dùng) lấy từ server, không tự tính.
 */
(() => {
    const hetLuot = (v) => v.da_dung >= v.total_quantity
        || (v.so_lan_toi_da_moi_khach != null && v.da_dung_cua_toi >= v.so_lan_toi_da_moi_khach);
    const cam = (v) => v.status_code === 'active' && !hetLuot(v);

    function card(v, { mine = false } = {}) {
        const loaiGiam = v.discount_type_code === 'percent'
            ? `Giảm ${Number(v.discount_value)}%${v.max_discount ? ` · tối đa ${money(v.max_discount)}` : ''}`
            : `Giảm ${money(v.discount_value)}`;
        const conLai = v.total_quantity - v.da_dung;
        const hetHan = !cam(v);
        const lyDoKhongDung = v.status_code !== 'active' ? 'Không còn hiệu lực'
            : v.da_dung_cua_toi >= v.so_lan_toi_da_moi_khach ? 'Bạn đã sử dụng đủ số lần'
                : 'Đã hết lượt';
        return `<article class="voucher-card${hetHan ? ' is-muted' : ''}">
            <div class="voucher-code">${esc(v.code)}</div>
            <h3>${esc(v.name)}</h3>
            <p class="voucher-value">${loaiGiam}</p>
            <p class="small muted">Đơn tối thiểu ${money(v.min_order_value)} · còn ${num(conLai)} lượt</p>
            <p class="small muted">HSD ${fmtDate(String(v.ends_at).slice(0, 10))}${v.voucher_rieng ? ' · voucher riêng' : ''}</p>
            ${mine
                ? hetHan ? `<span class="badge badge-info">${esc(lyDoKhongDung)}</span>`
                    : `<a class="btn btn-outline btn-sm" href="/thanh-toan">Dùng khi thanh toán</a>`
                : v.da_luu
                    ? `<span class="badge badge-success">Đã lưu</span>`
                    : `<button class="btn btn-primary btn-sm" type="button" data-save="${v.id}" ${hetHan ? 'disabled' : ''}>Lưu voucher</button>`}
        </article>`;
    }

    async function draw() {
        const [offers, wallet] = await Promise.all([
            fetch('/api/voucher').then((r) => r.json()),
            fetch('/api/ho-so/voucher').then((r) => r.json())
        ]);
        $('#offerList').innerHTML = offers.length ? offers.map((v) => card(v)).join('')
            : '<p class="muted">Hiện chưa có voucher công khai nào.</p>';
        $('#walletList').innerHTML = wallet.length ? wallet.map((v) => card(v, { mine: true })).join('')
            : '<p class="muted">Inventory đang trống. Lưu voucher ở phía trên để dùng sau.</p>';
    }

    $('#offerList').addEventListener('click', async (e) => {
        const b = e.target.closest('[data-save]');
        if (!b) return;
        b.disabled = true;
        try {
            await postJson(`/api/voucher/${b.dataset.save}/luu`);
            toast('Đã lưu voucher vào kho.');
            await draw();
        } catch (err) {
            toast(err.message, 'error');
            b.disabled = false;
        }
    });

    draw().catch((err) => toast(err.message, 'error'));
})();
