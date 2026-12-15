'use strict';
/*
 * Màn tồn kho (shop-owner và staff dùng chung).
 * GET /api/quan-tri/ton-kho -> bảng; bấm nút -> form một phiếu -> POST /api/quan-tri/phieu-kho -> tải lại bảng.
 * Chỉ staff lập phiếu (hao hụt, hủy, điều chỉnh); chủ shop chỉ xem và có thêm khối "Theo sản phẩm" (biến thể + các lô, ngày nhập, hạn sử dụng)
 * lấy từ GET /api/quan-tri/bien-the và GET /api/quan-tri/lo.
 * Không có nút đóng gói: gói được đóng tự động khi khách đặt đơn (OrderService.reserve), dòng tồn chỉ xuất hiện sau đó.
 * Quyền thật kiểm ở backend (SecurityConfig: POST /phieu-kho chỉ staff).
 */
(() => {
    // Quy cách bán của một biến thể, kèm mã SKU: "500 g (FF-010-01)".
    const spec = (s) => `${BO.num(s.so_luong)} ${esc(s.don_vi)} (${esc(s.sku)})`;
    const available = (s) => s.thuc_te - s.dang_giu;
    const has = (text, v) => String(text).toLowerCase().includes(v.trim().toLowerCase());

    let tableHost = BO.app;
    if (BO.owner) {
        BO.app.innerHTML = '<div data-by-product class="stack" style="gap:8px"></div><h3 class="mt-16">Tồn kho theo lô</h3><div data-by-line></div>';
        tableHost = $('[data-by-line]', BO.app);
        const productHost = $('[data-by-product]', BO.app);
        BO.view(productHost, () => Promise.all([BO.get('/api/quan-tri/bien-the'), BO.get('/api/quan-tri/lo'), BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/ton-kho')]), ([variants, lots, catalog, stock]) => {
            const products = new Map(), images = new Map(catalog.map((c) => [c.id, c.anh_dai_dien]));
            const of = (id, name) => { if (!products.has(id)) products.set(id, { id, name, variants: [], lots: [] }); return products.get(id); };
            variants.forEach((v) => of(v.san_pham_id, v.ten_san_pham).variants.push(v));
            lots.forEach((l) => of(l.product_id, l.ten_san_pham).lots.push(l));
            const stockOf = new Map();
            stock.forEach((s) => stockOf.set(s.lo_id, [...(stockOf.get(s.lo_id) || []), s]));
            const lotRows = (l) => (stockOf.get(l.id) || [null]).map((s) => `<tr><td><a href="/shop-owner/lo?id=${esc(l.id)}">${esc(l.ma_lo)}</a></td><td>${s ? spec(s) : '<span class="muted small">Chưa đóng gói</span>'}</td><td>${BO.date(l.ngay_thu_hoach)}</td><td>${BO.date(l.han_dung)} ${state(l)}</td>
                <td>${s ? BO.num(s.thuc_te) : '-'}</td><td>${s ? BO.num(s.dang_giu) : '-'}</td><td>${s ? BO.num(available(s)) : '-'}</td></tr>`).join('');
            const state = (l) => (l.bi_khoa ? BO.badge('Đã khóa', 'danger') : l.sap_het_han ? BO.badge('Sắp hết hạn', 'warning') : '');
            productHost.innerHTML = [...products.values()].sort((a, b) => a.name.localeCompare(b.name, 'vi')).map((p) => `<details class="card">
                <summary class="card-header" style="cursor:pointer;gap:12px;justify-content:flex-start">${images.get(p.id) ? `<img class="thumb-sm" src="${esc(images.get(p.id))}" alt="${esc(p.name)}">` : '<span class="thumb-sm"></span>'}<strong>${esc(p.name)}</strong><span class="muted small">${p.variants.length} biến thể, ${p.lots.length} lô</span></summary>
                <div class="card-body"><p class="muted small">Quy cách bán: ${p.variants.length ? p.variants.map((v) => `${BO.num(v.so_luong)} ${esc(v.don_vi)} (${esc(v.sku)}${v.dang_ban ? '' : ', ngừng bán'})`).join('; ') : 'chưa có'}</p></div>
                ${p.lots.length ? `<div class="table-wrap"><table class="data-table"><thead><tr><th>Lô</th><th>Quy cách</th><th>Ngày nhập</th><th>Hạn sử dụng</th><th>Thực tế</th><th>Đang giữ</th><th>Khả dụng</th></tr></thead>
                <tbody>${[...p.lots].sort((a, b) => a.han_dung.localeCompare(b.han_dung) || a.id - b.id).map(lotRows).join('')}</tbody></table></div>` : '<div class="card-body"><span class="muted small">Chưa có lô.</span></div>'}
            </details>`).join('') || '<p class="muted">Chưa có sản phẩm.</p>';
        });
    }
    const table = BO.list(tableHost, {
        heads: ['Quy cách', 'Sản phẩm', 'Lô', 'Thực tế', 'Đang giữ', 'Khả dụng', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/ton-kho').then((rows) => rows.map((r) => ({ ...r, id: `${r.sku_id}-${r.lo_id}` }))),
        empty: 'Không có dòng tồn phù hợp.',
        filters: [
            { name: 'sku', html: BO.search('sku', 'Lọc theo mã SKU'), test: (s, v) => has(s.sku, v) },
            { name: 'lo', html: '<input class="input cell-input" type="search" name="lo" aria-label="Lọc theo lô" placeholder="Lọc theo lô">', test: (s, v) => has(s.ma_lo, v) },
            { name: 'ton', html: BO.filter('ton', 'Mọi mức tồn', [['thap', 'Tồn thấp']]), test: (s) => !!s.ton_thap }
        ],
        row: (s) => `<tr><td>${spec(s)}</td><td>${esc(s.ten_san_pham)}</td><td>${esc(s.ma_lo)}</td>
            <td>${BO.num(s.thuc_te)}</td><td>${BO.num(s.dang_giu)}</td><td>${BO.num(available(s))}${s.ton_thap ? ' ' + BO.badge('Tồn thấp', 'warning') : ''}</td>
            <td class="cell-actions">${BO.owner ? '' : BO.button('dispose', 'Hủy hàng', s.id, 'danger')}${BO.owner ? '' : BO.button('adjust', 'Điều chỉnh', s.id)}</td></tr>`
    });

    const reason = BO.input('ly_do', 'Lý do', { attrs: 'required maxlength="255"', cls: 'full' });
    const reject = (field, message) => { throw Object.assign(new Error(message), { status: 422, data: { field } }); };
    async function create(body, done) {
        await BO.send('/api/quan-tri/phieu-kho', body);
        toast(done);
        table.reload();
    }

    // Hao hụt lấy kg từ một lô đã đạt, chưa khóa.
    async function lotForm(title, extra, submit) {
        const lots = (await BO.get('/api/quan-tri/lo')).filter((l) => l.dat && !l.bi_khoa);
        if (!lots.length) throw new Error('Không có lô đạt nào để lập phiếu.');
        const remaining = (l) => l.kg_con;
        const form = BO.form(title,
            `<div class="form-grid">${BO.select('lo_id', 'Lô', lots.map((l) => [l.id, `${l.ma_lo}, ${l.ten_san_pham}`]), '', { attrs: 'required', cls: 'full', hint: '<span data-left></span>' })}${extra}</div>`,
            (v) => { const lot = lots.find((l) => String(l.id) === v.lo_id); return submit(v, lot, remaining(lot)); });
        form.elements.lo_id.addEventListener('change', () => {
            const lot = lots.find((l) => String(l.id) === form.elements.lo_id.value);
            $('[data-left]', form).textContent = lot ? `Còn ${BO.kg(remaining(lot))} chưa đóng gói.` : '';
        });
    }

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
        BO.actions.innerHTML = BO.button('waste', 'Ghi hao hụt', '', 'primary');
        BO.on(BO.actions, { waste });
    }
    BO.on(BO.app, { dispose: (id) => dispose(table.find(id)), adjust: (id) => adjust(table.find(id)) });
})();
