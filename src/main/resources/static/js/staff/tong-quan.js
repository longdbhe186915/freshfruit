'use strict';
/*
 * Màn tổng quan kho: GET /api/quan-tri/ton-kho/tong-quan -> 3 thẻ số liệu, mỗi thẻ dẫn sang màn đã lọc.
 */
(() => {
    const card = (value, label, url) =>
        `<a class="card stat-card stat-link" href="${url}"><div><div class="value">${BO.num(value)}</div><div class="label">${label}</div></div></a>`;
    BO.view(BO.app, () => BO.get('/api/quan-tri/ton-kho/tong-quan'), (d) => {
        BO.app.innerHTML = `<div class="stat-grid">
            ${card(d.sku_ton_thap, 'Sản phẩm tồn thấp', '/staff/ton-kho?ton=thap')}
            ${card(d.lo_sap_het_han, 'Lô sắp hết hạn', '/staff/lo?loc=sap_het_han')}
            ${card(d.don_cho_xuat, 'Đơn chờ xuất', '/staff/xuat-kho')}</div>`;
    });
})();
