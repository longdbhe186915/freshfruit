'use strict';
/*
 * Màn biến thể và giá: GET /api/quan-tri/bien-the (mọi biến thể, xếp mới nhất lên đầu) -> bảng có tìm theo tên/SKU và lọc trạng thái.
 * Thêm / sửa: POST hoặc PUT /bien-the (kèm giá cả biến thể = giá mỗi kg nhập ở form × kg của biến thể); giá vốn tối đa/kg: PUT /bien-the/{id}/gia-von-toi-da (bỏ trống = xóa); biến thể đã phát sinh chỉ đổi giá: POST /gia; ngừng bán: PATCH /bien-the/{id}/trang-thai -> tải lại bảng.
 * Lịch sử giá của một biến thể: GET /gia?san_pham_id= lọc theo SKU, hiện trong hộp thoại.
 */
(() => {
    let units = [], products = [], variants;

    const spec = (v) => `${BO.num(v.so_luong)} ${v.don_vi}`;
    const has = (text, v) => String(text).toLowerCase().includes(v.trim().toLowerCase());

    // Chủ shop nhập giá mỗi kg; DB vẫn lưu giá cả biến thể = giá mỗi kg × kg của biến thể (làm tròn đồng).
    const kgOf = (soLuong, donVi) => Number(soLuong) * unitFactor({ don_vi: donVi });
    const priceInput = (v) => BO.input('gia', 'Giá bán/kg (đ)', { type: 'number', value: v?.gia == null ? '' : round4(Number(v.gia) / kgOf(v.so_luong, v.don_vi)), attrs: 'required min="1" step="any"' });

    function edit(v) {
        // Biến thể đã phát sinh đơn không đổi được số lượng và đơn vị, chỉ đổi giá.
        const priceOnly = v?.co_phat_sinh;
        const f = BO.form(v ? `Sửa biến thể ${v.sku}` : 'Thêm biến thể',
            `<div class="form-grid">
             ${v ? '' : BO.select('san_pham_id', 'Sản phẩm', products.map((p) => [p.id, p.ten]), '', { attrs: 'required', cls: 'full' })}
             ${priceOnly ? '' : BO.input('so_luong', 'Tên biến thể', { type: 'number', value: v?.so_luong, attrs: 'required min="0.001" step="any"' })}
             ${priceOnly ? '' : BO.select('don_vi', 'Đơn vị cân', units.map((u) => [u.ma, u.ma]), v?.don_vi ?? 'kg', { attrs: 'required' })}
             ${BO.input('gia_von_toi_da', 'Giá vốn tối đa/kg (đ)', { type: 'number', value: v?.gia_von_toi_da ?? '', attrs: 'min="1" step="any"', hint: 'Bỏ trống là không giới hạn.' })}
             ${priceInput(v)}</div>`,
            // Lưu: POST …/bien-the | PUT …/bien-the/{id} | POST …/gia -> ProductVariantController
            //   -> ProductVariantService.create | update | setPrice. Gửi: so_luong, don_vi, gia. Xong: tải.
            // BE tự làm: tự sinh SKU, mới tạo ở trạng thái ngừng bán, đổi giá chỉ thêm dòng lịch sử giá.
            async (values) => {
                const kg = kgOf(values.so_luong ?? v.so_luong, values.don_vi ?? v.don_vi);
                const gia = Math.round(Number(values.gia) * kg);
                const productId = v ? v.san_pham_id : Number(values.san_pham_id);
                if (!priceOnly && variants.all().some((x) => x.id !== v?.id && x.san_pham_id === productId && x.so_luong === Number(values.so_luong) && x.don_vi === values.don_vi))
                    throw Object.assign(new Error('Sản phẩm đã có biến thể trùng số lượng và đơn vị.'), { status: 409, data: { field: 'so_luong' } });
                const ceiling = String(values.gia_von_toi_da ?? '').trim() === '' ? null : Number(values.gia_von_toi_da);
                if (ceiling != null && Number(values.gia) < ceiling)
                    throw Object.assign(new Error('Giá bán/kg thấp hơn giá vốn tối đa/kg.'), { status: 409, data: { field: 'gia' } });
                const ceilingChanged = ceiling !== (v?.gia_von_toi_da == null ? null : Number(v.gia_von_toi_da));
                const saveCeiling = (id) => BO.send(`/api/quan-tri/bien-the/${id}/gia-von-toi-da`, { gia_von_toi_da: ceiling }, 'PUT');
                // Sửa: đặt giá vốn tối đa trước để máy chủ kiểm giá bán theo giá trần mới. Thêm: có id rồi mới đặt được.
                if (v && ceilingChanged) await saveCeiling(v.id);
                if (priceOnly) {
                    await BO.send('/api/quan-tri/gia', { sku_id: v.id, gia });
                } else {
                    const body = { so_luong: Number(values.so_luong), don_vi: values.don_vi, gia };
                    const saved = await BO.send(v ? `/api/quan-tri/bien-the/${v.id}` : '/api/quan-tri/bien-the', v ? body : { ...body, san_pham_id: productId }, v ? 'PUT' : 'POST');
                    if (!v && ceiling != null) await saveCeiling(saved.id);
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

    const unitFactor = (v) => Number(units.find((u) => u.ma === v.don_vi)?.he_so ?? 1);
    const round4 = (n) => Math.round(n * 1e4) / 1e4;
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

    // "Còn bán được" lấy từ màn Tồn kho: tổng theo sản phẩm của (thực tế - đang giữ) từng lô, tính bằng kg. Các biến thể cùng sản phẩm dùng chung số này.
    const kgText = (kg) => (kg < 1 ? `${BO.num(kg * 1000)} g` : BO.kg(kg));
    async function loadVariants() {
        const [rows, lots, stock] = await Promise.all([BO.get('/api/quan-tri/bien-the'), BO.get('/api/quan-tri/lo'), BO.get('/api/quan-tri/ton-kho')]);
        const productOf = new Map(lots.map((l) => [l.id, l.product_id]));
        const sellable = new Map();
        lots.forEach((l) => sellable.set(l.product_id, (sellable.get(l.product_id) ?? 0) + Number(l.kg_con)));
        stock.forEach((s) => {
            const pid = productOf.get(s.lo_id);
            if (pid != null) sellable.set(pid, sellable.get(pid) + (Number(s.thuc_te) - Number(s.dang_giu)) * Number(s.kg_moi_goi));
        });
        rows.forEach((v) => { v.con_ban_kg = sellable.get(v.san_pham_id) ?? 0; });
        return rows.sort((x, y) => y.id - x.id); // biến thể mới nhất lên đầu
    }

    function start() {
        BO.app.innerHTML = `<p class="muted small">Đơn vị cân (chỉ xem): ${units.map((u) => esc(`${u.ma} (hệ số ${BO.num(u.he_so)})`)).join(', ')}</p><div id="variantArea"></div>`;
        BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm biến thể</button>';
        // Thêm biến thể: chỉ chạy ở JS, không gọi BE (mở form; API gọi ở nút Lưu).
        BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
        variants = BO.list($('#variantArea'), {
            heads: ['ID', 'SKU', 'Sản phẩm', 'Biến thể', 'Giá bán', 'Còn bán được (kg)', 'Trạng thái', 'Thao tác'],
            load: loadVariants,
            empty: 'Không có biến thể phù hợp.',
            filters: [
                { name: 'q', html: BO.search('q', 'Tìm theo tên sản phẩm hoặc SKU'), test: (v, q) => has(v.ten_san_pham, q) || has(v.sku, q) },
                { name: 'san_pham', html: BO.filter('san_pham', 'Mọi sản phẩm', products.map((p) => [p.id, p.ten])), test: (v, id) => String(v.san_pham_id) === id },
                { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', [['ban', 'Đang bán'], ['ngung', 'Đã ngừng']]), test: (v, s) => v.dang_ban === (s === 'ban') }
            ],
            row: (v) => `<tr><td class="muted">#${esc(v.id)}</td><td>${esc(v.sku)}</td><td>${esc(v.ten_san_pham)}</td><td>${esc(spec(v))}</td>
                <td>${v.gia == null ? '<span class="muted">Chưa đặt</span>' : `${money(v.gia)} <span class="muted small">(${money(Math.round(Number(v.gia) / kgOf(v.so_luong, v.don_vi)))}/kg)</span>`}</td><td>${kgText(Math.max(0, Math.round(v.con_ban_kg * 1000) / 1000))}</td>
                <td>${v.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Đã ngừng', 'warning')}</td>
                <td class="cell-actions">${BO.button('edit', 'Sửa', v.id)}
                    ${BO.button('history', 'Lịch sử giá', v.id)}${BO.button('toggle', v.dang_ban ? 'Ngừng bán' : 'Mở lại', v.id)}</td></tr>`
        });
        BO.on(BO.app, {
            // Sửa: chỉ chạy ở JS, không gọi BE (mở form có sẵn dữ liệu; API gọi ở nút Lưu).
            edit: (id) => edit(variants.find(id)),
            // Lịch sử giá: GET …/gia?san_pham_id= -> ProductVariantController.priceHistory
            //   -> ProductVariantService.priceHistory. Gửi: không có body. Xong: hộp thoại lịch sử giá.
            history: (id) => history(variants.find(id)),
            // Ngừng bán / Mở lại: PATCH …/bien-the/{id}/trang-thai -> ProductVariantController.setSelling
            //   -> ProductVariantService.setSelling. Gửi: dang_ban (đảo giá trị). Xong: tải lại bảng.
            // BE tự làm: tắt biến thể đang bán cuối cùng thì sản phẩm cũng ngừng bán.
            toggle: async (id) => {
                await BO.send(`/api/quan-tri/bien-the/${id}/trang-thai`, { dang_ban: !variants.find(id).dang_ban }, 'PATCH');
                variants.reload();
            }
        });
    }

    BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/don-vi-can')]),
        ([p, u]) => { products = p; units = u; start(); });
})();
