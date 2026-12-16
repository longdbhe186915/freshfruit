'use strict';
/*
 * Màn tồn kho (shop-owner và staff dùng chung một bố cục).
 * GET /api/quan-tri/bien-the, /lo, /san-pham, /ton-kho, /ton-kho/san-pham -> thanh lọc + danh sách sản phẩm (biến thể + các lô, mỗi lô một dòng tính bằng kg).
 * Chủ shop đặt ngưỡng cảnh báo tồn thấp của từng sản phẩm. Nhân viên bấm nút ở dòng lô -> form một phiếu -> POST /api/quan-tri/phieu-kho -> tải lại danh sách.
 * Không có nút đóng gói: gói được đóng tự động khi khách đặt đơn (OrderService.reserve), dòng tồn theo quy cách chỉ xuất hiện sau đó.
 * Quyền thật kiểm ở backend (SecurityConfig: POST /phieu-kho chỉ staff).
 */
(() => {
    const has = (text, v) => khopTuKhoa(text, v);

    // Khối lượng dễ đọc: dưới 1 kg hiện bằng gam để chủ shop không phải đọc số thập phân dài.
    const weight = (kg) => (Number(kg) < 1 ? `${BO.num(Number(kg) * 1000)} g` : BO.kg(kg));
    let total = new Map(), stockRows = [], loadProducts = () => {};

    // Chủ shop và nhân viên cùng một bố cục: thanh lọc, rồi danh sách sản phẩm gập được; mỗi lô một dòng. Nhân viên có thêm cột thao tác.
    BO.app.innerHTML = `<div class="toolbar" data-filters>${BO.search('q', 'Tìm theo tên sản phẩm, SKU hoặc mã lô')}
        ${BO.filter('ton', 'Mọi mức tồn', [['thap', 'Tồn thấp'], ['chua_dat', 'Chưa đặt ngưỡng'], ['het', 'Hết hàng']])}
        ${BO.filter('han', 'Mọi hạn sử dụng', [['sap_het_han', 'Có lô sắp hết hạn'], ['can_huy', 'Có lô cần hủy'], ['bi_khoa', 'Có lô đã khóa']])}
        ${BO.filter('nguon', 'Mọi nguồn hàng', [['thu_hoach', 'Tự trồng'], ['mua_ngoai', 'Nhập ngoài']])}
        <span class="spacer"></span><span class="muted small" data-count></span></div>
        <div data-by-product class="stack product-stock"></div>`;
    const filters = $('[data-filters]', BO.app), productHost = $('[data-by-product]', BO.app);
    let byId = new Map();

    // Ẩn hiện thẻ có sẵn thay vì dựng lại, để thẻ đang mở không bị gập khi đổi bộ lọc.
    const applyFilters = () => {
        const value = (name) => $(`[name="${name}"]`, filters).value;
        const q = value('q'), ton = value('ton'), han = value('han'), nguon = value('nguon');
        let shown = 0;
        $$('details[data-product]', productHost).forEach((card) => {
            const p = byId.get(card.dataset.product), t = total.get(p.id) ?? {};
            const ok = (!q || has(p.name, q) || p.variants.some((v) => has(v.sku, q)) || p.lots.some((l) => has(l.ma_lo, q)))
                && (!ton || (ton === 'thap' ? !!t.ton_thap : ton === 'chua_dat' ? t.nguong_kg == null : Number(t.tong_kg ?? 0) <= 0))
                && (!han || p.lots.some((l) => !!l[han]))
                && (!nguon || p.lots.some((l) => l.nguon === nguon));
            card.hidden = !ok;
            if (ok) shown += 1;
        });
        $('[data-count]', filters).textContent = `${shown} sản phẩm`;
        $('[data-empty]', productHost)?.toggleAttribute('hidden', shown > 0);
    };
    filters.addEventListener('input', applyFilters);

    loadProducts = () => BO.view(productHost, () => Promise.all([BO.get('/api/quan-tri/bien-the'), BO.get('/api/quan-tri/lo'), BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/ton-kho'), BO.get('/api/quan-tri/ton-kho/san-pham')]), ([variants, lots, catalog, stock, totals]) => {
        const products = new Map(), images = new Map(catalog.map((c) => [c.id, c.anh_dai_dien]));
        total = new Map(totals.map((t) => [t.product_id, t]));
        const of = (id, name) => { if (!products.has(id)) products.set(id, { id, name, variants: [], lots: [] }); return products.get(id); };
        variants.forEach((v) => of(v.san_pham_id, v.ten_san_pham).variants.push(v));
        lots.forEach((l) => of(l.product_id, l.ten_san_pham).lots.push(l));
        stockRows = stock;
        const stockOf = new Map();
        stock.forEach((s) => stockOf.set(s.lo_id, [...(stockOf.get(s.lo_id) || []), s]));
        // Một lô một dòng, tính bằng kg: kg thô chưa đóng gói + các gói đã đóng (mọi quy cách) quy ra kg. Quy cách chỉ xem ở lịch sử phiếu kho.
        const lotRows = (l) => {
            const rows = stockOf.get(l.id) || [];
            const sum = (f) => rows.reduce((kg, s) => kg + f(s) * Number(s.kg_moi_goi), 0);
            const onHand = Number(l.kg_con) + sum((s) => s.thuc_te), held = sum((s) => s.dang_giu);
            return `<tr><td><a href="/${BO.owner ? 'shop-owner' : 'staff'}/lo?id=${esc(l.id)}">${esc(l.ma_lo)}</a></td><td>${BO.date(l.ngay_thu_hoach)}</td><td>${BO.date(l.han_dung)} ${state(l)}</td>
            <td>${l.gia_nhap_kg == null ? '-' : money(l.gia_nhap_kg)}</td><td>${weight(l.kg_dat)}</td><td>${weight(l.kg_da_ban)}</td><td>${weight(onHand)}</td><td>${weight(held)}</td><td>${weight(onHand - held)}</td>${BO.owner ? '' : `<td class="cell-actions">${BO.button('dispose', 'Hủy hàng', l.id, 'danger')}${BO.button('adjust', 'Điều chỉnh', l.id)}</td>`}</tr>`;
        };
        const state = (l) => (l.bi_khoa ? BO.badge('Đã khóa', 'danger') : l.sap_het_han ? BO.badge('Sắp hết hạn', 'warning') : '');
        const sorted = [...products.values()].sort((a, b) => a.name.localeCompare(b.name, 'vi'));
        byId = new Map(sorted.map((p) => [String(p.id), p]));
        productHost.innerHTML = sorted.map((p) => `<details class="card" data-product="${esc(p.id)}">
            <summary class="card-header product-stock-head">${images.get(p.id) ? `<img class="thumb-sm" src="${esc(images.get(p.id))}" alt="${esc(p.name)}">` : '<span class="thumb-sm"></span>'}<strong>${esc(p.name)}</strong><span class="muted small">${p.variants.length} biến thể, ${p.lots.length} lô</span><span class="spacer"></span><a class="btn btn-outline btn-sm" href="/${BO.owner ? 'shop-owner' : 'staff'}/chi-tiet-ton-kho?id=${esc(p.id)}">Chi tiết</a><span class="product-stock-total">Tổng kho: ${weight(total.get(p.id)?.tong_kg ?? 0)}</span>${total.get(p.id)?.ton_thap ? BO.badge('Tồn thấp', 'warning') : ''}</summary>
            <div class="card-body"><div class="summary-list">
                <div class="summary-row"><span class="muted">Quy cách bán</span><span>${p.variants.length ? p.variants.map((v) => `${BO.num(v.so_luong)} ${esc(v.don_vi)} (${esc(v.sku)}${v.dang_ban ? '' : ', ngừng bán'})`).join('; ') : 'chưa có'}</span></div>
                <div class="summary-row"><span class="muted">Ngưỡng cảnh báo tồn thấp</span><span class="cell-actions">${total.get(p.id)?.nguong_kg == null ? 'Chưa đặt' : `${weight(total.get(p.id).nguong_kg)} trở xuống`}
                    ${BO.owner ? BO.button('threshold', total.get(p.id)?.nguong_kg == null ? 'Đặt ngưỡng' : 'Sửa', p.id) : ''}
                    ${BO.owner || total.get(p.id)?.nguong_kg == null ? '' : BO.button('clearThreshold', 'Bỏ', p.id, 'ghost')}</span></div>
            </div></div>
            ${p.lots.length ? `<div class="table-wrap"><table class="data-table"><thead><tr><th>Lô</th><th>Ngày nhập</th><th>Hạn sử dụng</th><th>Giá nhập/kg</th><th>Nhập ban đầu</th><th>Đã bán</th><th>Thực tế</th><th>Đang giữ</th><th>Còn bán được</th>${BO.owner ? '' : '<th></th>'}</tr></thead>
            <tbody>${[...p.lots].sort((a, b) => a.han_dung.localeCompare(b.han_dung) || a.id - b.id).map(lotRows).join('')}</tbody></table></div>` : '<div class="card-body"><span class="muted small">Chưa có lô.</span></div>'}
        </details>`).join('') + '<p class="muted" data-empty hidden>Không có sản phẩm phù hợp.</p>';
        applyFilters();
    });
    loadProducts();

    const reason = BO.input('ly_do', 'Lý do', { attrs: 'required maxlength="255"', cls: 'full' });
    const reject = (field, message) => { throw Object.assign(new Error(message), { status: 422, data: { field } }); };
    async function create(body, done) {
        await BO.send('/api/quan-tri/phieu-kho', body);
        toast(done);
        loadProducts();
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

    // Hủy và điều chỉnh làm theo số gói của một quy cách; chọn quy cách trong các gói đã đóng của lô.
    const packedOf = (loId) => {
        const rows = stockRows.filter((s) => s.lo_id === Number(loId));
        if (!rows.length) throw new Error('Lô chưa có gói đã đóng. Kg chưa đóng gói thì dùng "Ghi hao hụt".');
        return rows;
    };
    const skuSelect = (rows) => BO.select('sku_id', 'Quy cách', rows.map((s) => [s.sku_id, `${BO.num(s.so_luong)} ${s.don_vi} (${s.sku}), tồn ${BO.num(s.thuc_te)} gói`]), '', { attrs: 'required', cls: 'full' });

    function dispose(loId) {
        const rows = packedOf(loId), lot = rows[0].ma_lo;
        BO.form(`Hủy hàng, lô ${lot}`,
            `<p class="muted">Phiếu đã lập không sửa, không xóa được. Chỉ hủy được phần chưa giữ cho đơn.</p><div class="form-grid">
             ${skuSelect(rows)}${BO.input('so_luong', 'Số gói hủy', { type: 'number', attrs: 'required min="1" step="1"' })}${reason}</div>`,
            (v) => create({ loai: 'huy', lo_id: Number(loId), sku_id: Number(v.sku_id), so_luong: Number(v.so_luong), ly_do: v.ly_do }, 'Đã lập phiếu hủy.'),
            { ok: 'Xác nhận hủy hàng', danger: true });
    }

    function adjust(loId) {
        const rows = packedOf(loId), lot = rows[0].ma_lo;
        const form = BO.form(`Điều chỉnh tồn, lô ${lot}`,
            `<p>Nhập số gói đếm thực tế. <span data-diff></span></p><div class="form-grid">
             ${skuSelect(rows)}${BO.input('so_dem', 'Số đếm thực (gói)', { type: 'number', attrs: 'required min="0" step="1"' })}${reason}</div>`,
            (v) => {
                const s = rows.find((r) => String(r.sku_id) === v.sku_id);
                if (Number(v.so_dem) === s.thuc_te) reject('so_dem', 'Số đếm trùng tồn hệ thống, không cần điều chỉnh.');
                return create({ loai: 'dieu_chinh', lo_id: Number(loId), sku_id: s.sku_id, so_dem: Number(v.so_dem), ly_do: v.ly_do }, 'Đã lập phiếu điều chỉnh.');
            });
        const showDiff = () => {
            const s = rows.find((r) => String(r.sku_id) === form.elements.sku_id.value), n = form.elements.so_dem.value;
            $('[data-diff]', form).textContent = !s || n === '' ? '' : `Tồn hệ thống ${BO.num(s.thuc_te)}, chênh lệch: ${Number(n) - s.thuc_te > 0 ? '+' : ''}${BO.num(Number(n) - s.thuc_te)}`;
        };
        form.addEventListener('input', showDiff);
        form.addEventListener('change', showDiff);
    }

    const thresholdUrl = (id) => `/api/quan-tri/ton-kho/san-pham/${encodeURIComponent(id)}/nguong`;
    const saved = (message) => { toast(message); loadProducts(); };

    // Chủ shop chọn đơn vị gam hoặc kg trong hộp thoại; server luôn nhận kg.
    function threshold(id) {
        const t = total.get(Number(id)) ?? {};
        const current = t.nguong_kg == null ? null : Number(t.nguong_kg);
        const inGram = current != null && current < 1;
        BO.form(`Ngưỡng cảnh báo: ${t.ten_san_pham ?? ''}`,
            `<p class="muted">Tổng kho hiện tại: <strong>${weight(t.tong_kg ?? 0)}</strong>. Khi tổng kho còn bằng hoặc dưới mức này, hệ thống báo tồn thấp.</p>
             <div class="form-grid">${BO.input('gia_tri', 'Mức cảnh báo', { type: 'number', value: current == null ? '' : inGram ? Math.round(current * 1e6) / 1e3 : current, attrs: 'required min="0" step="any"' })}
             ${BO.select('don_vi', 'Đơn vị', [['kg', 'kg'], ['g', 'gam (g)']], inGram ? 'g' : 'kg', { attrs: 'required' })}</div>`,
            async (v) => {
                const kg = v.don_vi === 'g' ? Number(v.gia_tri) / 1000 : Number(v.gia_tri);
                if (!(kg >= 0.001)) reject('gia_tri', 'Mức cảnh báo tối thiểu là 1 gam.');
                await BO.send(thresholdUrl(id), { nguong_kg: kg }, 'PUT');
                saved('Đã lưu ngưỡng cảnh báo.');
            });
    }

    async function clearThreshold(id) {
        await BO.send(thresholdUrl(id), { nguong_kg: null }, 'PUT');
        saved('Đã bỏ ngưỡng cảnh báo.');
    }

    if (!BO.owner) {
        BO.actions.innerHTML = BO.button('waste', 'Ghi hao hụt', '', 'primary');
        BO.on(BO.actions, { waste });
    }
    BO.on(BO.app, { dispose, adjust, threshold, clearThreshold });
})();
