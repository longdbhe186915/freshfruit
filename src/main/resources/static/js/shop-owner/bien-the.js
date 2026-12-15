'use strict';
/*
 * Màn biến thể và giá: GET /api/quan-tri/bien-the (mọi biến thể, id tăng dần) -> bảng có tìm theo tên/SKU và lọc trạng thái.
 * Thêm / sửa: POST hoặc PUT /bien-the (kèm giá); biến thể đã phát sinh chỉ đổi giá: POST /gia; ngừng bán: PATCH /bien-the/{id}/trang-thai -> tải lại bảng.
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

    function edit(v) {
        // Biến thể đã phát sinh đơn không đổi được quy cách, chỉ đổi giá.
        const priceOnly = v?.co_phat_sinh;
        BO.form(v ? `Sửa biến thể ${v.sku}` : 'Thêm biến thể',
            `<div class="form-grid">
             ${v ? '' : BO.select('san_pham_id', 'Sản phẩm', products.map((p) => [p.id, p.ten]), '', { attrs: 'required', cls: 'full' })}
             ${priceOnly ? '' : BO.input('so_luong', 'Số lượng', { type: 'number', value: v?.so_luong, attrs: 'required min="0.001" step="any"' })}
             ${priceOnly ? '' : BO.select('don_vi', 'Đơn vị cân', units.map((u) => [u.ma, u.ten]), v?.don_vi, { attrs: 'required' })}
             ${priceInput(v)}</div>
             ${priceOnly ? '<p class="muted small">Biến thể đã phát sinh đơn nên chỉ đổi được giá.</p>' : ''}
             ${v ? '' : '<p class="muted small">Mã SKU được hệ thống tự sinh, tồn ban đầu bằng 0.</p>'}`,
            async (values) => {
                const gia = Number(values.gia);
                try {
                    if (priceOnly) {
                        await BO.send('/api/quan-tri/gia', { sku_id: v.id, gia });
                    } else {
                        const body = { so_luong: Number(values.so_luong), don_vi: values.don_vi, gia };
                        const productId = v ? v.san_pham_id : Number(values.san_pham_id);
                        if (variants.all().some((x) => x.id !== v?.id && x.san_pham_id === productId && x.so_luong === body.so_luong && x.don_vi === body.don_vi))
                            throw Object.assign(new Error('Sản phẩm đã có biến thể cùng quy cách.'), { status: 409, data: { field: 'so_luong' } });
                        await BO.send(v ? `/api/quan-tri/bien-the/${v.id}` : '/api/quan-tri/bien-the', v ? body : { ...body, san_pham_id: productId }, v ? 'PUT' : 'POST');
                    }
                } catch (e) {
                    throw priceError(e);
                }
                toast('Đã lưu biến thể.');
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
        BO.app.innerHTML = `<p class="muted small">Đơn vị cân (chỉ xem): ${units.map((u) => esc(`${u.ten} (hệ số ${BO.num(u.he_so)})`)).join(', ')}</p><div id="variantArea"></div>`;
        BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm biến thể</button>';
        BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
        variants = BO.list($('#variantArea'), {
            heads: ['ID', 'SKU', 'Sản phẩm', 'Quy cách', 'Giá bán', 'Còn bán được', 'Trạng thái', 'Thao tác'],
            load: () => BO.get('/api/quan-tri/bien-the'),
            empty: 'Không có biến thể phù hợp.',
            filters: [
                { name: 'q', html: BO.search('q', 'Tìm theo tên sản phẩm hoặc SKU'), test: (v, q) => has(v.ten_san_pham, q) || has(v.sku, q) },
                { name: 'san_pham', html: BO.filter('san_pham', 'Mọi sản phẩm', products.map((p) => [p.id, p.ten])), test: (v, id) => String(v.san_pham_id) === id },
                { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', [['ban', 'Đang bán'], ['ngung', 'Đã ngừng']]), test: (v, s) => v.dang_ban === (s === 'ban') }
            ],
            row: (v) => `<tr><td class="muted">#${esc(v.id)}</td><td>${esc(v.sku)}</td><td>${esc(v.ten_san_pham)}</td><td>${esc(spec(v))}</td>
                <td>${v.gia == null ? '<span class="muted">Chưa đặt</span>' : money(v.gia)}</td><td>${BO.num(v.ton)}</td>
                <td>${v.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Đã ngừng', 'warning')}</td>
                <td class="cell-actions">${BO.button('edit', 'Sửa', v.id)}
                    ${BO.button('history', 'Lịch sử giá', v.id)}${BO.button('toggle', v.dang_ban ? 'Ngừng bán' : 'Mở lại', v.id)}</td></tr>`
        });
        BO.on(BO.app, {
            edit: (id) => edit(variants.find(id)),
            history: (id) => history(variants.find(id)),
            toggle: async (id) => {
                await BO.send(`/api/quan-tri/bien-the/${id}/trang-thai`, { dang_ban: !variants.find(id).dang_ban }, 'PATCH');
                variants.reload();
            }
        });
    }

    BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/don-vi-can')]),
        ([p, u]) => { products = p; units = u; start(); });
})();
