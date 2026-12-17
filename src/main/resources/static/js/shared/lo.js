'use strict';
/*
 * Chi tiết một lô, mở từ màn tồn kho bằng ?id=. GET /lo/{id}; chủ shop PATCH giá nhập; GET /lo/{id}/tem?sku_id= để in tem QR.
 */
(() => {
    BO.on(BO.app, { stockQr });
    const listUrl = BO.owner ? '/shop-owner/ton-kho' : '/staff/ton-kho';
    const id = BO.params().get('id');
    const source = (l) => l.nguon === 'thu_hoach' ? 'Thu hoạch' : 'Mua ngoài';
    const status = (l) => [
        l.dat ? BO.badge('Đạt', 'success') : BO.badge('Chưa đạt', 'info'),
        l.sap_het_han && BO.badge('Sắp hết hạn', 'warning'),
        l.can_huy && BO.badge('Cần hủy', 'danger'),
        l.bi_khoa && BO.badge('Đã khóa', 'danger'),
        l.tam_dung && BO.badge('Tạm dừng bán', 'warning')
    ].filter(Boolean).join(' ');

    const canPause = (l) => BO.owner && l.dat && !l.bi_khoa;

    function detailPage() {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="${listUrl}">Về tồn kho</a>`;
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
                <div class="card"><div class="card-header">${l.anh_dai_dien ? `<img class="thumb-sm" src="${esc(l.anh_dai_dien)}" alt="${esc(l.ten_san_pham)}">` : ''}<h3>${esc(l.ma_lo)}</h3><span>${status(l)}</span></div><div class="card-body"><div class="summary-list">
                    ${row('Sản phẩm', esc(l.ten_san_pham))}${row('Nguồn', `${source(l)}: ${esc(l.ten_nguon)}`)}
                    ${row('Ngày thu hoạch', BO.date(l.ngay_thu_hoach))}${row('Kg đạt', l.kg_dat == null ? 'Chưa kiểm' : BO.kg(l.kg_dat))}
                    ${row('Kg đã đóng', BO.kg(l.kg_da_dong))}${row('Hạn dùng', BO.date(l.han_dung))}</div>${price}</div></div>
                ${canPause(l) ? `<div class="card"><div class="card-header"><h3>Bán lô này</h3></div><div class="card-body">
                    <p class="muted">${l.tam_dung ? 'Lô đang tạm dừng: đơn mới không lấy hàng từ lô này. Hạn dùng vẫn chạy, lô quá hạn vẫn bị khóa như thường.' : 'Tạm dừng để bán lô khác trước. Tồn kho và hạn dùng giữ nguyên, mở bán lại lúc nào cũng được.'}</p>
                    <button class="btn ${l.tam_dung ? 'btn-primary' : 'btn-outline'}" type="button" id="pause">${l.tam_dung ? 'Mở bán lại' : 'Tạm dừng bán'}</button></div></div>` : ''}
                ${l.nguon !== 'thu_hoach' ? '' : `<div class="card"><div class="card-header"><h3>Tem QR</h3></div><div class="card-body">
                    ${stockTrace(l)}
                    ${l.sku?.length ? `<div class="toolbar"><select class="select" id="temSku" aria-label="SKU">${BO.options(l.sku.map((s) => [s.id, s.sku]), '', 'Chọn SKU')}</select></div><div id="tem"></div>`
                        : '<div class="empty-state">Chưa có SKU để in tem theo quy cách đóng gói.</div>'}</div></div>`}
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
            const pause = $('#pause');
            if (pause) pause.onclick = async () => {
                pause.disabled = true;
                try {
                    await BO.send(`${url}/tam-dung`, { tam_dung: !l.tam_dung }, 'PATCH');
                    toast(l.tam_dung ? 'Đã mở bán lại lô.' : 'Đã tạm dừng bán lô.');
                    load();
                } catch (err) {
                    toast(err.message || 'Không đổi được trạng thái lô.');
                    pause.disabled = false;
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

    // Danh sách lô nằm trong màn tồn kho; vào /lo không kèm ?id= thì chuyển sang đó.
    if (id) detailPage(); else location.replace(listUrl);
})();
