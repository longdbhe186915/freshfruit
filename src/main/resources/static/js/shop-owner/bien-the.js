'use strict';
/*
 * Màn biến thể và giá: chọn sản phẩm -> GET biến thể + lịch sử giá.
 * Thêm / sửa: POST hoặc PUT /bien-the; đặt giá: POST /gia; ngừng bán: PATCH /bien-the/{id}/trang-thai -> tải lại bảng.
 */
(() => {
    let units = [], variants, history, productId = BO.params().get('sp') || '';

    const spec = (v) => `${BO.num(v.so_luong)} ${v.don_vi}`;

    function show() {
        BO.actions.innerHTML = productId ? '<button class="btn btn-primary" type="button">Thêm biến thể</button>' : '';
        const host = $('#variantArea');
        if (!productId) { host.innerHTML = '<div class="card"><div class="empty-state">Chọn một sản phẩm để xem biến thể.</div></div>'; return; }
        host.innerHTML = '<div class="stack"><div data-variants></div><div><h2>Lịch sử giá</h2><div data-history></div></div></div>';
        variants = BO.list($('[data-variants]', host), {
            heads: ['SKU', 'Quy cách', 'Giá bán', 'Tồn', 'Trạng thái', 'Thao tác'],
            load: async () => {
                const asked = productId;
                const rows = await BO.get(`/api/quan-tri/bien-the?san_pham_id=${encodeURIComponent(asked)}`);
                if (asked === productId) fillSkuFilter(rows);
                return rows;
            },
            empty: 'Sản phẩm chưa có biến thể.',
            row: (v) => `<tr><td>${esc(v.sku)}</td><td>${esc(spec(v))}</td>
                <td>${v.gia == null ? '<span class="muted">Chưa đặt</span>' : money(v.gia)}</td><td>${BO.num(v.ton)}</td>
                <td>${v.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Đã ngừng', 'warning')}</td>
                <td class="cell-actions">${v.co_phat_sinh ? '<span class="muted small">Đã phát sinh, không đổi quy cách</span>' : BO.button('edit', 'Sửa', v.id)}
                    ${BO.button('price', 'Đặt giá', v.id)}${BO.button('toggle', v.dang_ban ? 'Ngừng bán' : 'Mở lại', v.id)}</td></tr>`
        });
        history = BO.list($('[data-history]', host), {
            heads: ['Thời điểm', 'SKU', 'Giá cũ', 'Giá mới', 'Người đổi'],
            load: () => BO.get(`/api/quan-tri/gia?san_pham_id=${encodeURIComponent(productId)}`),
            empty: 'Chưa có lần đổi giá nào.',
            pageKey: 'trang_gia',
            filters: [{ name: 'sku', html: BO.filter('sku', 'Mọi SKU', []), test: (h, v) => h.sku === v }],
            row: (h) => `<tr><td>${BO.date(h.thoi_diem)}</td><td>${esc(h.sku)}</td><td>${h.gia_cu == null ? '' : money(h.gia_cu)}</td>
                <td>${money(h.gia_moi)}</td><td>${esc(h.nguoi_doi)}</td></tr>`
        });
    }

    function fillSkuFilter(rows) {
        const el = $('[data-history] [name="sku"]');
        const current = BO.params().get('sku') || '';
        el.innerHTML = BO.options(rows.map((v) => [v.sku, v.sku]), current, 'Mọi SKU');
    }

    function edit(v) {
        BO.form(v ? `Sửa biến thể ${v.sku}` : 'Thêm biến thể',
            `<div class="form-grid">
             ${BO.input('so_luong', 'Số lượng', { type: 'number', value: v?.so_luong, attrs: 'required min="0.001" step="any"' })}
             ${BO.select('don_vi', 'Đơn vị cân', units.map((u) => [u.ma, u.ten]), v?.don_vi, { attrs: 'required' })}</div>
             ${v ? '' : '<p class="muted small">Mã SKU được hệ thống tự sinh, tồn ban đầu bằng 0.</p>'}`,
            async (values) => {
                const body = { so_luong: Number(values.so_luong), don_vi: values.don_vi };
                if (variants.all().some((x) => x.id !== v?.id && x.so_luong === body.so_luong && x.don_vi === body.don_vi))
                    throw Object.assign(new Error('Sản phẩm đã có biến thể cùng quy cách.'), { status: 409, data: { field: 'so_luong' } });
                await BO.send(v ? `/api/quan-tri/bien-the/${v.id}` : '/api/quan-tri/bien-the', v ? body : { ...body, san_pham_id: Number(productId) }, v ? 'PUT' : 'POST');
                toast('Đã lưu biến thể.');
                variants.reload();
            });
    }

    function price(v) {
        BO.form(`Đặt giá cho ${v.sku}`,
            `${BO.input('gia', 'Giá bán mới (đ)', { type: 'number', value: v.gia ?? '', attrs: 'required min="1" step="1"', hint: 'Chỉ áp dụng cho giỏ hàng và đơn mới.' })}`,
            async (values) => {
                try {
                    await BO.send('/api/quan-tri/gia', { sku_id: v.id, gia: Number(values.gia) });
                } catch (e) {
                    const min = e.data?.gia_toi_thieu;
                    if (min == null) throw e;
                    throw Object.assign(new Error(`${e.message} Giá thấp nhất được phép: ${money(min)}.`), { status: e.status, data: { field: 'gia' } });
                }
                toast('Đã đặt giá.');
                variants.reload();
                history.reload();
            });
    }

    function start(products) {
        BO.app.innerHTML = `<div class="toolbar"><select class="select" id="product" aria-label="Sản phẩm">
            ${BO.options(products.map((p) => [p.id, p.ten]), productId, 'Chọn sản phẩm')}</select>
            <span class="muted small">Đơn vị cân (chỉ xem): ${units.map((u) => esc(`${u.ten} (hệ số ${BO.num(u.he_so)})`)).join(', ')}</span></div><div id="variantArea"></div>`;
        $('#product').onchange = (e) => {
            productId = e.target.value;
            ['sp', 'sku', 'trang', 'trang_gia'].forEach((k) => BO.setParam(k, k === 'sp' ? productId : ''));
            show();
        };
        show();
        BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
        BO.on(BO.app, {
            edit: (id) => edit(variants.find(id)),
            price: (id) => price(variants.find(id)),
            toggle: async (id) => {
                await BO.send(`/api/quan-tri/bien-the/${id}/trang-thai`, { dang_ban: !variants.find(id).dang_ban }, 'PATCH');
                variants.reload();
            }
        });
    }

    BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/don-vi-can')]),
        ([products, u]) => { units = u; start(products); });
})();
