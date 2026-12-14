/**
 * Combo đang mở bán trên trang sản phẩm khách.
 * LUỒNG: GET /api/combo/cong-khai -> CustomerComboController -> ComboService.dangBan -> ComboRepository.dangBan.
 *        Đã đăng nhập bấm "Thêm vào giỏ" -> POST /api/gio-hang/dong/combo {combo_id, so_luong}.
 */
(() => {
    const strip = document.querySelector('[data-combo-strip]');
    const list = document.querySelector('[data-combo-list]');
    if (!strip || !list) return;

    const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) =>
        ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
    const tien = (n) => Number(n || 0).toLocaleString('vi-VN');

    const canMua = () => !document.querySelector('#loginModal');

    fetch('/api/combo/cong-khai')
        .then((r) => r.ok ? r.json() : Promise.reject(new Error('Không tải được combo.')))
        .then((rows) => {
            if (!Array.isArray(rows) || rows.length === 0) return;
            list.innerHTML = rows.map((c) => `
                <article class="product-card">
                    <div class="product-card-body">
                        <h3>${esc(c.ten)}</h3>
                        <p>${esc(c.mo_ta || `${c.so_thanh_phan} sản phẩm trong combo`)}</p>
                        <div class="price">${tien(c.gia)} đ</div>
                        <span class="badge badge-success">Đang mở bán</span>
                        <button class="btn btn-primary btn-sm mt-8" type="button" data-combo-add="${c.id}">Thêm vào giỏ</button>
                    </div>
                </article>`).join('');
            strip.hidden = false;
        })
        .catch(() => { /* Lỗi mạng: giữ trang sản phẩm bình thường, không chặn khách mua hàng. */ });

    list.addEventListener('click', async (e) => {
        const b = e.target.closest('[data-combo-add]');
        if (!b) return;
        if (!canMua()) {
            document.querySelector('#loginModal')?.classList.add('open');
            return;
        }
        b.disabled = true;
        try {
            await postJson('/api/gio-hang/dong/combo', { combo_id: Number(b.dataset.comboAdd), so_luong: 1 });
            window.dispatchEvent(new CustomEvent('cart:changed'));
            toast('Đã thêm combo vào giỏ.');
        } catch (err) {
            toast(err.message || 'Không thêm được combo.', 'error');
        } finally {
            b.disabled = false;
        }
    });
})();
