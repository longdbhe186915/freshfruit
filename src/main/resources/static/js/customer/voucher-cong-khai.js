'use strict';
/*
 * Khối "Mã giảm giá đang phát" ở trang chủ và trang sản phẩm (templates/guest/home/index.html, product/*.html).
 * LUỒNG: Khách chưa đăng nhập -> GET /api/voucher/cong-khai; bấm Lưu -> mở hộp thoại đăng nhập (shared/ui.js).
 *        Khách đã đăng nhập -> GET /api/voucher (có `da_luu`); bấm Lưu -> POST /api/voucher/{id}/luu.
 */
(() => {
    const host = $('[data-voucher-strip]');
    if (!host) return;

    const signedIn = !$('#loginModal');
    const conHieuLuc = (v) => v.da_dung < v.total_quantity;
    const formatExpiry = (raw) => {
        const s = String(raw ?? '').trim();
        if (!s) return '—';
        if (s.length <= 10) return fmtDate(s);
        return fmtDate(/[zZ]|[+-]\d{2}:?\d{2}$/.test(s) ? s : s + 'Z');
    };

    function actionHtml(v) {
        if (!signedIn) return '<a class="btn btn-primary btn-sm" href="/kho-voucher">Lưu voucher</a>';
        if (v.da_luu) return '<span class="badge badge-success">Đã lưu</span>';
        return `<button class="btn btn-primary btn-sm" type="button" data-save-voucher="${v.id}" ${conHieuLuc(v) ? '' : 'disabled'}>Lưu voucher</button>`;
    }

    function card(v) {
        const giam = v.discount_type_code === 'percent'
            ? `Giảm ${Number(v.discount_value)}%${v.max_discount ? ` · tối đa ${money(v.max_discount)}` : ''}`
            : `Giảm ${money(v.discount_value)}`;
        return `<article class="voucher-card${conHieuLuc(v) ? '' : ' is-muted'}">
            <span class="voucher-code">${esc(v.code)}</span>
            <h3>${esc(v.name)}</h3>
            <p class="voucher-value">${giam}</p>
            <p class="small muted">Đơn tối thiểu ${money(v.min_order_value)} · còn ${num(Math.max(0, v.total_quantity - v.da_dung))} lượt</p>
            <p class="small muted">Hạn dùng ${formatExpiry(v.ends_at)}</p>
            ${actionHtml(v)}
        </article>`;
    }

    const section = host.closest('[data-voucher-section]');
    const hideEmpty = section?.dataset.hideEmpty === 'true';

    async function loadVouchers() {
        if (section) section.hidden = false;
        host.innerHTML = '<p class="muted small home-status">Đang tải mã giảm giá...</p>';
        try {
            const res = await fetch(signedIn ? '/api/voucher' : '/api/voucher/cong-khai', { cache: 'no-store' });
            if (!res.ok) throw new Error(res.status);
            const rows = await res.json();
            if (!rows.length && hideEmpty && section) {
                section.hidden = true;
                return;
            }
            host.innerHTML = rows.length
                ? rows.map(card).join('')
                : '<div class="home-empty-inline home-status"><span class="muted small">Hiện chưa có mã giảm giá công khai đang phát.</span><a class="link-more small" href="/kho-voucher">Xem kho voucher</a></div>';
        } catch {
            if (section) section.hidden = false;
            host.innerHTML = '<div class="home-empty-inline home-status"><span class="muted small">Không tải được danh sách mã giảm giá.</span><button class="btn btn-outline btn-sm" type="button" data-retry-vouchers>Thử lại</button></div>';
        }
    }

    host.addEventListener('click', async (e) => {
        if (e.target.closest('[data-retry-vouchers]')) {
            loadVouchers();
            return;
        }
        const btn = e.target.closest('[data-save-voucher]');
        if (!btn || btn.disabled) return;
        btn.disabled = true;
        btn.textContent = 'Đang lưu...';
        try {
            await postJson(`/api/voucher/${btn.dataset.saveVoucher}/luu`);
            toast('Đã lưu voucher vào kho.');
            await loadVouchers();
        } catch (err) {
            toast(err.message || 'Không lưu được voucher.', 'error');
            btn.disabled = false;
            btn.textContent = 'Lưu voucher';
        }
    });

    loadVouchers();
})();
