'use strict';
/*
 * Chi tiết tồn kho một sản phẩm (shop-owner và staff dùng chung), mở từ nút "Chi tiết" ở màn tồn kho: ?id=<mã sản phẩm>.
 * JS gọi GET /api/quan-tri/ton-kho/san-pham/{id}/chi-tiet (tổng kho, kg từng lô, bán theo biến thể)
 * và GET /api/quan-tri/lo (giá nhập, kg nhập, hạn dùng) rồi vẽ hai khối: tồn theo lô, biến thể bán.
 * Doanh thu, giá vốn, lãi chỉ có khi server trả (chủ shop); nhân viên chỉ thấy số lượng.
 */
(() => {
    BO.on(BO.app, { stockQr });
    const id = BO.params().get('id');
    const home = BO.owner ? '/shop-owner/ton-kho' : '/staff/ton-kho';
    const weight = (kg) => (Number(kg) < 1 ? `${BO.num(Number(kg) * 1000)} g` : BO.kg(kg));
    const unit = (v) => `${BO.num(v.so_luong)} ${esc(v.don_vi)}`;
    const stat = (label, value, sub = '') => `<div class="card stat-card"><div><div class="value">${value}</div><div class="label">${label}</div>${sub ? `<div class="report-stat-sub">${sub}</div>` : ''}</div></div>`;
    const table = (heads, rows, empty) => rows.length
        ? `<div class="table-wrap"><table class="data-table"><thead><tr>${heads.map((h) => `<th>${h}</th>`).join('')}</tr></thead><tbody>${rows.join('')}</tbody></table></div>`
        : `<div class="card-body"><span class="muted small">${empty}</span></div>`;

    if (!id) {
        BO.app.innerHTML = `<div class="callout danger" role="alert">Thiếu mã sản phẩm. <a href="${home}">Quay lại tồn kho</a></div>`;
        return;
    }

    const load = () => Promise.all([BO.get(`/api/quan-tri/ton-kho/san-pham/${encodeURIComponent(id)}/chi-tiet`), BO.get('/api/quan-tri/lo')]);
    const draw = ([d, allLots]) => {
        const p = d.san_pham, money$ = (n) => (n == null ? '-' : money(n));
        const kgOf = new Map(d.lo.map((l) => [l.id, l]));
        const lots = allLots.filter((l) => String(l.product_id) === String(id)).sort((a, b) => a.han_dung.localeCompare(b.han_dung) || a.id - b.id);
        const sum = (f) => lots.reduce((n, l) => n + Number(f(l) ?? 0), 0);
        const held = sum((l) => kgOf.get(l.id)?.dang_giu_kg), onHand = sum((l) => kgOf.get(l.id)?.thuc_te_kg);
        const owner = d.bien_the.some((v) => v.lai !== undefined);
        const lotRow = (l) => {
            const k = kgOf.get(l.id) ?? {}, hand = Number(k.thuc_te_kg ?? 0), giu = Number(k.dang_giu_kg ?? 0);
            const flag = l.bi_khoa ? BO.badge('Đã khóa', 'danger') : l.sap_het_han ? BO.badge('Sắp hết hạn', 'warning') : l.can_huy ? BO.badge('Cần hủy', 'danger') : '';
            return `<tr><td><a href="/${BO.owner ? 'shop-owner' : 'staff'}/lo?id=${esc(l.id)}">${esc(l.ma_lo)}</a>${stockTrace(l)}</td><td>${BO.date(l.ngay_thu_hoach)}</td><td>${BO.date(l.han_dung)} ${flag}</td>
                ${BO.owner ? `<td>${l.gia_nhap_kg == null ? '-' : money(l.gia_nhap_kg)}</td>` : ''}<td>${weight(l.kg_dat)}</td><td>${weight(l.kg_da_ban)}</td><td>${weight(hand)}</td><td>${weight(giu)}</td><td>${weight(hand - giu)}</td></tr>`;
        };
        const variantRow = (v) => {
            const sold = Number(v.da_ban);
            return `<tr><td>${unit(v)} <span class="muted small">(${esc(v.sku)}${v.dang_ban ? '' : ', ngừng bán'})</span></td><td>${money$(v.gia_ban)}</td><td>${BO.num(sold)}</td>
                ${owner ? `<td>${money$(v.gia_von_goi)}</td><td>${money$(v.doanh_thu)}</td><td>${money$(v.gia_von)}</td><td class="${Number(v.lai) < 0 ? 'text-danger' : ''}">${money$(v.lai)}</td>` : ''}</tr>`;
        };
        const totalProfit = d.bien_the.reduce((n, v) => n + Number(v.lai ?? 0), 0);

        BO.app.innerHTML = `<p><a href="${home}">&larr; Quay lại tồn kho</a></p>
            <div class="stat-grid">
                ${stat('Tổng kho (lô đạt)', weight(p.tong_kg), p.nguong_kg == null ? 'Chưa đặt ngưỡng cảnh báo' : `Ngưỡng cảnh báo ${weight(p.nguong_kg)}${p.ton_thap ? ' · ' + BO.badge('Tồn thấp', 'warning') : ''}`)}
                ${stat('Nhập ban đầu', weight(sum((l) => l.kg_dat)), `${lots.length} lô`)}
                ${stat('Đã bán', weight(sum((l) => l.kg_da_ban)), 'Hàng đã giao, tính theo kg')}
                ${stat('Còn bán được', weight(onHand - held), `Thực tế ${weight(onHand)} · Đang giữ ${weight(held)}`)}
            </div>
            <div class="card"><div class="card-header">${lots[0]?.anh_dai_dien ? `<img class="thumb-sm" src="${esc(lots[0].anh_dai_dien)}" alt="${esc(lots[0].ten_san_pham)}">` : ''}<h3>Tồn theo lô</h3></div>
                ${table(['Lô', 'Ngày nhập', 'Hạn sử dụng', ...(BO.owner ? ['Giá nhập/kg'] : []), 'Nhập ban đầu', 'Đã bán', 'Thực tế', 'Đang giữ', 'Còn bán được'], lots.map(lotRow), 'Chưa có lô.')}</div>
            <div class="card"><div class="card-header"><h3>Biến thể bán</h3>${owner ? `<span class="muted small">Lãi gộp: ${money$(totalProfit)}</span>` : ''}</div>
                ${table(['Biến thể', 'Giá bán', 'Đã bán', ...(owner ? ['Giá vốn/đơn vị', 'Doanh thu', 'Giá vốn', 'Lãi'] : [])], d.bien_the.map(variantRow), 'Sản phẩm chưa có biến thể.')}
                ${owner ? '<div class="card-body"><span class="muted small">Chỉ tính đơn đã giao. Chưa trừ hoàn tiền, không gồm dòng combo; số đối soát ở báo cáo doanh thu.</span></div>' : ''}</div>`;
    };
    BO.view(BO.app, load, draw);
})();
