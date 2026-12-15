'use strict';
/*
 * Màn xuất kho: hàng đợi đơn đã duyệt (GET /api/quan-tri/hang-doi-xuat) -> mở đơn (?don=) -> phiếu nhặt
 * (GET /api/quan-tri/don-hang/{id}/phieu-nhat) -> quét mã QR từng lô -> POST /api/quan-tri/don-hang/{id}/xuat-kho {quet:[{lo_id, ma_qr}]}.
 * Server so từng mã với QR của lô, đúng hết mới ghi phiếu xuất, đổi đơn sang "đã xuất kho" và tạo vận đơn.
 */
(() => {
    const base = '/staff/xuat-kho';
    const orderId = BO.params().get('don');

    function queue() {
        BO.list(BO.app, {
            heads: ['Mã đơn', 'Khách hàng', 'Ngày giao', 'Số dòng', 'Thao tác'],
            load: () => BO.get('/api/quan-tri/hang-doi-xuat').then((rows) => rows.map((r) => ({ ...r, id: r.don_id }))),
            empty: 'Không có đơn nào chờ xuất.',
            row: (o) => `<tr><td>${esc(o.ma_don)}</td><td>${esc(o.khach)}</td><td>${BO.date(o.ngay_giao)}</td><td>${BO.num(o.so_dong)}</td>
                <td class="cell-actions"><a class="btn btn-outline btn-sm" href="${base}?don=${encodeURIComponent(o.id)}">Mở đơn</a></td></tr>`
        });
    }

    function pickPage() {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="${base}">Về hàng đợi</a>`;
        BO.view(BO.app, () => BO.get(`/api/quan-tri/don-hang/${encodeURIComponent(orderId)}/phieu-nhat`), (slip) => {
            BO.app.innerHTML = `<div class="card"><div class="card-header"><h3>Đơn ${esc(slip.ma_don)}</h3><span class="muted">Giao ngày ${BO.date(slip.ngay_giao)}</span></div>
                <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Sản phẩm</th><th>Lô</th><th>Hạn dùng</th><th>Số lượng</th><th>Quét QR của lô</th></tr></thead>
                <tbody>${slip.dong.map((d) => `<tr><td>${esc(d.sku)}</td><td>${esc(d.ten_san_pham)}</td><td>${esc(d.ma_lo)}</td><td>${BO.date(d.han_dung)}</td><td>${BO.num(d.so_luong)}</td>
                    <td><input class="input" data-lot="${esc(d.lo_id)}" autocomplete="off" placeholder="Quét mã rồi Enter" aria-label="Mã QR lô ${esc(d.ma_lo)}"></td></tr>`).join('')}</tbody></table></div>
                <div class="card-body"><div class="field" data-field="ma_qr"></div>
                <button class="btn btn-primary" type="button" data-act="finish">Hoàn tất xuất</button></div></div>`;
            // Enter ở ô quét chuyển sang ô kế tiếp, như máy quét mã vạch.
            $$('[data-lot]', BO.app).forEach((input, i, all) => input.addEventListener('keydown', (e) => {
                if (e.key !== 'Enter') return;
                e.preventDefault();
                (all[i + 1] || $('[data-act="finish"]', BO.app)).focus();
            }));
            BO.on(BO.app, {
                finish: async () => {
                    BO.clearErrors(BO.app);
                    function maLo(raw) {
                        try {
                            const url = new URL(raw);
                            if (url.origin === location.origin && /^\/truy-xuat\/[^/]+$/.test(url.pathname)) {
                                return decodeURIComponent(url.pathname.split('/').pop());
                            }
                        } catch { /* Mã lô thuần */ }
                        return raw;
                    }
                    const quet = $$('[data-lot]', BO.app).map((i) => ({ lo_id: Number(i.dataset.lot), ma_qr: maLo(i.value.trim()) }));
                    if (quet.some((q) => !q.ma_qr)) return BO.fieldError(BO.app, 'ma_qr', 'Hãy quét mã QR của mọi lô.');
                    try {
                        await BO.send(`/api/quan-tri/don-hang/${encodeURIComponent(orderId)}/xuat-kho`, { quet });
                        BO.app.innerHTML = `<div class="card"><div class="empty-state"><p>Đơn ${esc(slip.ma_don)} đã chuyển sang ${BO.badge('Đã xuất kho', 'success')}</p>
                            <a class="btn btn-primary" href="${base}">Về hàng đợi</a></div></div>`;
                    } catch (err) {
                        // Sai mã QR hoặc đơn đã đổi trạng thái: server nêu lý do.
                        BO.fieldError(BO.app, 'ma_qr', err.message);
                    }
                }
            });
        });
    }

    if (orderId) pickPage(); else queue();
})();
