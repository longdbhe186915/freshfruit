'use strict';
/*
 * Màn biến thể và giá: GET /api/quan-tri/bien-the (mọi biến thể, xếp mới nhất lên đầu) -> bảng có tìm theo tên/SKU và lọc trạng thái.
 * Thêm / sửa: POST hoặc PUT /bien-the (kèm giá); biến thể đã phát sinh chỉ đổi giá: POST /gia; ngừng bán: PATCH /bien-the/{id}/trang-thai -> tải lại bảng.
 * Giá vốn tối đa (tùy chọn): PUT /bien-the/{id}/gia-von-toi-da {gia_von_toi_da đ/kg}, null là bỏ; màn hình nhập theo đơn vị của biến thể (đ/kg hoặc đ/g); chỉ dùng để cảnh báo khi duyệt đơn.
 * Lịch sử giá của một biến thể: GET /gia?san_pham_id= lọc theo SKU, hiện trong hộp thoại.
 */
(() => {
    let units = [], products = [], variants;

    const spec = (v) => `${BO.num(v.so_luong)} ${v.don_vi}`;
    const has = (text, v) => String(text).toLowerCase().includes(v.trim().toLowerCase());

    // Ô giá dùng chung cho thêm và sửa; giá thấp hơn mức cho phép thì báo lỗi ngay ở ô giá.
    const priceInput = (v) => BO.input('gia', 'Giá bán (đ)', { type: 'number', value: v?.gia ?? '', attrs: 'required min="1" step="1"' });
    const priceError = (e) => {
        const min = e.data?.gia_toi_thieu;
        return min == null ? e : Object.assign(new Error(`${e.message} Giá thấp nhất được phép: ${money(min)}.`), { status: e.status, data: { field: 'gia' } });
    };

    // Giá vốn tối đa nhập theo đơn vị của biến thể (đ/kg hoặc đ/g); lưu đ/kg. Tùy chọn, để trống là không cảnh báo.
    const ceilingInput = (v) => BO.input('gia_von_toi_da', 'Giá vốn tối đa (đ)', {
        type: 'number', value: v?.gia_von_toi_da == null ? '' : round4(Number(v.gia_von_toi_da) * unitFactor(v)), attrs: 'min="0.0001" step="any"'
    });

    function edit(v) {
        // Biến thể đã phát sinh đơn không đổi được số lượng và đơn vị, chỉ đổi giá.
        const priceOnly = v?.co_phat_sinh;
        const f = BO.form(v ? `Sửa biến thể ${v.sku}` : 'Thêm biến thể',
            `<div class="form-grid">
             ${v ? '' : BO.select('san_pham_id', 'Sản phẩm', products.map((p) => [p.id, p.ten]), '', { attrs: 'required', cls: 'full' })}
             ${priceOnly ? '' : BO.input('so_luong', 'Tên biến thể', { type: 'number', value: v?.so_luong, attrs: 'required min="0.001" step="any"' })}
             ${priceOnly ? '' : BO.select('don_vi', 'Đơn vị cân', units.map((u) => [u.ma, u.ma]), v?.don_vi ?? 'kg', { attrs: 'required' })}
             ${ceilingInput(v)}
             ${priceInput(v)}</div>`,
            async (values) => {
                const gia = Number(values.gia);
                let savedId = v?.id;
                try {
                    if (priceOnly) {
                        await BO.send('/api/quan-tri/gia', { sku_id: v.id, gia });
                    } else {
                        const body = { so_luong: Number(values.so_luong), don_vi: values.don_vi, gia };
                        const productId = v ? v.san_pham_id : Number(values.san_pham_id);
                        if (variants.all().some((x) => x.id !== v?.id && x.san_pham_id === productId && x.so_luong === body.so_luong && x.don_vi === body.don_vi))
                            throw Object.assign(new Error('Sản phẩm đã có biến thể trùng số lượng và đơn vị.'), { status: 409, data: { field: 'so_luong' } });
                        const res = await BO.send(v ? `/api/quan-tri/bien-the/${v.id}` : '/api/quan-tri/bien-the', v ? body : { ...body, san_pham_id: productId }, v ? 'PUT' : 'POST');
                        savedId = v ? v.id : res.id;
                    }
                } catch (e) {
                    throw priceError(e);
                }
                // Biến thể đã lưu; trần lưu riêng, chỉ gọi khi có nhập hoặc cần xóa trần cũ.
                const raw = values.gia_von_toi_da;
                if (raw !== '' || v?.gia_von_toi_da != null) {
                    const f = unitFactor({ don_vi: values.don_vi ?? v.don_vi });
                    await BO.send(`/api/quan-tri/bien-the/${savedId}/gia-von-toi-da`, { gia_von_toi_da: raw === '' ? null : round4(Number(raw) / f) }, 'PUT');
                }
                toast('Đã lưu biến thể.');
                variants.reload();
            });
        if (!priceOnly) BO.liveCheck(f, ['san_pham_id', 'so_luong', 'don_vi'], (x) => {
            const productId = v ? v.san_pham_id : Number(x.san_pham_id);
            const qty = Number(x.so_luong), unit = x.don_vi ?? v.don_vi;
            return productId && qty > 0 && variants.all().some((o) => o.id !== v?.id && o.san_pham_id === productId && o.so_luong === qty && o.don_vi === unit)
                ? { field: 'so_luong', message: 'Sản phẩm đã có biến thể trùng số lượng và đơn vị.' } : null;
        });
    }

    // Sửa riêng giá vốn tối đa từ bảng: đơn có lô vượt mức này thì lúc duyệt chủ shop được nhắc. Để trống là bỏ.
    const unitFactor = (v) => Number(units.find((u) => u.ma === v.don_vi)?.he_so ?? 1);
    const round4 = (n) => Math.round(n * 1e4) / 1e4;
    function ceiling(v) {
        const f = unitFactor(v);
        BO.form(`Giá vốn tối đa ${v.sku}`,
            `<div class="form-grid">${BO.input('gia_von_toi_da', `Giá vốn tối đa mỗi ${v.don_vi} (đ)`, { type: 'number', value: v.gia_von_toi_da == null ? '' : round4(Number(v.gia_von_toi_da) * f), attrs: 'min="0.0001" step="any"' })}</div>`,
            async (values) => {
                await BO.send(`/api/quan-tri/bien-the/${v.id}/gia-von-toi-da`, { gia_von_toi_da: values.gia_von_toi_da === '' ? null : round4(Number(values.gia_von_toi_da) / f) }, 'PUT');
                toast('Đã lưu giá vốn tối đa.');
                variants.reload();
            });
    }

    // API trả lịch sử giá cả sản phẩm; chỉ giữ các lần đổi của SKU được chọn.
    function history(v) {
        const m = BO.modal(`Lịch sử giá ${v.sku}`, '<div></div>');
        const host = $('.modal-body > div', m);
        BO.view(host, async () => (await BO.get(`/api/quan-tri/gia?san_pham_id=${encodeURIComponent(v.san_pham_id)}`)).filter((h) => h.sku === v.sku), (rows) => {
            host.innerHTML = rows.length
                ? `<div class="table-wrap"><table class="data-table"><thead><tr><th>Thời điểm</th><th>Giá cũ</th><th>Giá mới</th><th>Người đổi</th></tr></thead><tbody>
                   ${rows.map((h) => `<tr><td>${BO.date(h.thoi_diem)}</td><td>${h.gia_cu == null ? '' : money(h.gia_cu)}</td><td>${money(h.gia_moi)}</td><td>${esc(h.nguoi_doi)}</td></tr>`).join('')}
                   </tbody></table></div>`
                : '<div class="empty-state">Chưa có lần đổi giá nào.</div>';
        });
    }

    function start() {
        BO.app.innerHTML = `<p class="muted small">Đơn vị cân (chỉ xem): ${units.map((u) => esc(`${u.ma} (hệ số ${BO.num(u.he_so)})`)).join(', ')}</p><div id="variantArea"></div>`;
        BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm biến thể</button>';
        BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
        variants = BO.list($('#variantArea'), {
            heads: ['ID', 'SKU', 'Sản phẩm', 'Biến thể', 'Giá bán', 'Giá vốn tối đa', 'Còn bán được', 'Trạng thái', 'Thao tác'],
            load: () => BO.get('/api/quan-tri/bien-the').then((rows) => rows.sort((x, y) => y.id - x.id)), // biến thể mới nhất lên đầu
            empty: 'Không có biến thể phù hợp.',
            filters: [
                { name: 'q', html: BO.search('q', 'Tìm theo tên sản phẩm hoặc SKU'), test: (v, q) => has(v.ten_san_pham, q) || has(v.sku, q) },
                { name: 'san_pham', html: BO.filter('san_pham', 'Mọi sản phẩm', products.map((p) => [p.id, p.ten])), test: (v, id) => String(v.san_pham_id) === id },
                { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', [['ban', 'Đang bán'], ['ngung', 'Đã ngừng']]), test: (v, s) => v.dang_ban === (s === 'ban') }
            ],
            row: (v) => `<tr><td class="muted">#${esc(v.id)}</td><td>${esc(v.sku)}</td><td>${esc(v.ten_san_pham)}</td><td>${esc(spec(v))}</td>
                <td>${v.gia == null ? '<span class="muted">Chưa đặt</span>' : money(v.gia)}</td><td>${v.gia_von_toi_da == null ? '<span class="muted">Chưa đặt</span>' : money(round4(Number(v.gia_von_toi_da) * unitFactor(v)))}/${esc(v.don_vi)}</td><td>${BO.num(v.ton)}</td>
                <td>${v.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Đã ngừng', 'warning')}</td>
                <td class="cell-actions">${BO.button('edit', 'Sửa', v.id)}
                    ${BO.button('ceiling', 'Giá vốn tối đa', v.id)}${BO.button('history', 'Lịch sử giá', v.id)}${BO.button('toggle', v.dang_ban ? 'Ngừng bán' : 'Mở lại', v.id)}</td></tr>`
        });
        BO.on(BO.app, {
            edit: (id) => edit(variants.find(id)),
            history: (id) => history(variants.find(id)),
            ceiling: (id) => ceiling(variants.find(id)),
            toggle: async (id) => {
                await BO.send(`/api/quan-tri/bien-the/${id}/trang-thai`, { dang_ban: !variants.find(id).dang_ban }, 'PATCH');
                variants.reload();
            }
        });
    }

    BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/don-vi-can')]),
        ([p, u]) => { products = p; units = u; start(); });
})();
