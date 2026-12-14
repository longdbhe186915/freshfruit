'use strict';
/*
 * Màn tồn kho (shop-owner và staff dùng chung).
 * GET /api/quan-tri/ton-kho -> bảng; bấm nút -> form một phiếu -> POST /api/quan-tri/phieu-kho -> tải lại bảng.
 * Staff có đóng gói, hao hụt (lấy lô từ GET /api/quan-tri/lo) và hủy hàng; chủ shop chỉ xem và điều chỉnh.
 * Nút chỉ là UI: backend vẫn cho chủ shop POST /phieu-kho mọi loại phiếu (xem SecurityConfig, SPEC feat-kho).
 */
(() => {
    const available = (s) => s.thuc_te - s.dang_giu;
    const has = (text, v) => String(text).toLowerCase().includes(v.trim().toLowerCase());

    const table = BO.list(BO.app, {
        heads: ['SKU', 'Sản phẩm', 'Lô', 'Thực tế', 'Đang giữ', 'Khả dụng', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/ton-kho').then((rows) => rows.map((r) => ({ ...r, id: `${r.sku_id}-${r.lo_id}` }))),
        empty: 'Không có dòng tồn phù hợp.',
        filters: [
            { name: 'sku', html: BO.search('sku', 'Lọc theo SKU'), test: (s, v) => has(s.sku, v) },
            { name: 'lo', html: '<input class="input cell-input" type="search" name="lo" aria-label="Lọc theo lô" placeholder="Lọc theo lô">', test: (s, v) => has(s.ma_lo, v) },
            { name: 'ton', html: BO.filter('ton', 'Mọi mức tồn', [['thap', 'Tồn thấp']]), test: (s) => !!s.ton_thap }
        ],
        row: (s) => `<tr><td>${esc(s.sku)}</td><td>${esc(s.ten_san_pham)}</td><td>${esc(s.ma_lo)}</td>
            <td>${BO.num(s.thuc_te)}</td><td>${BO.num(s.dang_giu)}</td><td>${BO.num(available(s))}${s.ton_thap ? ' ' + BO.badge('Tồn thấp', 'warning') : ''}</td>
            <td class="cell-actions">${BO.owner ? '' : BO.button('dispose', 'Hủy hàng', s.id, 'danger')}${BO.button('adjust', 'Điều chỉnh', s.id)}</td></tr>`
    });

    const reason = BO.input('ly_do', 'Lý do', { attrs: 'required maxlength="255"', cls: 'full' });
    const reject = (field, message) => { throw Object.assign(new Error(message), { status: 422, data: { field } }); };
    async function create(body, done) {
        await BO.send('/api/quan-tri/phieu-kho', body);
        toast(done);
        table.reload();
    }

    // Đóng gói và hao hụt đều lấy nguyên liệu từ một lô đã đạt, chưa khóa.
    async function lotForm(title, extra, submit) {
        const lots = (await BO.get('/api/quan-tri/lo')).filter((l) => l.dat && !l.bi_khoa);
        if (!lots.length) throw new Error('Không có lô đạt nào để lập phiếu.');
        const remaining = (l) => l.kg_dat - l.kg_da_dong;
        const form = BO.form(title,
            `<div class="form-grid">${BO.select('lo_id', 'Lô', lots.map((l) => [l.id, `${l.ma_lo}, ${l.ten_san_pham}`]), '', { attrs: 'required', cls: 'full', hint: '<span data-left></span>' })}${extra}</div>`,
            (v) => { const lot = lots.find((l) => String(l.id) === v.lo_id); return submit(v, lot, remaining(lot)); });
        form.elements.lo_id.addEventListener('change', () => {
            const lot = lots.find((l) => String(l.id) === form.elements.lo_id.value);
            $('[data-left]', form).textContent = lot ? `Còn đóng được ${BO.kg(remaining(lot))}.` : '';
            if (form.elements.sku_id) form.elements.sku_id.innerHTML = BO.options((lot?.sku || []).map((s) => [s.id, s.sku]), '', 'Chọn');
        });
    }

    const pack = () => lotForm('Phiếu đóng gói',
        BO.select('sku_id', 'SKU', [], '', { attrs: 'required' }) + BO.input('so_luong', 'Số lượng', { type: 'number', attrs: 'required min="1" step="1"' }),
        (v, lot, left) => {
            const sku = lot.sku.find((s) => String(s.id) === v.sku_id);
            // So theo gam để tránh sai số thực.
            if (Math.round(Number(v.so_luong) * sku.kg_moi_don_vi * 1000) > Math.round(left * 1000))
                reject('so_luong', `Vượt kg đạt của lô, chỉ còn ${BO.kg(left)}.`);
            return create({ loai: 'dong_goi', lo_id: lot.id, sku_id: sku.id, so_luong: Number(v.so_luong) }, 'Đã lập phiếu đóng gói.');
        });

    const waste = () => lotForm('Phiếu hao hụt',
        BO.input('khoi_luong_kg', 'Khối lượng hao hụt (kg)', { type: 'number', attrs: 'required min="0.001" step="any"' }) + reason,
        (v, lot) => create({ loai: 'hao_hut', lo_id: lot.id, khoi_luong_kg: Number(v.khoi_luong_kg), ly_do: v.ly_do }, 'Đã ghi hao hụt.'));

    function dispose(s) {
        BO.form(`Hủy hàng ${s.sku}, lô ${s.ma_lo}`,
            `<p class="muted">Tồn thực tế: ${BO.num(s.thuc_te)}. Phiếu đã lập không sửa, không xóa được.</p><div class="form-grid">
             ${BO.input('so_luong', 'Số lượng hủy', { type: 'number', attrs: `required min="1" max="${s.thuc_te}" step="1"` })}${reason}</div>`,
            (v) => create({ loai: 'huy', lo_id: s.lo_id, sku_id: s.sku_id, so_luong: Number(v.so_luong), ly_do: v.ly_do }, 'Đã lập phiếu hủy.'),
            { ok: 'Xác nhận hủy hàng', danger: true });
    }

    function adjust(s) {
        const form = BO.form(`Điều chỉnh ${s.sku}, lô ${s.ma_lo}`,
            `<p>Tồn hệ thống: <strong>${BO.num(s.thuc_te)}</strong>. <span data-diff></span></p><div class="form-grid">
             ${BO.input('so_dem', 'Số đếm thực', { type: 'number', attrs: 'required min="0" step="1"' })}${reason}</div>`,
            (v) => {
                if (Number(v.so_dem) === s.thuc_te) reject('so_dem', 'Số đếm trùng tồn hệ thống, không cần điều chỉnh.');
                return create({ loai: 'dieu_chinh', lo_id: s.lo_id, sku_id: s.sku_id, so_dem: Number(v.so_dem), ly_do: v.ly_do }, 'Đã lập phiếu điều chỉnh.');
            });
        form.elements.so_dem.addEventListener('input', (e) => {
            const diff = Number(e.target.value) - s.thuc_te;
            $('[data-diff]', form).textContent = e.target.value === '' ? '' : `Chênh lệch: ${diff > 0 ? '+' : ''}${BO.num(diff)}`;
        });
    }

    if (!BO.owner) {
        BO.actions.innerHTML = `${BO.button('pack', 'Đóng gói', '', 'primary')} ${BO.button('waste', 'Ghi hao hụt')}`;
        BO.on(BO.actions, { pack, waste });
    }
    BO.on(BO.app, { dispose: (id) => dispose(table.find(id)), adjust: (id) => adjust(table.find(id)) });
})();
