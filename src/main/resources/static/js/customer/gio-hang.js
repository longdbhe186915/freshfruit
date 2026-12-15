'use strict';
/*
 * Màn giỏ hàng (templates/customer/cart/gio-hang.html).
 * LUỒNG: trang tải -> GET /api/gio-hang (GioHangController -> GioHangService -> GioHangRepository) -> vẽ bảng.
 * Đổi số lượng: PATCH /api/gio-hang/dong/{id}; xóa: DELETE /api/gio-hang/dong/{id}; chấp nhận giá mới: POST /api/gio-hang/chap-nhan-gia-moi.
 * Lỗi server (hết hàng, ngừng bán) hiện bằng toast, giỏ được tải lại từ DB.
 * Chưa đăng nhập: cùng các API trên, server dùng giỏ tạm theo cookie ff_guest.
 * Hỏi gộp: GET trả {dong, can_hoi_gop, so_dong_gio_tam}; can_hoi_gop thì mở #mergeModal,
 *   chọn -> POST /api/gio-hang/gop {lua_chon: 'gop' | 'bo'} rồi tải lại giỏ. Bấm "Để sau": lần sau mở giỏ hỏi lại.
 */
(() => {
    let items = [];

    async function load() {
        const gio = await (await fetch('/api/gio-hang')).json();
        items = gio.dong;
        draw();
        updateCartBadge();
        if (gio.can_hoi_gop) {
            $('#mergeText').textContent = `Giỏ tạm lúc chưa đăng nhập có ${gio.so_dong_gio_tam} sản phẩm. Gộp vào giỏ của bạn (cộng số lượng sản phẩm trùng, tối đa 99) hay bỏ giỏ tạm?`;
            openModal('mergeModal');
        }
    }

    function draw() {
        const subtotal = items.reduce((s, l) => s + Number(l.gia_hien_tai ?? l.gia_luc_them) * l.so_luong, 0);
        $('#cartBody').innerHTML = items.map((l) => `
            <tr>
                <td><div class="row row-lg">
                    <img class="thumb-sm" src="${esc(l.anh || 'data:image/gif;base64,R0lGODlhAQABAAAAACw=')}" alt="">
                    <div><strong>${esc(l.ten)}</strong><div class="small muted">${esc(l.so_luong_quy_cach)} ${esc(l.don_vi)}${l.con_ban ? '' : ' · <span class="text-danger">Đã ngừng bán</span>'}</div></div>
                </div></td>
                <td>${money(l.gia_hien_tai ?? l.gia_luc_them)}</td>
                <td><div class="qty-input">
                    <button type="button" data-qty="${l.id}" data-delta="-1" aria-label="Giảm">−</button>
                    <input value="${l.so_luong}" readonly aria-label="Số lượng">
                    <button type="button" data-qty="${l.id}" data-delta="1" aria-label="Tăng">+</button>
                </div></td>
                <td><strong>${money(Number(l.gia_hien_tai ?? l.gia_luc_them) * l.so_luong)}</strong></td>
                <td><button class="btn btn-ghost btn-sm text-danger" type="button" data-remove="${l.id}">Xóa</button></td>
            </tr>`).join('');
        $('#cartTableWrap').hidden = !items.length;
        $('#cartEmpty').hidden = items.length > 0;
        $('#sumSubtotal').textContent = money(subtotal);
        $('#sumShipping').textContent = 'Tính ở bước thanh toán';
        $('#sumTotal').textContent = money(subtotal);
        $('#freeShipHint').textContent = '';

        // Cảnh báo giá đổi, hết hàng, ngừng bán so với lúc thêm.
        const warnings = [];
        for (const l of items) {
            if (l.combo_id != null && !l.con_ban) warnings.push(`${l.ten} đã ngừng bán, hãy xóa khỏi giỏ.`);
            else if (l.combo_id != null && Number(l.ton_kha_dung) <= 0) warnings.push(`${l.ten} đã hết thành phần, hãy xóa khỏi giỏ.`);
            else if (l.sku_id != null && !l.con_ban) warnings.push(`${l.ten} đã ngừng bán, hãy xóa khỏi giỏ.`);
            else if (l.so_luong > l.ton_kha_dung) warnings.push(`${l.ten} chỉ còn ${l.ton_kha_dung} trong kho, hãy giảm số lượng.`);
            else if (Number(l.gia_hien_tai) !== Number(l.gia_luc_them)) warnings.push(`${l.ten} đổi giá từ ${money(l.gia_luc_them)} thành ${money(l.gia_hien_tai)}.`);
        }
        const priceChanged = items.some((l) => l.con_ban && Number(l.gia_hien_tai) !== Number(l.gia_luc_them));
        $('#cartWarnings').innerHTML = warnings.map((w) => `<div class="alert alert-warning">${esc(w)}</div>`).join('');
        $('#acceptPrices').hidden = !priceChanged;
        $('#goCheckout').disabled = !items.length || items.some((l) => !l.con_ban || l.so_luong > l.ton_kha_dung);
    }

    // Mỗi thao tác gọi API rồi tải lại giỏ từ DB, không giữ số liệu riêng ở trình duyệt.
    async function run(action) {
        try {
            await action();
        } catch (err) {
            toast(err.message, 'error');
        }
        load();
    }

    document.addEventListener('click', (e) => {
        const qty = e.target.closest('[data-qty]');
        const remove = e.target.closest('[data-remove]');
        if (qty) {
            const line = items.find((l) => String(l.id) === qty.dataset.qty);
            const next = line.so_luong + Number(qty.dataset.delta);
            if (next >= 1) run(() => postJson(`/api/gio-hang/dong/${line.id}`, { so_luong: next }, 'PATCH'));
        } else if (remove) {
            run(() => postJson(`/api/gio-hang/dong/${remove.dataset.remove}`, undefined, 'DELETE'));
        }
    });
    $('#mergeModal').addEventListener('click', (e) => {
        const b = e.target.closest('[data-merge]');
        if (!b) return;
        closeModalFrom(b);
        run(() => postJson('/api/gio-hang/gop', { lua_chon: b.dataset.merge }));
    });
    $('#acceptPrices').addEventListener('click', () => run(() => postJson('/api/gio-hang/chap-nhan-gia-moi')));
    $('#goCheckout').addEventListener('click', () => { location.href = '/thanh-toan'; });
    load();
})();
