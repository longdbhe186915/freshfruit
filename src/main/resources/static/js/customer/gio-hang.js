'use strict';
/*
 * Màn giỏ hàng (templates/customer/cart/gio-hang.html).
 * LUỒNG: trang tải -> GET /api/gio-hang (CartController -> CartService -> CartRepository) -> vẽ bảng.
 * Đổi số lượng: bấm +/- hoặc gõ số rồi Enter/rời ô -> PATCH /api/gio-hang/dong/{id} {so_luong} (1..99, server kiểm tồn).
 * Xóa: hỏi xác nhận (openConfirm) rồi DELETE /api/gio-hang/dong/{id}; chấp nhận giá mới: POST /api/gio-hang/chap-nhan-gia-moi.
 * Lỗi server (hết hàng, ngừng bán) hiện bằng toast, giỏ được tải lại từ DB.
 * Sau "Mua lại" (customer/don-hang.js) khi giỏ còn dòng cần sửa: câu báo món bỏ qua nằm ở sessionStorage ff_mua_lai_bao, hiện bằng toast rồi xóa.
 * Bấm "Thanh toán": tải lại giỏ từ DB. Giá đổi so với lúc thêm thì báo khách, nhận giá mới vào giỏ (chap-nhan-gia-moi)
 *   và ở lại trang giỏ; món ngừng bán hay vượt tồn thì draw() báo và khóa nút; còn lại mới mở /thanh-toan.
 * Chưa đăng nhập: cùng các API trên, server dùng giỏ tạm theo cookie ff_guest.
 * Gợi ý gói lớn hơn: dòng có `goi_y_doi` (gói cùng sản phẩm nặng hơn mà tổng tiền không cao hơn, server tính cả phụ phí lô)
 *   thì hỏi khách. "Mua thêm" -> POST /api/gio-hang/dong {sku_id: gói mới, so_luong: 1}, giữ dòng cũ;
 *   "Đổi" -> PATCH /api/gio-hang/dong/{id} {sku_id: gói mới, so_luong}, server xét lại rồi thay dòng cũ bằng gói mới;
 *   "Từ chối" giữ nguyên giỏ, ẩn câu hỏi của dòng đó tới hết phiên (sessionStorage ff_bo_goi_y).
 * Hỏi gộp: GET trả {dong, can_hoi_gop, so_dong_gio_tam}; can_hoi_gop thì mở #mergeModal,
 *   chọn -> POST /api/gio-hang/gop {lua_chon: 'gop' | 'bo'} rồi tải lại giỏ. Bấm "Để sau": lần sau mở giỏ hỏi lại.
 */
(() => {
    let items = [];
    const MAX_QTY = 99;

    async function load() {
        const res = await fetch('/api/gio-hang').catch(() => null);
        if (!res?.ok) return toast('Không tải được giỏ hàng. Vui lòng tải lại trang.', 'error');
        const gio = await res.json();
        items = gio.dong;
        schedulePriceRefresh(items, () => {
            toast('Khuyến mãi đã kết thúc. Giỏ hàng đang cập nhật giá.');
            load();
        });
        draw();
        updateCartBadge();
        if (gio.can_hoi_gop) {
            $('#mergeText').textContent = `Giỏ tạm lúc chưa đăng nhập có ${gio.so_dong_gio_tam} sản phẩm. Gộp vào giỏ của bạn (cộng số lượng sản phẩm trùng, tối đa 99) hay bỏ giỏ tạm?`;
            openModal('mergeModal');
        }
    }

    const thumb = (l) => DH.thumb(l, 'cart-thumb');
    const priceOf = (l) => Number(l.gia_hien_tai ?? l.gia_luc_them);
    const doiGia = (l) => l.con_ban && Number(l.gia_hien_tai) !== Number(l.gia_luc_them);
    const boGoiY = () => JSON.parse(sessionStorage.getItem('ff_bo_goi_y') || '[]');
    const khoaGoiY = (l) => `${l.id}:${l.goi_y_doi.sku_id}`;

    // Hỏi khách khi có gói cùng loại nặng hơn mà không đắt hơn: Mua thêm, Đổi hoặc Từ chối (đã từ chối thì thôi).
    function goiY(l) {
        const g = l.goi_y_doi;
        if (!g || boGoiY().includes(khoaGoiY(l))) return '';
        const goi = `${num(g.so_luong_quy_cach)} ${esc(g.don_vi)}`;
        const gia = g.gia_goc != null ? `đang giảm còn ${money(g.gia)}` : `chỉ ${money(g.gia)}`;
        return `<div class="cart-swap" role="note">
                    <span>Có sản phẩm cùng loại gói ${goi} ${gia}. Quý khách có muốn mua thêm hay đổi sang gói ${goi} không?</span>
                    <button class="btn btn-outline btn-sm" type="button" data-swap-add="${l.id}">Mua thêm</button>
                    <button class="btn btn-primary btn-sm" type="button" data-swap="${l.id}">Đổi</button>
                    <button class="btn btn-ghost btn-sm" type="button" data-swap-skip="${l.id}">Từ chối</button>
                </div>`;
    }

    // Mỗi dòng một hàng: ảnh, tên + quy cách + đơn giá, ô số lượng, thành tiền, nút xóa.
    function draw() {
        const subtotal = items.reduce((s, l) => s + priceOf(l) * l.so_luong, 0);
        const count = items.reduce((s, l) => s + l.so_luong, 0);
        $('#cartBody').innerHTML = items.map((l) => {
            const het = !l.con_ban || l.so_luong > l.ton_kha_dung;
            return `<div class="cart-line${het ? ' is-problem' : ''}">
                ${thumb(l)}
                <div class="cart-info">
                    <strong class="cart-name">${esc(l.ten)}</strong>
                    <span class="small muted">${l.combo_id != null ? 'Combo' : `${esc(l.so_luong_quy_cach)} ${esc(l.don_vi)}`} · ${money(priceOf(l))}${l.gia_goc != null || doiGia(l) ? ` <s>${money(l.gia_goc ?? l.gia_luc_them)}</s>` : ''}</span>
                    ${!l.con_ban ? '<span class="ord-tag ord-tag-danger">Đã ngừng bán</span>' : l.so_luong > l.ton_kha_dung ? `<span class="ord-tag ord-tag-warning">Còn ${l.ton_kha_dung}</span>` : ''}
                </div>
                <div class="qty-input qty-input-sm">
                    <button type="button" data-qty="${l.id}" data-delta="-1" aria-label="Giảm">−</button>
                    <input type="number" min="1" max="${MAX_QTY}" step="1" inputmode="numeric" value="${l.so_luong}" data-qty-input="${l.id}" aria-label="Số lượng ${esc(l.ten)}">
                    <button type="button" data-qty="${l.id}" data-delta="1" aria-label="Tăng">+</button>
                </div>
                <strong class="cart-total">${money(priceOf(l) * l.so_luong)}</strong>
                <button class="cart-remove" type="button" data-remove="${l.id}" aria-label="Xóa ${esc(l.ten)}">Xóa</button>
                ${goiY(l)}
            </div>`;
        }).join('');
        $('#cartEmpty').hidden = items.length > 0;
        $('#cartCount').textContent = items.length ? `(${num(count)})` : '';
        $('#sumCount').textContent = `${num(count)} sản phẩm`;
        $('#sumTotal').textContent = money(subtotal);

        // Cảnh báo giá đổi, hết hàng, ngừng bán so với lúc thêm.
        const warnings = [];
        for (const l of items) {
            if (!l.con_ban) warnings.push(`${l.ten} đã ngừng bán, hãy xóa khỏi giỏ.`);
            else if (l.combo_id != null && Number(l.ton_kha_dung) <= 0) warnings.push(`${l.ten} đã hết thành phần, hãy xóa khỏi giỏ.`);
            else if (l.so_luong > l.ton_kha_dung) warnings.push(`${l.ten} chỉ còn ${l.ton_kha_dung} trong kho, hãy giảm số lượng.`);
            else if (Number(l.gia_hien_tai) !== Number(l.gia_luc_them)) warnings.push(`${l.ten} đổi giá từ ${money(l.gia_luc_them)} thành ${money(l.gia_hien_tai)}.`);
        }
        const priceChanged = items.some(doiGia);
        $('#cartWarnings').innerHTML = warnings.length
            ? `<div class="ord-alert ord-alert-warning"><ul>${warnings.map((w) => `<li>${esc(w)}</li>`).join('')}</ul></div>` : '';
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

    const lineOf = (id) => items.find((l) => String(l.id) === String(id));
    const setQty = (line, next) => run(() => postJson(`/api/gio-hang/dong/${line.id}`, { so_luong: next }, 'PATCH'));

    document.addEventListener('click', (e) => {
        const qty = e.target.closest('[data-qty]');
        const remove = e.target.closest('[data-remove]');
        const swap = e.target.closest('[data-swap]');
        const swapAdd = e.target.closest('[data-swap-add]');
        const skip = e.target.closest('[data-swap-skip]');
        if (swapAdd) {
            const g = lineOf(swapAdd.dataset.swapAdd).goi_y_doi;
            run(async () => {
                await postJson('/api/gio-hang/dong', { sku_id: g.sku_id, so_luong: 1 });
                toast(`Đã thêm gói ${num(g.so_luong_quy_cach)} ${g.don_vi} vào giỏ.`);
            });
        } else if (swap) {
            const line = lineOf(swap.dataset.swap);
            run(async () => {
                await postJson(`/api/gio-hang/dong/${line.id}`, { sku_id: line.goi_y_doi.sku_id, so_luong: line.so_luong }, 'PATCH');
                toast(`Đã đổi ${line.ten} sang gói ${num(line.goi_y_doi.so_luong_quy_cach)} ${line.goi_y_doi.don_vi}.`);
            });
        } else if (skip) {
            const line = lineOf(skip.dataset.swapSkip);
            sessionStorage.setItem('ff_bo_goi_y', JSON.stringify([...boGoiY(), khoaGoiY(line)]));
            draw();
        } else if (qty) {
            const line = lineOf(qty.dataset.qty);
            const next = line.so_luong + Number(qty.dataset.delta);
            if (next >= 1 && next <= MAX_QTY) setQty(line, next);
        } else if (remove) {
            const line = lineOf(remove.dataset.remove);
            openConfirm(`Xóa "${line.ten}" khỏi giỏ hàng?`,
                () => run(() => postJson(`/api/gio-hang/dong/${line.id}`, undefined, 'DELETE')));
        }
    });

    // Gõ số lượng: số nguyên 1..99 thì lưu; ô trống hoặc sai thì trả lại số cũ.
    document.addEventListener('change', (e) => {
        const input = e.target.closest('[data-qty-input]');
        if (!input) return;
        const line = lineOf(input.dataset.qtyInput);
        const next = Number(input.value);
        if (!Number.isInteger(next) || next < 1 || next > MAX_QTY) {
            toast(`Số lượng phải từ 1 đến ${MAX_QTY}.`, 'error');
            input.value = line.so_luong;
        } else if (next !== line.so_luong) {
            setQty(line, next);
        }
    });
    document.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' && e.target.closest('[data-qty-input]')) e.target.blur();
    });
    $('#mergeModal').addEventListener('click', (e) => {
        const b = e.target.closest('[data-merge]');
        if (!b) return;
        closeModalFrom(b);
        run(() => postJson('/api/gio-hang/gop', { lua_chon: b.dataset.merge }));
    });
    $('#acceptPrices').addEventListener('click', () => run(() => postJson('/api/gio-hang/chap-nhan-gia-moi')));
    $('#goCheckout').addEventListener('click', async () => {
        await load();
        if (items.some(doiGia)) {
            toast('Giá sản phẩm có sự thay đổi, xin vui lòng kiểm tra lại đơn hàng trước khi thanh toán.', 'error');
            return run(() => postJson('/api/gio-hang/chap-nhan-gia-moi'));
        }
        if (!$('#goCheckout').disabled) location.href = '/thanh-toan';
    });
    DH.baoMuaLai();
    load();
})();
