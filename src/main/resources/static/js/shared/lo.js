'use strict';
/*
 * Màn lô hàng (shop-owner và staff dùng chung). Có ?id= thì là chi tiết, không thì là danh sách.
 * Danh sách: GET /api/quan-tri/san-pham (cho ô lọc sản phẩm) rồi GET /api/quan-tri/lo -> mảng lô -> tìm theo mã lô/sản phẩm/nhà cung cấp, lọc sản phẩm, nguồn, trạng thái, khoảng hạn dùng, phân trang bằng BO.list.
 * Chi tiết: GET /lo/{id}; chủ shop PATCH giá nhập; GET /lo/{id}/tem?sku_id= để in tem QR.
 */
(() => {
    const base = BO.owner ? '/shop-owner/lo' : '/staff/lo';
    const id = BO.params().get('id');
    const source = (l) => l.nguon === 'thu_hoach' ? 'Thu hoạch' : 'Mua ngoài';
    const status = (l) => [
        l.dat ? BO.badge('Đạt', 'success') : BO.badge('Chưa đạt', 'info'),
        l.sap_het_han && BO.badge('Sắp hết hạn', 'warning'),
        l.can_huy && BO.badge('Cần hủy', 'danger'),
        l.bi_khoa && BO.badge('Đã khóa', 'danger')
    ].filter(Boolean).join(' ');

    const has = (text, v) => String(text ?? '').toLowerCase().includes(v.trim().toLowerCase());

    function listPage() {
        BO.view(BO.app, () => BO.get('/api/quan-tri/san-pham'), (products) => {
            const table = BO.list(BO.app, {
                heads: ['Mã lô', 'Sản phẩm', 'Nguồn', 'Nhà cung cấp', 'Hạn dùng', 'Kg đạt', 'Đã đóng', 'Trạng thái', 'Thao tác'],
                load: () => BO.get('/api/quan-tri/lo'),
                empty: 'Không có lô phù hợp.',
                filters: [
                    { name: 'q', html: BO.search('q', 'Tìm theo mã lô, sản phẩm hoặc nhà cung cấp'), test: (l, q) => has(l.ma_lo, q) || has(l.ten_san_pham, q) || has(l.ten_nguon, q) },
                    { name: 'san_pham', html: BO.filter('san_pham', 'Mọi sản phẩm', products.map((p) => [p.id, p.ten])), test: (l, id) => String(l.product_id) === id },
                    { name: 'nguon', html: BO.filter('nguon', 'Mọi nguồn', [['thu_hoach', 'Thu hoạch'], ['mua_ngoai', 'Mua ngoài']]), test: (l, v) => l.nguon === v },
                    { name: 'loc', html: BO.filter('loc', 'Mọi trạng thái', [['dat', 'Đã đạt'], ['sap_het_han', 'Sắp hết hạn'], ['can_huy', 'Cần hủy'], ['bi_khoa', 'Đã khóa']]), test: (l, v) => !!l[v] },
                    { name: 'han_tu', html: '<input class="input cell-input" type="date" name="han_tu" aria-label="Hạn dùng từ ngày">', test: (l, v) => l.han_dung >= v },
                    { name: 'han_den', html: '<input class="input cell-input" type="date" name="han_den" aria-label="Hạn dùng đến ngày">', test: (l, v) => l.han_dung <= v }
                ],
                row: (l) => `<tr><td>${esc(l.ma_lo)}</td><td>${esc(l.ten_san_pham)}</td><td>${source(l)}</td><td>${esc(l.ten_nguon)}</td><td>${BO.date(l.han_dung)}</td>
                    <td>${l.kg_dat == null ? '' : BO.kg(l.kg_dat)}</td><td>${BO.kg(l.kg_da_dong)}</td><td>${status(l)}</td>
                    <td class="cell-actions"><a class="btn btn-outline btn-sm" href="${base}?id=${esc(l.id)}">Chi tiết</a></td></tr>`
            });
            if (!BO.owner) return;
            BO.actions.innerHTML = '<button class="btn btn-danger" type="button">Khóa lô hết hạn ngay</button>';
            BO.actions.onclick = (e) => {
                if (!e.target.closest('button')) return;
                BO.confirm('Khóa lô hết hạn', 'Khóa mọi lô đã quá hạn ngay bây giờ? Tồn khả dụng của các lô này sẽ về 0.', 'Chạy khóa lô', async () => {
                    const result = await BO.send('/api/quan-tri/tac-vu/khoa-lo-het-han', {});
                    toast(`Đã khóa ${BO.num(result.so_lo_khoa)} lô.`);
                    table.reload();
                });
            };
        });
    }

    function detailPage() {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="${base}">Về danh sách</a>`;
        const url = `/api/quan-tri/lo/${encodeURIComponent(id)}`;
        const row = (label, value) => `<div class="summary-row"><span class="muted">${label}</span><span>${value}</span></div>`;
        const load = () => BO.view(BO.app, () => BO.get(url), draw);

        function draw(l) {
            const canPrice = BO.owner && l.nguon === 'thu_hoach';
            const price = canPrice
                ? `<form class="mt-16" novalidate>${BO.input('gia_nhap_kg', 'Giá nhập mỗi kg (đ)', { type: 'number', value: l.gia_nhap_kg ?? '', attrs: 'required min="1" step="1"' })}
                   <button class="btn btn-primary mt-16" type="submit">Lưu giá nhập</button></form>`
                : BO.owner ? row('Giá nhập mỗi kg (theo phiếu mua)', l.gia_nhap_kg == null ? '' : money(l.gia_nhap_kg)) : '';
            BO.app.innerHTML = `<div class="stack">
                <div class="card"><div class="card-header"><h3>${esc(l.ma_lo)}</h3><span>${status(l)}</span></div><div class="card-body"><div class="summary-list">
                    ${row('Sản phẩm', esc(l.ten_san_pham))}${row('Nguồn', `${source(l)}: ${esc(l.ten_nguon)}`)}
                    ${row('Ngày thu hoạch', BO.date(l.ngay_thu_hoach))}${row('Kg đạt', l.kg_dat == null ? 'Chưa kiểm' : BO.kg(l.kg_dat))}
                    ${row('Kg đã đóng', BO.kg(l.kg_da_dong))}${row('Hạn dùng', BO.date(l.han_dung))}</div>${price}</div></div>
                ${l.nguon !== 'thu_hoach' ? '' : `<div class="card"><div class="card-header"><h3>Tem QR</h3></div><div class="card-body">
                    ${l.sku?.length ? `<div class="toolbar"><select class="select" id="temSku" aria-label="SKU">${BO.options(l.sku.map((s) => [s.id, s.sku]), '', 'Chọn SKU')}</select></div><div id="tem"></div>`
                        : '<div class="empty-state">Chưa có SKU để in tem.</div>'}</div></div>`}
                <div class="card"><div class="card-header"><h3>Lịch sử khóa</h3></div>
                    ${l.lich_su_khoa?.length ? `<div class="table-wrap"><table class="data-table"><thead><tr><th>Thời điểm</th><th>Lý do</th></tr></thead><tbody>
                        ${l.lich_su_khoa.map((h) => `<tr><td>${BO.date(h.thoi_diem)}</td><td>${esc(h.ly_do)}</td></tr>`).join('')}</tbody></table></div>`
                        : '<div class="empty-state">Lô chưa từng bị khóa.</div>'}</div></div>`;

            const form = $('form', BO.app);
            if (form) form.onsubmit = async (e) => {
                e.preventDefault();
                const save = $('[type="submit"]', form);
                BO.clearErrors(form);
                if (save.disabled || !BO.validate(form)) return;
                save.disabled = true;
                try {
                    await BO.send(url, { gia_nhap_kg: Number(form.elements.gia_nhap_kg.value) }, 'PATCH');
                    toast('Đã lưu giá nhập.');
                    load();
                } catch (err) {
                    BO.serverError(form, err, save);
                    save.disabled = false;
                }
            };
            const sku = $('#temSku');
            if (sku) sku.onchange = () => {
                const host = $('#tem');
                if (!sku.value) { BO.clear(host, ''); return; }
                BO.view(host, () => BO.get(`${url}/tem?sku_id=${encodeURIComponent(sku.value)}`), (t) => {
                    const qr = t.qr_code && traceLabel(t.qr_code, 176);
                    const message = l.nguon === 'mua_ngoai' ? 'Chưa hỗ trợ truy xuất canh tác cho lô mua ngoài.'
                        : 'Chưa thể in tem. Kiểm tra hạn dùng, trạng thái nhận kho và việc bật truy xuất của Farm Owner.';
                    host.innerHTML = `<div class="sticker">${qr ? qr.svg : ''}
                        <div><strong>${esc(t.ten_san_pham)}</strong><div>SKU: ${esc(t.sku)}</div><div>Lô: ${esc(t.ma_lo)}</div><div>Hạn dùng: ${BO.date(t.han_dung)}</div></div></div>
                        <div class="toolbar mt-16">
                            ${qr ? `<a class="btn btn-outline" href="${esc(qr.url.href)}" target="_blank" rel="noopener">Xem trang khách</a>
                                <button class="btn btn-primary" type="button" id="print">In tem</button>
                                ${qr.local ? '<span class="text-danger">Mã dùng localhost. Hãy mở bằng địa chỉ điện thoại truy cập được trước khi in.</span>' : ''}`
                                : `<span role="status">${message}</span>`}
                        </div>`;
                    if ($('#print')) $('#print').onclick = () => window.print();
                });
            };
        }
        load();
    }

    if (id) detailPage(); else listPage();
})();
