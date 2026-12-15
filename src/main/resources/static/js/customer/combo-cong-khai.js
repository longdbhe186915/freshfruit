'use strict';
/**
 * Combo đang mở bán trên trang chủ và trang sản phẩm khách.
 * LUỒNG: GET /api/combo/cong-khai -> CustomerComboController -> ComboService.dangBan -> ComboRepository.dangBan.
 *        Bấm "Thêm vào giỏ" -> POST /api/gio-hang/dong/combo {combo_id, so_luong}; chưa đăng nhập thì vào giỏ tạm (cookie ff_guest).
 */
(() => {
    const strip = $('[data-combo-strip]');
    const list = $('[data-combo-list]');
    if (!strip || !list) return;

    const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) =>
        ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
    const tien = (n) => Number(n || 0).toLocaleString('vi-VN');

    fetch('/api/combo/cong-khai')
        .then((r) => (r.ok ? r.json() : Promise.reject(new Error('Không tải được combo.'))))
        .then((rows) => {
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
                            <button class="btn btn-primary btn-sm" type="button" data-combo-add="${c.id}">Thêm vào giỏ</button>
                            <div class="card-feedback" data-combo-feedback aria-live="polite" hidden></div>
                        </div>
                    </div>
                </article>`).join('');
            strip.hidden = false;
            $$('[data-nav-combo]').forEach((navLink) => {
                navLink.hidden = false;
            });
        })
        .catch(() => { /* Lỗi mạng: giữ trang bình thường, không chặn khách mua hàng. */ });

    list.addEventListener('click', async (e) => {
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
