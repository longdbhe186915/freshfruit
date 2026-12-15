'use strict';
/*
 * Màn phiếu kho (chủ shop và staff dùng chung, chỉ đọc): GET /api/quan-tri/phieu-kho -> bảng; Chi tiết -> GET /phieu-kho/{id} -> hộp thoại chỉ đọc.
 */
(() => {
    const TYPES = {
        dong_goi: 'Đóng gói', nhap: 'Nhập', giu: 'Giữ hàng', nha: 'Nhả hàng', xuat: 'Xuất', huy: 'Hủy',
        hao_hut: 'Hao hụt', dieu_chinh: 'Điều chỉnh', khoa_lo: 'Khóa lô', hoan_ve: 'Hoàn kho'
    };
    const type = (t) => TYPES[t] || t;

    const table = BO.list(BO.app, {
        heads: ['Mã phiếu', 'Loại', 'Ngày lập', 'Người lập', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/phieu-kho'),
        empty: 'Không có phiếu phù hợp.',
        filters: [
            { name: 'loai', html: BO.filter('loai', 'Mọi loại phiếu', Object.entries(TYPES)), test: (p, v) => p.loai === v },
            { name: 'tu', html: '<input class="input cell-input" type="date" name="tu" aria-label="Từ ngày">', test: (p, v) => p.ngay.slice(0, 10) >= v },
            { name: 'den', html: '<input class="input cell-input" type="date" name="den" aria-label="Đến ngày">', test: (p, v) => p.ngay.slice(0, 10) <= v }
        ],
        row: (p) => `<tr><td>${esc(p.ma)}</td><td>${esc(type(p.loai))}</td><td>${BO.date(p.ngay)}</td><td>${esc(p.nguoi_lap)}</td>
            <td class="cell-actions">${BO.button('detail', 'Chi tiết', p.id)}</td></tr>`
    });

    function detail(id) {
        const m = BO.modal('Chi tiết phiếu', '<div></div>');
        BO.view($('.modal-body > div', m), () => BO.get(`/api/quan-tri/phieu-kho/${encodeURIComponent(id)}`), (p) => {
            $('.modal-body > div', m).innerHTML = `<p><strong>${esc(p.ma)}</strong>, ${esc(type(p.loai))}, ngày ${BO.date(p.ngay)}. Người lập: ${esc(p.nguoi_lap)}.</p>
                ${p.ma_don ? `<p>Đơn: ${esc(p.ma_don)}</p>` : ''}${p.ly_do ? `<p>Lý do: ${esc(p.ly_do)}</p>` : ''}
                <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Lô</th><th>Số lượng</th><th>Khối lượng</th></tr></thead><tbody>
                ${p.dong.map((d) => `<tr><td>${esc(d.sku)}</td><td>${esc(d.ma_lo)}</td><td>${d.so_luong == null ? '' : BO.num(d.so_luong)}</td><td>${d.khoi_luong_kg == null ? '' : BO.kg(d.khoi_luong_kg)}</td></tr>`).join('')}
                </tbody></table></div>`;
        });
    }

    BO.on(BO.app, { detail });
})();
