'use strict';
/*
 * Chi tiết tồn kho một sản phẩm (shop-owner và staff dùng chung), mở từ nút "Chi tiết" ở màn tồn kho: ?id=<mã sản phẩm>.
 * JS gọi GET /api/quan-tri/ton-kho/san-pham/{id}/chi-tiet (tổng kho, kg từng lô, bán theo quy cách, quy cách lấy từ lô nào)
 * và GET /api/quan-tri/lo (giá nhập, kg nhập, hạn dùng) rồi vẽ ba khối: tồn theo lô, quy cách bán, quy cách lấy từ lô nào.
 * Doanh thu, giá vốn, lãi chỉ có khi server trả (chủ shop); nhân viên chỉ thấy số lượng.
 */
(() => {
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

    // Demo: ngưỡng lãi tối thiểu chỉ lưu ở trình duyệt này, chưa ghi DB.
    const minKey = 'ff-lai-toi-thieu';
    let minPct = Number(localStorage.getItem(minKey) ?? 20);

    const load = () => Promise.all([BO.get(`/api/quan-tri/ton-kho/san-pham/${encodeURIComponent(id)}/chi-tiet`), BO.get('/api/quan-tri/lo')]);
    const draw = ([d, allLots]) => {
        const p = d.san_pham, money$ = (n) => (n == null ? '-' : money(n));
        const kgOf = new Map(d.lo.map((l) => [l.id, l]));
        const lots = allLots.filter((l) => String(l.product_id) === String(id)).sort((a, b) => a.han_dung.localeCompare(b.han_dung) || a.id - b.id);
        const sum = (f) => lots.reduce((n, l) => n + Number(f(l) ?? 0), 0);
        const held = sum((l) => kgOf.get(l.id)?.dang_giu_kg), onHand = sum((l) => kgOf.get(l.id)?.thuc_te_kg);
        const owner = d.bien_the.some((v) => v.lai !== undefined);
        const costOf = new Map(lots.map((l) => [l.id, l.gia_nhap_kg == null ? null : Number(l.gia_nhap_kg)]));
        // Giá vốn một gói lấy từ lô = giá nhập/kg của lô nhân kg mỗi gói; biên lãi so với giá bán hiện hành.
        const packCost = (v, loId) => (costOf.get(loId) == null ? null : costOf.get(loId) * Number(v.kg_moi_goi));
        const margin = (v, cost) => (cost == null || !(Number(v.gia_ban) > 0) ? null : ((Number(v.gia_ban) - cost) / Number(v.gia_ban)) * 100);
        const pct = (m) => (m == null ? '-' : `${BO.num(Math.round(m * 10) / 10)}%`);
        const marginCell = (m) => (m == null ? '-' : m < minPct ? `${BO.badge(pct(m), 'warning')}` : pct(m));
        // Giá vốn bình quân của số gói còn tồn, có trọng số theo số gói từng lô (chỉ để xem, sổ kho vẫn ghi giá thật từng lô).
        const avgCost = (v) => {
            const rows = d.lo_bien_the.filter((r) => r.variant_id === v.id && r.ton > 0 && packCost(v, r.lo_id) != null);
            const n = rows.reduce((s, r) => s + Number(r.ton), 0);
            return n ? rows.reduce((s, r) => s + Number(r.ton) * packCost(v, r.lo_id), 0) / n : null;
        };

        const lotRow = (l) => {
            const k = kgOf.get(l.id) ?? {}, hand = Number(k.thuc_te_kg ?? 0), giu = Number(k.dang_giu_kg ?? 0);
            const flag = l.bi_khoa ? BO.badge('Đã khóa', 'danger') : l.sap_het_han ? BO.badge('Sắp hết hạn', 'warning') : l.can_huy ? BO.badge('Cần hủy', 'danger') : '';
            return `<tr><td><a href="/${BO.owner ? 'shop-owner' : 'staff'}/lo?id=${esc(l.id)}">${esc(l.ma_lo)}</a></td><td>${BO.date(l.ngay_thu_hoach)}</td><td>${BO.date(l.han_dung)} ${flag}</td>
                ${BO.owner ? `<td>${l.gia_nhap_kg == null ? '-' : money(l.gia_nhap_kg)}</td>` : ''}<td>${weight(l.kg_dat)}</td><td>${weight(l.kg_da_ban)}</td><td>${weight(hand)}</td><td>${weight(giu)}</td><td>${weight(hand - giu)}</td></tr>`;
        };
        const variantRow = (v) => {
            const sold = Number(v.da_ban), rate = owner && Number(v.doanh_thu) > 0 ? `${BO.num(Math.round((Number(v.lai) / Number(v.doanh_thu)) * 1000) / 10)}%` : '-';
            return `<tr><td>${unit(v)} <span class="muted small">(${esc(v.sku)}${v.dang_ban ? '' : ', ngừng bán'})</span></td><td>${money$(v.gia_ban)}</td><td>${BO.num(sold)} gói</td>
                ${owner ? `<td>${money$(v.gia_von_goi)}</td><td>${money$(avgCost(v))}</td><td>${marginCell(margin(v, avgCost(v)))}</td><td>${money$(v.doanh_thu)}</td><td>${money$(v.gia_von)}</td><td class="${Number(v.lai) < 0 ? 'text-danger' : ''}">${money$(v.lai)}</td><td>${rate}</td>` : ''}</tr>`;
        };
        const sourceRows = d.bien_the.flatMap((v) => {
            const from = d.lo_bien_the.filter((r) => r.variant_id === v.id && (r.ton || r.dang_giu || r.da_ban));
            return from.map((r, i) => `<tr><td>${i === 0 ? `${unit(v)} <span class="muted small">(${esc(v.sku)})</span>` : ''}</td><td>${esc(r.ma_lo)}</td><td>${BO.date(r.han_dung)}</td>
                <td>${BO.num(r.da_ban)}</td><td>${BO.num(r.dang_giu)}</td><td>${BO.num(r.ton)}</td>${owner ? `<td>${money$(packCost(v, r.lo_id))}</td><td>${marginCell(margin(v, packCost(v, r.lo_id)))}</td>` : ''}</tr>`);
        });
        const totalProfit = d.bien_the.reduce((n, v) => n + Number(v.lai ?? 0), 0);

        BO.app.innerHTML = `<p><a href="${home}">&larr; Quay lại tồn kho</a></p>
            <div class="stat-grid">
                ${stat('Tổng kho (lô đạt)', weight(p.tong_kg), p.nguong_kg == null ? 'Chưa đặt ngưỡng cảnh báo' : `Ngưỡng cảnh báo ${weight(p.nguong_kg)}${p.ton_thap ? ' · ' + BO.badge('Tồn thấp', 'warning') : ''}`)}
                ${stat('Nhập ban đầu', weight(sum((l) => l.kg_dat)), `${lots.length} lô`)}
                ${stat('Đã bán', weight(sum((l) => l.kg_da_ban)), 'Hàng đã giao, tính theo kg')}
                ${stat('Còn bán được', weight(onHand - held), `Thực tế ${weight(onHand)} · Đang giữ ${weight(held)}`)}
            </div>
            <div class="card"><div class="card-header"><h3>Tồn theo lô</h3></div>
                ${table(['Lô', 'Ngày nhập', 'Hạn sử dụng', ...(BO.owner ? ['Giá nhập/kg'] : []), 'Nhập ban đầu', 'Đã bán', 'Thực tế', 'Đang giữ', 'Còn bán được'], lots.map(lotRow), 'Chưa có lô.')}</div>
            ${owner ? `<div class="callout info">Cảnh báo khi biên lãi dự kiến thấp hơn <input class="input cell-input" type="number" min="0" max="99" step="1" value="${minPct}" data-min-pct aria-label="Lãi tối thiểu (%)" style="width:72px"> %.
                Biên lãi dự kiến = (giá bán hiện hành − giá vốn gói của lô) / giá bán. Demo: ngưỡng chỉ lưu ở trình duyệt này.</div>` : ''}
            <div class="card"><div class="card-header"><h3>Quy cách bán</h3>${owner ? `<span class="muted small">Lãi gộp: ${money$(totalProfit)}</span>` : ''}</div>
                ${table(['Quy cách', 'Giá bán', 'Đã bán', ...(owner ? ['Giá vốn/gói đã bán', 'Giá vốn BQ tồn', 'Biên lãi dự kiến', 'Doanh thu', 'Giá vốn', 'Lãi', 'Biên lãi thực'] : [])], d.bien_the.map(variantRow), 'Sản phẩm chưa có quy cách.')}
                ${owner ? '<div class="card-body"><span class="muted small">Chỉ tính đơn đã giao. Chưa trừ hoàn tiền, không gồm dòng combo; số đối soát ở báo cáo doanh thu.</span></div>' : ''}</div>
            <div class="card"><div class="card-header"><h3>Quy cách lấy từ lô nào</h3></div>
                ${table(['Quy cách', 'Lô', 'Hạn sử dụng', 'Đã giao (gói)', 'Đang giữ (gói)', 'Tồn (gói)', ...(owner ? ['Giá vốn/gói', 'Biên lãi dự kiến'] : [])], sourceRows, 'Chưa đóng gói hay bán quy cách nào.')}</div>`;
        $('[data-min-pct]', BO.app)?.addEventListener('change', (ev) => {
            minPct = Math.max(0, Number(ev.target.value) || 0);
            localStorage.setItem(minKey, minPct);
            draw([d, allLots]);
        });
    };
    BO.view(BO.app, load, draw);
})();
