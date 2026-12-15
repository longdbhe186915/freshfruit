'use strict';
/*
 * Màn xuất kho: hàng đợi đơn đã duyệt (GET /api/quan-tri/hang-doi-xuat) -> mở đơn (?don=) -> phiếu nhặt
 * (GET /api/quan-tri/don-hang/{id}/phieu-nhat) -> xác nhận xuất -> POST /api/quan-tri/don-hang/{id}/xuat-kho {}.
 * Server lấy lô và số lượng đã giữ trong DB để ghi phiếu xuất, đổi đơn sang "đã xuất kho" và tạo vận đơn.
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
                <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Sản phẩm</th><th>Lô</th><th>Hạn dùng</th><th>Số lượng</th></tr></thead>
                <tbody>${slip.dong.map((d) => `<tr><td>${esc(d.sku)}</td><td>${esc(d.ten_san_pham)}</td><td>${esc(d.ma_lo)}</td><td>${BO.date(d.han_dung)}</td><td>${BO.num(d.so_luong)}</td></tr>`).join('')}</tbody></table></div>
                <div class="card-body"><div class="field" data-field="xuat_kho"></div>
                <button class="btn btn-primary" type="button" data-act="finish">Hoàn tất xuất</button></div></div>`;
            BO.on(BO.app, {
                finish: async () => {
                    BO.clearErrors(BO.app);
                    try {
                        await BO.send(`/api/quan-tri/don-hang/${encodeURIComponent(orderId)}/xuat-kho`, {});
                        BO.app.innerHTML = `<div class="card"><div class="empty-state"><p>Đơn ${esc(slip.ma_don)} đã chuyển sang ${BO.badge('Đã xuất kho', 'success')}</p>
                            <a class="btn btn-primary" href="${base}">Về hàng đợi</a></div></div>`;
                    } catch (err) {
                        // Đơn đã đổi trạng thái hoặc không còn hàng giữ: server nêu lý do.
                        BO.fieldError(BO.app, 'xuat_kho', err.message);
                    }
                }
            });
        });
    }

    if (orderId) pickPage(); else queue();
})();
