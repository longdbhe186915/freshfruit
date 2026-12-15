'use strict';
/**
 * Combo đang mở bán trên trang chủ và trang sản phẩm khách.
 * LUỒNG: GET /api/combo/cong-khai -> CustomerComboController -> ComboService.dangBan -> ComboRepository.dangBan.
 *        Bấm "Thêm vào giỏ" -> POST /api/gio-hang/dong/combo {combo_id, so_luong}; chưa đăng nhập thì vào giỏ tạm (cookie ff_guest).
 */
(() => {
    const strip = $('[data-combo-strip]');
    const list = $('[data-combo-list]');
    const detail = $('[data-combo-detail]');
    const host = detail || list;
    if (!host) return;

    const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) =>
        ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
    const buyButton = (c) => c.het_hang ? '<span class="badge badge-warning">Hết hàng</span>'
        : `<button class="btn btn-primary btn-sm" type="button" data-combo-add="${Number(c.id)}">Thêm vào giỏ</button>`;
    function showDetail(c) {
        const expiry = c.han_gan_nhat ? ` · Hạn gần nhất: ${fmtDate(c.han_gan_nhat + 'T00:00:00')}` : '';
        detail.innerHTML = `
            <h1>${esc(c.ten)}</h1>
            <p class="muted">${esc(c.mo_ta)}</p>
            <p class="price">${money(c.gia)}</p>
            <p>${c.het_hang ? 'Hết hàng' : `Còn ${num(c.so_luong_con_ban)} combo${expiry}`}</p>
            <h2 class="mt-16">Thành phần</h2>
            <ul>${c.thanh_phan.map((v) => `<li>${esc(v.ten_san_pham)} · ${num(v.so_luong_trong_combo)} gói × ${num(v.so_luong)} ${esc(v.don_vi)}</li>`).join('')}</ul>
            <div class="row row-wrap mt-16">${c.het_hang ? '' : buyButton(c)}
                <a href="/gio-hang" class="btn btn-outline">Xem giỏ hàng</a></div>`;
    }

    fetch(detail ? `/api/combo/${Number(detail.dataset.comboDetail)}` : '/api/combo/cong-khai')
        .then((r) => {
            if (r.ok) return r.json();
            throw new Error(r.status === 404 ? 'Combo không còn niêm yết.' : 'Không tải được combo.');
        })
        .then((rows) => {
            if (detail) return showDetail(rows);
            if (!Array.isArray(rows) || rows.length === 0) return;
            list.innerHTML = rows.map((c) => `
                <article class="card product-card combo-card">
                    ${c.anh ? `<div class="thumb"><img src="${esc(c.anh)}" alt="${esc(c.ten)}" width="400" height="400" loading="lazy" decoding="async"></div>`
                        : `<div class="thumb combo-no-image"><div class="thumb-fallback"><span>${esc(c.ten)}</span><small>Chưa có ảnh</small></div></div>`}
                    <div class="body">
                        <span class="badge badge-success">Combo ${num(c.so_thanh_phan)} món</span>
                        <h3>${esc(c.ten)}</h3>
                        <p class="small muted">${esc(c.mo_ta || `Gồm ${num(c.so_thanh_phan)} sản phẩm trong combo`)}</p>
                        <div class="foot">
                            <div class="price-row"><span class="price">${money(c.gia)}</span></div>
                            <a href="/combo/${Number(c.id)}" class="combo-detail-link" aria-label="Xem chi tiết ${esc(c.ten)}">Xem chi tiết</a>
                            ${buyButton(c)}
<div class="card-feedback" data-combo-feedback aria-live="polite" hidden></div>
                        </div>
                    </div>
                </article>`).join('');
            strip.hidden = false;
            $$('[data-nav-combo]').forEach((navLink) => {
                navLink.hidden = false;
            });
        })
        .catch((err) => { if (detail) detail.textContent = err.message || 'Không tải được combo.'; });

    host.addEventListener('click', async (e) => {
        const b = e.target.closest('[data-combo-add]');
        if (!b || b.disabled) return;
        const card = b.closest('.combo-card');
        const fb = card ? $('[data-combo-feedback]', card) : null;
        b.disabled = true;
        b.textContent = 'Đang thêm...';
        try {
            await postJson('/api/gio-hang/dong/combo', { combo_id: Number(b.dataset.comboAdd), so_luong: 1 });
            window.dispatchEvent(new CustomEvent('cart:changed'));
            if (fb) {
                fb.hidden = false;
                fb.className = 'card-feedback is-success';
                fb.textContent = 'Đã thêm combo vào giỏ.';
            }
            toast('Đã thêm combo vào giỏ.');
        } catch (err) {
            if (fb) {
                fb.hidden = false;
                fb.className = 'card-feedback is-error';
                fb.setAttribute('role', 'alert');
                fb.textContent = err.message || 'Không thêm được combo.';
            }
            toast(err.message || 'Không thêm được combo.', 'error');
        } finally {
            b.disabled = false;
            b.textContent = 'Thêm vào giỏ';
        }
    });
})();
