'use strict';

/* =====================================================================
   FreshFruit - bo-warehouse.js
   Luồng 7-14 (Staff, một phần Shop Owner): phiếu mua, lô, đóng gói, tồn kho,
   xuất kho, hủy / điều chỉnh, hàng hoàn, tra cứu phiếu kho.
   ===================================================================== */

const boProdName = (id) => bo.product(id).name;
const boOrderTotalQty = (o) => o.lines.reduce((n, l) => n + l.qty, 0);
const boLotLink = (l, role) => `<a href="${boLink('lo-chi-tiet', 'id=' + l.id)}">${l.code}</a>`;
const boBackLink = (page, text) => `<a class="btn btn-outline" href="${boLink(page)}">${text}</a>`;

/* ---------------- Luồng 7: danh sách phiếu mua ---------------- */
boPages['bo-phieu-mua'] = () => {
    // API: GET /api/phieu-mua
    $('#boActions').innerHTML = `<a class="btn btn-primary" href="${boLink('phieu-mua-lap')}">Lập phiếu mua</a>`;
    $('#boApp').innerHTML = `
        <div class="toolbar">
            <select class="select" id="sup" aria-label="Lọc nhà cung cấp">${boOpt(bo.db.suppliers.map((s) => [s.id, s.name + (s.active ? '' : ' (đã ngừng)')]), '', 'Mọi nhà cung cấp')}</select>
            <label class="small muted" for="from">Từ ngày</label><input class="input" style="width:auto" type="date" id="from">
            <label class="small muted" for="to">Đến ngày</label><input class="input" style="width:auto" type="date" id="to">
            <span class="spacer"></span><span class="muted small" id="count"></span>
        </div>${boTableHtml('pos', ['Mã phiếu', 'Ngày', 'Nhà cung cấp', 'Số dòng', 'Khối lượng nhập', 'Tiền hàng', 'Kiểm chất lượng', 'Thao tác'])}`;
    boTable({
        id: 'pos', cols: 8, count: '#count', unit: 'phiếu', size: 6, empty: 'Chưa có phiếu mua phù hợp.',
        emptyHtml: `<a class="btn btn-primary mt-16" href="${boLink('phieu-mua-lap')}">Lập phiếu mua</a>`,
        filters: [['#sup', 'ncc'], ['#from', 'tu'], ['#to', 'den']],
        rows: () => bo.db.purchases.filter((p) => (!boVal('#sup') || p.supplierId === Number(boVal('#sup'))) && (!boVal('#from') || p.date >= boVal('#from')) && (!boVal('#to') || p.date <= boVal('#to'))),
        row: (p) => {
            const done = p.lines.filter((l) => l.qc).length;
            return `<tr><td><strong>${p.code}</strong></td><td>${boDate(p.date)}</td><td>${esc(bo.supplier(p.supplierId).name)}</td><td>${p.lines.length}</td>
                <td>${boKg(p.lines.reduce((n, l) => n + l.weightKg, 0))}</td><td>${money(p.lines.reduce((n, l) => n + l.weightKg * l.unitPrice, 0))}</td>
                <td>${boBadge(done === p.lines.length ? ['Đã kiểm đủ', 'success'] : ['Chờ kiểm ' + (p.lines.length - done) + ' dòng', 'warning'])}</td>
                <td><a class="btn btn-outline btn-sm" href="${boLink('phieu-mua-chi-tiet', 'id=' + p.id)}">Xem</a></td></tr>`;
        }
    });
};

/* ---------------- Luồng 7: lập phiếu mua ---------------- */
boPages['bo-phieu-mua-lap'] = () => {
    // API: POST /api/phieu-mua
    $('#boActions').innerHTML = boBackLink('phieu-mua', 'Về danh sách phiếu');
    const blank = () => ({ productId: '', weightKg: '', unitPrice: '', harvestDate: '', expiry: '', supplierLot: '' });
    let lines = [blank()];
    $('#boApp').innerHTML = `<form id="poForm" novalidate class="stack">
        <div class="card"><div class="card-body"><div class="form-grid">
            ${boField('supplierId', 'Nhà cung cấp', `<select class="select" id="f-supplierId">${boOpt(bo.db.suppliers.filter((s) => s.active).map((s) => [s.id, s.name]), '', 'Chọn nhà cung cấp')}</select>`, 'Nhà cung cấp đã ngừng hợp tác không có trong danh sách.')}
        </div></div></div>
        <div class="card"><div class="card-header"><h3>Dòng hàng</h3><button class="btn btn-outline btn-sm" type="button" data-act="addLine">Thêm dòng</button></div>
            <div class="table-wrap"><table class="data-table"><thead><tr><th>Sản phẩm</th><th>Khối lượng (kg)</th><th>Đơn giá (đ/kg)</th><th>Ngày thu hoạch</th><th>Hạn dùng</th><th>Mã lô của nhà cung cấp</th><th></th></tr></thead><tbody id="lines"></tbody></table></div>
            <div class="card-body small muted">Mỗi dòng tự sinh một lô mua ngoài (mã MN, có QR). Lô ở trạng thái Chờ kiểm cho tới khi kiểm chất lượng.</div></div>
        <div class="cell-actions"><a class="btn btn-outline" href="${boLink('phieu-mua')}">Hủy</a><button class="btn btn-primary" type="submit">Lưu phiếu mua</button></div></form>`;
    const sync = () => $$('#lines tr').forEach((tr, i) => $$('[data-k]', tr).forEach((el) => { lines[i][el.dataset.k] = el.value; }));
    const draw = () => {
        $('#lines').innerHTML = lines.map((l, i) => `<tr>
            <td data-field="l${i}-product"><select class="select" data-k="productId" aria-label="Sản phẩm dòng ${i + 1}">${boOpt(bo.db.products.map((p) => [p.id, p.name]), l.productId, 'Chọn sản phẩm')}</select></td>
            <td data-field="l${i}-weight"><input class="input cell-input" data-k="weightKg" type="number" min="0" step="0.1" value="${esc(l.weightKg)}" aria-label="Khối lượng dòng ${i + 1}"></td>
            <td data-field="l${i}-price"><input class="input cell-input" data-k="unitPrice" type="number" min="0" step="500" value="${esc(l.unitPrice)}" aria-label="Đơn giá dòng ${i + 1}"></td>
            <td data-field="l${i}-harvest"><input class="input" data-k="harvestDate" type="date" max="${bo.today()}" value="${l.harvestDate}" aria-label="Ngày thu hoạch dòng ${i + 1}"></td>
            <td data-field="l${i}-expiry"><input class="input" data-k="expiry" type="date" value="${l.expiry}" aria-label="Hạn dùng dòng ${i + 1}"></td>
            <td><input class="input cell-input" data-k="supplierLot" value="${esc(l.supplierLot)}" aria-label="Mã lô nhà cung cấp dòng ${i + 1}"></td>
            <td><button class="btn btn-ghost btn-sm text-danger" type="button" data-act="rm" data-id="${i}" ${lines.length === 1 ? 'disabled' : ''}>Bỏ dòng</button></td></tr>`).join('');
    };
    draw();
    boOn($('#boApp'), {
        addLine: () => { sync(); lines.push(blank()); draw(); },
        rm: (i) => { sync(); lines.splice(Number(i), 1); draw(); }
    });
    $('#poForm').addEventListener('submit', (e) => {
        e.preventDefault(); boClear(e.target); sync();
        try {
            const po = bo.purchaseCreate({ supplierId: Number($('#f-supplierId').value), lines: lines.map((l) => ({
                productId: l.productId, weightKg: Number(l.weightKg), unitPrice: Number(l.unitPrice), harvestDate: l.harvestDate, expiry: l.expiry, supplierLot: l.supplierLot })) });
            boFlash(`Đã lưu phiếu ${po.code}`);
            location.href = boLink('phieu-mua-chi-tiet', `id=${po.id}&moi=1`);
        } catch (err) { boFail(e.target, err, e.target.querySelector('[type=submit]')); }
    });
};

/* ---------------- Luồng 7: chi tiết phiếu mua + kiểm chất lượng ---------------- */
boPages['bo-phieu-mua-chi-tiet'] = () => {
    // API: GET /api/phieu-mua/{id} · PATCH /api/phieu-mua/dong/{id}
    const po = bo.db.purchases.find((p) => p.id === Number(boQuery().get('id')));
    $('#boActions').innerHTML = boBackLink('phieu-mua', 'Về danh sách phiếu');
    if (!po) { $('#boApp').innerHTML = '<div class="card"><div class="empty-state"><p>Không tìm thấy phiếu mua.</p></div></div>'; return; }
    const isNew = boQuery().get('moi') === '1';
    const draw = () => {
        const sup = bo.supplier(po.supplierId);
        $('#boApp').innerHTML = `<div class="stack">
            ${isNew ? `<div class="callout">Đã lưu phiếu ${po.code} và sinh ${po.lines.length} lô: ${po.lines.map((l) => `<a href="${boLink('lo-chi-tiet', 'id=' + l.lotId)}">${bo.lot(l.lotId).code}</a>`).join(', ')}. Các lô đang ở trạng thái Chờ kiểm, hãy kiểm chất lượng từng dòng bên dưới.</div>` : ''}
            <div class="card"><div class="card-body"><div class="summary-list">
                <div class="summary-row"><span>Mã phiếu</span><strong>${po.code}</strong></div>
                <div class="summary-row"><span>Ngày lập</span><span>${boDate(po.date)}</span></div>
                <div class="summary-row"><span>Nhà cung cấp</span><span>${esc(sup.name)} ${sup.active ? '' : boBadge(['Đã ngừng', ''])}</span></div>
                <div class="summary-row"><span>Người lập</span><span>${esc(po.by)}</span></div>
                <div class="summary-row total"><span>Tiền hàng</span><span>${money(po.lines.reduce((n, l) => n + l.weightKg * l.unitPrice, 0))}</span></div></div></div></div>
            <div class="card"><div class="card-header"><h3>Dòng hàng và kiểm chất lượng</h3></div><div class="table-wrap"><table class="data-table"><thead><tr>
                <th>Sản phẩm</th><th>Khối lượng nhập</th><th>Đơn giá</th><th>Thu hoạch</th><th>Hạn dùng</th><th>Mã lô NCC</th><th>Lô sinh ra</th><th>Chất lượng</th><th>Thao tác</th></tr></thead><tbody>
                ${po.lines.map((l) => { const lot = bo.lot(l.lotId); return `<tr><td>${esc(boProdName(l.productId))}</td><td>${boKg(l.weightKg)}</td><td>${money(l.unitPrice)}/kg</td>
                    <td>${boDate(l.harvestDate)}</td><td>${boDate(l.expiry)}</td><td>${esc(l.supplierLot) || '<span class="muted">Không có</span>'}</td>
                    <td>${boLotLink(lot)} ${boBadge(bo.lotState(lot))}</td>
                    <td>${l.qc ? `Đạt ${boKg(l.passKg)}<br>Không đạt ${boKg(l.failKg)}${l.reason ? `<div class="small muted">${esc(l.reason)}</div>` : ''}` : '<span class="muted">Chưa kiểm</span>'}</td>
                    <td>${l.qc ? '' : `<button class="btn btn-primary btn-sm" type="button" data-act="qc" data-id="${l.id}">Kiểm chất lượng</button>`}</td></tr>`; }).join('')}</tbody></table></div></div></div>`;
    };
    draw();
    boOn($('#boApp'), { qc: (lid) => {
        const line = po.lines.find((l) => l.id === Number(lid));
        const m = boModal('qcModal', `Kiểm chất lượng ${boProdName(line.productId)}`, `
            <p class="muted">Khối lượng nhập: <strong>${boKg(line.weightKg)}</strong>. Đạt + không đạt không vượt khối lượng nhập.</p>
            <div class="form-grid mt-16">
                ${boField('pass', 'Khối lượng đạt (kg)', '<input class="input" id="f-pass" type="number" min="0" step="0.1" value="0">')}
                ${boField('fail', 'Khối lượng không đạt (kg)', '<input class="input" id="f-fail" type="number" min="0" step="0.1" value="0">')}
                ${boField('reason', 'Lý do không đạt', '<textarea class="textarea" id="f-reason"></textarea>', 'Bắt buộc khi có khối lượng không đạt.', 'full')}</div>`,
            `${boCancelBtn}<button class="btn btn-primary" type="button" data-save>Lưu kết quả kiểm</button>`);
        m.querySelector('[data-save]').addEventListener('click', (e) => {
            boClear(m);
            try { bo.qc(line.id, Number($('#f-pass', m).value), Number($('#f-fail', m).value), $('#f-reason', m).value); m.classList.remove('open'); toast('Đã ghi kết quả kiểm chất lượng'); draw(); }
            catch (err) { boFail(m, err, e.target); }
        });
    } });
};

/* ---------------- Luồng 8: danh sách lô ---------------- */
const boLotBadges = (l) => boBadge(bo.lotState(l)) + (bo.lotNearExpiry(l) ? ' ' + boBadge(['Sắp hết hạn', 'warning']) : '');
boPages['bo-lo'] = () => {
    // API: GET /api/lo
    $('#boApp').innerHTML = `
        <div class="toolbar">
            <div class="search"><input class="input" id="q" type="search" placeholder="Tìm mã lô hoặc sản phẩm..." aria-label="Tìm lô"></div>
            <select class="select" id="src" aria-label="Lọc nguồn"><option value="">Mọi nguồn</option><option value="harvest">Thu hoạch</option><option value="external">Mua ngoài</option></select>
            <select class="select" id="tt" aria-label="Lọc tình trạng"><option value="">Mọi tình trạng</option><option value="dat">Đã đạt</option><option value="cho">Chờ kiểm</option>
                <option value="sap-het-han">Sắp hết hạn</option><option value="can-huy">Cần hủy</option><option value="khoa">Đã khóa</option></select>
            <span class="spacer"></span><span class="muted small" id="count"></span></div>${boTableHtml('lots', ['Mã lô', 'Sản phẩm', 'Nguồn', 'Thu hoạch', 'Hạn dùng', 'Khối lượng đạt', 'Đã đóng', 'Còn đóng được', 'Trạng thái', ''])}`;
    const tests = { dat: (l) => l.passKg > 0 && !l.locked, cho: (l) => l.passKg === null, 'sap-het-han': bo.lotNearExpiry, 'can-huy': bo.lotNeedsDisposal, khoa: (l) => l.locked };
    boTable({
        id: 'lots', cols: 10, count: '#count', unit: 'lô', size: 7, empty: 'Không có lô phù hợp bộ lọc.', filters: [['#q', 'q'], ['#src', 'nguon'], ['#tt', 'tt']],
        rows: () => bo.db.lots.filter((l) => (!boVal('#q') || boNorm(l.code + boProdName(l.productId)).includes(boNorm(boVal('#q')))) && (!boVal('#src') || l.source === boVal('#src')) && (!boVal('#tt') || tests[boVal('#tt')](l))).sort((a, b) => b.id - a.id),
        row: (l) => { const d = bo.daysLeft(l); return `<tr><td><strong>${l.code}</strong></td><td>${esc(boProdName(l.productId))}</td>
            <td>${l.source === 'harvest' ? 'Thu hoạch' : 'Mua ngoài'}${l.supplierId ? `<div class="small muted">${esc(bo.supplier(l.supplierId).name)}</div>` : ''}</td>
            <td>${boDate(l.harvestDate)}</td><td>${boDate(l.expiry)}<div class="small ${d < 0 ? 'text-danger' : 'muted'}">${d < 0 ? 'Quá hạn ' + -d + ' ngày' : 'Còn ' + d + ' ngày'}</div></td>
            <td>${l.passKg === null ? '<span class="muted">Chờ kiểm</span>' : boKg(l.passKg)}</td><td>${boKg(l.packedKg)}</td><td>${l.passKg ? boKg(bo.rawLeft(l)) : '-'}</td>
            <td>${boLotBadges(l)}</td><td><a class="btn btn-outline btn-sm" href="${boLink('lo-chi-tiet', 'id=' + l.id)}">Chi tiết</a></td></tr>`; }
    });
};

/* ---------------- Luồng 8, 16: chi tiết lô ---------------- */
boPages['bo-lo-chi-tiet'] = () => {
    // API: GET /api/lo/{id} · PATCH /api/lo/{id} · GET /api/lo/{id}/tem?sku_id={skuId}
    const lot = bo.lot(boQuery().get('id'));
    $('#boActions').innerHTML = boBackLink('lo', 'Về danh sách lô');
    if (!lot) { $('#boApp').innerHTML = '<div class="card"><div class="empty-state"><p>Không tìm thấy lô.</p></div></div>'; return; }
    const owner = boRole() === 'owner';
    const draw = () => {
        const po = lot.source === 'external' ? bo.db.purchases.find((p) => p.lines.some((l) => l.lotId === lot.id)) : null;
        const history = bo.lotLockHistory(lot);
        const skuRows = bo.variantsOf(lot.productId).map((v) => ({ v, onHand: bo.stockRow(v.id, lot.id)?.onHand ?? 0 }));
        const cost = !owner ? '' : lot.source === 'external'
            ? `<div class="summary-row"><span>Giá nhập</span><span>${money(lot.costPerKg)}/kg <span class="muted small">(lấy từ phiếu mua ${po?.code}, không sửa được)</span></span></div>`
            : `<div class="summary-row"><span>Giá nhập mỗi kg</span><span>${lot.costPerKg === null ? '<span class="text-danger">Chưa nhập</span>' : money(lot.costPerKg) + '/kg'}</span></div>`;
        $('#boApp').innerHTML = `<div class="stack">
            ${lot.locked ? `<div class="callout danger">Lô đã khóa lúc ${boDateTime(lot.lockedAt)}. Lý do: ${esc(lot.lockReason)}. Tồn khả dụng của lô là 0.</div>` : ''}
            ${!lot.locked && bo.daysLeft(lot) < 0 ? `<div class="callout warning">Lô đã quá hạn dùng nhưng chưa bị khóa. Hệ thống sẽ khóa khi tác vụ khóa lô chạy${owner ? `, hoặc <a href="${boLink('khoa-lo')}">chạy ngay</a>` : ''}.</div>` : ''}
            <div class="card"><div class="card-header"><h3>Lô ${lot.code}</h3>${boLotBadges(lot)}</div><div class="card-body"><div class="summary-list">
                <div class="summary-row"><span>Sản phẩm</span><span>${esc(boProdName(lot.productId))}</span></div>
                <div class="summary-row"><span>Nguồn</span><span>${lot.source === 'harvest' ? 'Vườn nhà (thu hoạch)' : `Nhà cung cấp ${esc(bo.supplier(lot.supplierId).name)}${po ? ` - phiếu ${boRole() === 'staff' ? `<a href="${boLink('phieu-mua-chi-tiet', 'id=' + po.id)}">${po.code}</a>` : po.code}` : ''}`}</span></div>
                <div class="summary-row"><span>Ngày thu hoạch</span><span>${boDate(lot.harvestDate)}</span></div>
                <div class="summary-row"><span>Hạn dùng</span><span>${boDate(lot.expiry)}</span></div>
                <div class="summary-row"><span>Khối lượng nhập</span><span>${boKg(lot.receivedKg)}</span></div>
                <div class="summary-row"><span>Khối lượng đạt</span><span>${lot.passKg === null ? 'Chờ kiểm' : boKg(lot.passKg)}</span></div>
                <div class="summary-row"><span>Khối lượng đã đóng</span><span>${boKg(lot.packedKg)}</span></div>
                <div class="summary-row"><span>Hao hụt / đã hủy</span><span>${boKg(lot.wasteKg)} / ${boKg(lot.disposedKg)}</span></div>
                <div class="summary-row"><span>Còn đóng được</span><strong>${boKg(bo.rawLeft(lot))}</strong></div>${cost}</div>
                ${owner && lot.source === 'harvest' ? `<form id="costForm" class="mt-24" novalidate>${boField('cost', 'Nhập giá nhập mỗi kg (đ)', `<div style="display:flex;gap:10px"><input class="input" style="max-width:220px" id="f-cost" type="number" min="1" step="500" value="${lot.costPerKg ?? ''}"><button class="btn btn-primary" type="submit">Lưu giá nhập</button></div>`, 'Chỉ lô thu hoạch mới nhập tay. Giá này dùng cho giá sàn và báo cáo lợi nhuận.')}</form>` : ''}</div></div>
            <div class="card"><div class="card-header"><h3>Tem QR theo SKU</h3></div><div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Tồn của lô</th><th>Thao tác</th></tr></thead><tbody>
                ${skuRows.map(({ v, onHand }) => `<tr><td><strong>${v.sku}</strong></td><td>${onHand}</td><td><a class="btn btn-outline btn-sm" href="${boLink('tem', `lo=${lot.id}&sku=${v.id}`)}">Xem và in tem</a></td></tr>`).join('') || '<tr><td colspan="3" class="empty-state">Sản phẩm chưa có biến thể.</td></tr>'}</tbody></table></div></div>
            <div class="card"><div class="card-header"><h3>Lịch sử khóa lô</h3></div><div class="table-wrap"><table class="data-table"><thead><tr><th>Phiếu</th><th>Thời điểm</th><th>Lý do</th><th>Người thực hiện</th></tr></thead><tbody>
                ${history.map((d) => `<tr><td>${d.code}</td><td>${boDateTime(d.at)}</td><td>${esc(d.note)}</td><td>${esc(d.by)}</td></tr>`).join('') || '<tr><td colspan="4" class="empty-state">Lô chưa từng bị khóa.</td></tr>'}</tbody></table></div></div></div>`;
        $('#costForm')?.addEventListener('submit', (e) => {
            e.preventDefault(); boClear(e.target);
            try { bo.lotCostSet(lot.id, $('#f-cost').value); toast('Đã lưu giá nhập của lô ' + lot.code); draw(); } catch (err) { boFail(e.target, err, e.target.querySelector('[type=submit]')); }
        });
    };
    draw();
};

/* ---------------- Luồng 8, 9: tem QR (xem và in, không lưu) ---------------- */
boPages['bo-tem'] = () => {
    const lot = bo.lot(boQuery().get('lo')), v = bo.variant(boQuery().get('sku'));
    if (!lot || !v || v.productId !== lot.productId) { $('#boApp').innerHTML = '<div class="card"><div class="empty-state"><p>Không tìm thấy lô hoặc SKU để in tem.</p></div></div>'; return; }
    $('#boActions').innerHTML = `<div class="cell-actions no-print">${boBackLink('lo-chi-tiet?id=' + lot.id, 'Về lô')}<button class="btn btn-primary" type="button" id="printBtn">In tem</button></div>`;
    $('#boApp').innerHTML = `<div class="sticker">${boQr(`${lot.code}|${v.sku}`)}<div><h2>${v.sku}</h2><div>${esc(boProdName(lot.productId))} ${v.qty} ${v.unit}</div>
        <div class="mt-16">Lô <strong>${lot.code}</strong></div><div class="small">Thu hoạch ${boDate(lot.harvestDate)}</div><div class="small">Hạn dùng ${boDate(lot.expiry)}</div>
        <div class="small muted mt-16">Mã trong QR: ${lot.code}|${v.sku}</div></div></div>
        <p class="muted small mt-16 no-print">Tem chỉ để xem và in, hệ thống không lưu số tem hay lý do in lại. QR trên màn hình là hình minh họa.</p>`;
    $('#printBtn').addEventListener('click', () => window.print());
};

/* ---------------- Luồng 9: đóng gói và hao hụt ---------------- */
boPages['bo-dong-goi'] = () => {
    // API: POST /api/phieu-kho (loại đóng gói, hao hụt)
    const state = { tab: boQuery().get('tab') || 'dong-goi' };
    const lotOptions = (ok) => bo.db.lots.map((l) => {
        const [st] = bo.lotState(l);
        const label = `${l.code} - ${boProdName(l.productId)} - ${ok(l) ? 'còn ' + boKg(bo.rawLeft(l)) : (bo.rawLeft(l) <= 0 && l.passKg > 0 ? 'hết nguyên liệu' : st)}`;
        return [l.id, label, !ok(l)];
    });
    const draw = () => {
        $('#boApp').innerHTML = `<div class="tabs" role="tablist"><button type="button" class="${state.tab === 'dong-goi' ? 'active' : ''}" data-act="tab" data-id="dong-goi">Phiếu đóng gói</button>
            <button type="button" class="${state.tab === 'hao-hut' ? 'active' : ''}" data-act="tab" data-id="hao-hut">Phiếu hao hụt</button></div><div id="result"></div>
            <div class="card"><form class="card-body" id="form" novalidate>${state.tab === 'dong-goi' ? packForm() : wasteForm()}</form></div>`;
        if (state.tab === 'dong-goi') bindPack(); else bindWaste();
    };
    const packForm = () => `<div class="form-grid">
        ${boField('lotId', 'Lô đã đạt', `<select class="select" id="f-lotId">${boOpt(lotOptions(bo.lotPackable), '', 'Chọn lô')}</select>`, 'Lô Chờ kiểm, đã khóa hoặc quá hạn hiển thị nhưng không chọn được.')}
        <div class="field"><span class="small muted">Kg nguyên liệu còn đóng được</span><strong id="left">Chọn lô để xem</strong></div>
        ${boField('variantId', 'SKU', '<select class="select" id="f-variantId" disabled><option value="">Chọn lô trước</option></select>')}
        ${boField('qty', 'Số lượng (gói)', '<input class="input" id="f-qty" type="number" min="1" step="1">', '<span id="use">Nhập số lượng để xem khối lượng sẽ dùng.</span>')}
        </div><div class="mt-24"><button class="btn btn-primary" type="submit">Lưu phiếu đóng gói</button></div>`;
    const wasteForm = () => `<div class="form-grid">
        ${boField('lotId', 'Lô', `<select class="select" id="f-lotId">${boOpt(lotOptions((l) => !l.locked && l.passKg > 0 && bo.rawLeft(l) > 0), '', 'Chọn lô')}</select>`)}
        <div class="field"><span class="small muted">Kg nguyên liệu còn</span><strong id="left">Chọn lô để xem</strong></div>
        ${boField('kg', 'Khối lượng hao hụt (kg)', '<input class="input" id="f-kg" type="number" min="0" step="0.1">', 'Hàng dập hoặc dư lẻ không đóng gói được.')}
        ${boField('reason', 'Lý do', '<textarea class="textarea" id="f-reason"></textarea>', '', 'full')}
        </div><div class="mt-24"><button class="btn btn-primary" type="submit">Lưu phiếu hao hụt</button></div>`;
    const showLeft = () => { const l = bo.lot($('#f-lotId').value); $('#left').textContent = l ? boKg(bo.rawLeft(l)) : 'Chọn lô để xem'; return l; };
    const result = (html) => { $('#result').innerHTML = `<div class="callout">${html}</div>`; };

    function bindPack() {
        const lotSel = $('#f-lotId'), skuSel = $('#f-variantId'), qty = $('#f-qty');
        const preview = () => {
            const l = bo.lot(lotSel.value), v = bo.variant(skuSel.value);
            $('#use').textContent = l && v && Number(qty.value) > 0 ? `Sẽ dùng ${boKg(Number(qty.value) * bo.weight(v))}, tối đa ${Math.floor(bo.rawLeft(l) / bo.weight(v) + 1e-9)} gói.` : 'Nhập số lượng để xem khối lượng sẽ dùng.';
        };
        lotSel.addEventListener('change', () => {
            const l = showLeft();
            skuSel.disabled = !l;
            skuSel.innerHTML = l ? boOpt(bo.variantsOf(l.productId).filter((v) => v.active).map((v) => [v.id, `${v.sku} (${v.qty} ${v.unit})`]), '', 'Chọn SKU') : '<option value="">Chọn lô trước</option>';
            preview();
        });
        skuSel.addEventListener('change', preview); qty.addEventListener('input', preview);
        $('#form').addEventListener('submit', (e) => {
            e.preventDefault(); boClear(e.target);
            try {
                const lotId = Number(lotSel.value), variantId = Number(skuSel.value), n = Number(qty.value);
                const d = bo.pack(lotId, variantId, n);
                const l = bo.lot(lotId), v = bo.variant(variantId);
                toast('Đã lưu phiếu đóng gói ' + d.code);
                draw();
                result(`Đã lập phiếu <strong>${d.code}</strong>: tồn ${v.sku} của lô ${l.code} tăng ${n}, nguyên liệu khả dụng của lô còn ${boKg(bo.rawLeft(l))}.
                    <a href="${boLink('tem', `lo=${l.id}&sku=${v.id}`)}">Mở tem QR để in</a>`);
            } catch (err) { boFail(e.target, err, e.target.querySelector('[type=submit]')); }
        });
    }
    function bindWaste() {
        $('#f-lotId').addEventListener('change', showLeft);
        $('#form').addEventListener('submit', (e) => {
            e.preventDefault(); boClear(e.target);
            try { const d = bo.waste(Number($('#f-lotId').value), $('#f-kg').value, $('#f-reason').value); toast('Đã lưu phiếu hao hụt ' + d.code); draw(); result(`Đã lập phiếu <strong>${d.code}</strong>.`); }
            catch (err) { boFail(e.target, err, e.target.querySelector('[type=submit]')); }
        });
    }
    boOn($('#boApp'), { tab: (t) => { state.tab = t; const u = new URL(location.href); u.searchParams.set('tab', t); history.replaceState(null, '', u); draw(); } });
    draw();
};

/* ---------------- Luồng 10: tổng quan và bảng tồn ---------------- */
boPages['bo-ton-kho'] = () => {
    // API: GET /api/ton-kho/tong-quan · GET /api/ton-kho
    const low = bo.lowSkus(), near = bo.db.lots.filter(bo.lotNearExpiry), waiting = bo.db.orders.filter((o) => o.status === 'confirmed');
    const card = (href, n, label) => `<a class="card stat-card" href="${href}"><div><div class="value">${n}</div><div class="label">${label}</div></div></a>`;
    const skus = [...new Set(bo.db.stock.map((s) => s.variantId))].map((id) => bo.variant(id));
    $('#boApp').innerHTML = `<div class="stat-grid">
        ${card(boLink('ton-kho', 'muc=thap'), low.length, `SKU tồn thấp (khả dụng dưới ${BO_LOW_STOCK})`)}
        ${card(boLink('lo', 'tt=sap-het-han'), near.length, `Lô sắp hết hạn (còn ${BO_NEAR_EXPIRY} ngày trở xuống)`)}
        ${card(boLink('xuat-kho'), waiting.length, 'Đơn chờ xuất kho')}</div>
        <div class="toolbar">
            <select class="select" id="sku" aria-label="Lọc SKU">${boOpt(skus.map((v) => [v.id, v.sku]), '', 'Mọi SKU')}</select>
            <select class="select" id="lot" aria-label="Lọc lô">${boOpt(bo.db.lots.map((l) => [l.id, l.code]), '', 'Mọi lô')}</select>
            <select class="select" id="muc" aria-label="Lọc mức tồn"><option value="">Mọi mức tồn</option><option value="thap">Chỉ SKU tồn thấp</option></select>
            <span class="spacer"></span><span class="muted small" id="count"></span></div>
        ${boTableHtml('stock', ['SKU', 'Lô', 'Hạn dùng', 'Tồn thực tế', 'Đang giữ', 'Tồn khả dụng'])}
        <p class="small muted mt-16">Tồn khả dụng = tồn thực tế - đang giữ. Chỉ có một kho logic, không theo dõi vị trí kệ.</p>`;
    boTable({
        id: 'stock', cols: 6, count: '#count', unit: 'dòng tồn', size: 8, empty: 'Không có dòng tồn phù hợp.', filters: [['#sku', 'sku'], ['#lot', 'lo'], ['#muc', 'muc']],
        rows: () => bo.stockRows().filter((r) => (!boVal('#sku') || r.variantId === Number(boVal('#sku'))) && (!boVal('#lot') || r.lotId === Number(boVal('#lot'))) && (boVal('#muc') !== 'thap' || low.some((v) => v.id === r.variantId))),
        row: (r) => `<tr><td><strong>${r.variant.sku}</strong></td><td>${boLotLink(r.lot)} ${r.lot.locked ? boBadge(['Đã khóa', 'danger']) : ''}</td><td>${boDate(r.lot.expiry)}</td>
            <td>${r.onHand}</td><td>${r.reserved}</td><td><strong class="${r.available === 0 ? 'text-danger' : ''}">${r.available}</strong></td></tr>`
    });
};

/* ---------------- Luồng 11: hàng đợi xuất ---------------- */
boPages['bo-xuat-kho'] = () => {
    // API: GET /api/hang-doi-xuat
    $('#boApp').innerHTML = `<div class="toolbar">
        <select class="select" id="tt" aria-label="Lọc trạng thái đơn"><option value="cho">Chờ xuất</option><option value="xuat">Đã xuất kho</option><option value="huy">Đã hủy</option><option value="tat-ca">Tất cả</option></select>
        <span class="spacer"></span><span class="muted small" id="count"></span></div>${boTableHtml('queue', ['Đơn', 'Khách', 'Ngày giao', 'Số dòng', 'Tổng số gói', 'Trạng thái', 'Thao tác'])}`;
    const map = { cho: 'confirmed', xuat: 'shipped_out', huy: 'cancelled' };
    boTable({
        id: 'queue', cols: 7, count: '#count', unit: 'đơn', empty: 'Không có đơn nào trong mục này.', filters: [['#tt', 'tt']],
        rows: () => bo.db.orders.filter((o) => boVal('#tt') === 'tat-ca' || o.status === map[boVal('#tt') || 'cho']).sort((a, b) => a.deliveryDate.localeCompare(b.deliveryDate) || a.code.localeCompare(b.code)),
        row: (o) => `<tr><td><strong>${o.code}</strong></td><td>${esc(o.customer)}</td><td>${boDate(o.deliveryDate)}</td><td>${o.lines.length}</td><td>${boOrderTotalQty(o)}</td><td>${statusBadge(o.status)}</td>
            <td>${o.status === 'cancelled' ? '<span class="small muted">Hàng giữ đã nhả</span>' : `<a class="btn ${o.status === 'confirmed' ? 'btn-primary' : 'btn-outline'} btn-sm" href="${boLink('xuat-kho-chi-tiet', 'code=' + o.code)}">${o.status === 'confirmed' ? 'Lấy hàng' : 'Xem'}</a>`}</td></tr>`
    });
};

/* ---------------- Luồng 11: lấy hàng, quét QR, đổi lô, hoàn tất ---------------- */
boPages['bo-xuat-kho-chi-tiet'] = () => {
    // API: GET /api/hang-doi-xuat · GET /api/ton-kho (lô thay thế) · PATCH /api/phieu-nhat/{id} (hoàn tất xuất)
    const o = bo.order(boQuery().get('code'));
    $('#boActions').innerHTML = boBackLink('xuat-kho', 'Về hàng đợi');
    if (!o) { $('#boApp').innerHTML = '<div class="card"><div class="empty-state"><p>Không tìm thấy đơn.</p></div></div>'; return; }
    let doneDoc = null;
    const draw = () => {
        const open = o.status === 'confirmed', all = o.lines.every((l) => l.scanned);
        $('#boApp').innerHTML = `<div class="stack">
            ${o.status === 'cancelled' ? '<div class="callout warning">Đơn đã hủy, hàng giữ đã tự nhả về tồn khả dụng. Không có thao tác nào ở màn này.</div>' : ''}
            ${doneDoc ? `<div class="callout">Đã lập phiếu xuất <strong>${doneDoc.code}</strong>, trừ tồn và chuyển đơn sang Đã xuất kho.</div>` : ''}
            <div class="card"><div class="card-body"><div class="summary-list">
                <div class="summary-row"><span>Đơn</span><strong>${o.code}</strong></div><div class="summary-row"><span>Khách</span><span>${esc(o.customer)}</span></div>
                <div class="summary-row"><span>Ngày giao</span><span>${boDate(o.deliveryDate)}</span></div><div class="summary-row"><span>Trạng thái</span>${statusBadge(o.status)}</div></div></div></div>
            <div class="card"><div class="card-header"><h3>Hàng cần lấy</h3><span class="muted small">Hàng đã giữ theo lô có hạn dùng sớm nhất. Quét tem theo dạng mã lô|SKU.</span></div>
            <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Lô</th><th>Số lượng</th><th>Đối chiếu QR</th><th>Thao tác</th></tr></thead><tbody>
            ${o.lines.map((ln) => { const v = bo.variant(ln.variantId), lot = bo.lot(ln.lotId); return `<tr><td><strong>${v.sku}</strong><div class="small muted">${esc(boProdName(v.productId))}</div></td>
                <td>${lot.code}${lot.locked ? ' ' + boBadge(['Đã khóa', 'danger']) : ''}<div class="small muted">HSD ${boDate(lot.expiry)}</div>${ln.changeReason ? `<div class="small muted">Đã đổi lô: ${esc(ln.changeReason)}</div>` : ''}</td><td>${ln.qty}</td>
                <td data-field="scan${ln.id}">${ln.scanned ? boBadge(['Đã khớp', 'success']) : open ? `<div style="display:flex;gap:6px"><input class="input" id="f-scan${ln.id}" placeholder="${lot.code}|${v.sku}" aria-label="Mã QR dòng ${v.sku}"><button class="btn btn-outline btn-sm" type="button" data-act="scan" data-id="${ln.id}">Đối chiếu</button></div>` : '<span class="muted">-</span>'}</td>
                <td>${open && !ln.scanned ? `<button class="btn btn-ghost btn-sm" type="button" data-act="swap" data-id="${ln.id}">Đổi lô</button>` : ''}</td></tr>`; }).join('')}</tbody></table></div>
            ${open ? `<div class="card-body"><button class="btn btn-primary" type="button" data-act="done" ${all ? '' : 'disabled'}>Hoàn tất xuất</button><span class="small muted"> ${all ? 'Mọi dòng đã đối chiếu.' : 'Nút bật khi mọi dòng đã đối chiếu QR.'}</span></div>` : ''}</div></div>`;
    };
    draw();
    boOn($('#boApp'), {
        scan: (id, btn) => {
            const tr = btn.closest('tr');
            try { bo.scan(o.code, Number(id), $('#f-scan' + id).value); toast('Đã khớp tem'); draw(); }
            catch (e) { boFail(tr, e, btn); }
        },
        done: (_, btn) => {
            try { doneDoc = bo.issueComplete(o.code); toast('Đã hoàn tất xuất ' + o.code); draw(); } catch (e) { boFail(document, e, btn); }
        },
        swap: (id) => {
            const ln = o.lines.find((l) => l.id === Number(id)), alts = bo.altLots(o.code, ln.id);
            const m = boModal('swapModal', `Đổi lô cho ${bo.variant(ln.variantId).sku}`, alts.length ? `
                ${boField('newLot', 'Lô thay thế', `<select class="select" id="f-newLot">${boOpt(alts.map((r) => [r.lotId, `${r.lot.code} - HSD ${boDate(r.lot.expiry)} - khả dụng ${r.available}`]), '', 'Chọn lô')}</select>`, 'Chỉ hiện lô còn đủ tồn, chưa khóa và còn hạn.')}
                <div class="mt-16"></div>${boField('reason', 'Lý do đổi lô', '<textarea class="textarea" id="f-reason"></textarea>')}`
                : '<p>Không có lô nào khác còn đủ tồn và còn hạn cho dòng này.</p>',
                `${boCancelBtn}<button class="btn btn-primary" type="button" data-save ${alts.length ? '' : 'disabled'}>Đổi lô</button>`, true);
            m.querySelector('[data-save]').addEventListener('click', (e) => {
                boClear(m);
                try { bo.changeLot(o.code, ln.id, $('#f-newLot', m).value, $('#f-reason', m).value); m.classList.remove('open'); toast('Đã đổi lô, hãy quét lại tem'); draw(); }
                catch (err) { boFail(m, err, e.target); }
            });
        }
    });
};

/* ---------------- Luồng 12: hủy hàng ---------------- */
boPages['bo-huy-hang'] = () => {
    // API: POST /api/phieu-kho (loại hủy)
    $('#boActions').innerHTML = '<button class="btn btn-primary" type="button" data-act="new">Lập phiếu hủy</button>';
    $('#boApp').innerHTML = `<div class="callout">Danh sách dưới đây là lô hết hạn hoặc đã khóa mà vẫn còn hàng. Hàng hư của lô khác: bấm Lập phiếu hủy rồi chọn lô. Không đính kèm ảnh.</div>
        <div class="toolbar"><div class="search"><input class="input" id="q" type="search" placeholder="Tìm mã lô hoặc sản phẩm..." aria-label="Tìm lô cần hủy"></div><span class="spacer"></span><span class="muted small" id="count"></span></div>
        ${boTableHtml('dis', ['Lô', 'Sản phẩm', 'Hạn dùng', 'Tình trạng', 'Tồn đã đóng gói', 'Nguyên liệu còn', 'Thao tác'])}`;
    const table = boTable({
        id: 'dis', cols: 7, count: '#count', unit: 'lô', size: 6, empty: 'Không có lô nào cần hủy.', filters: [['#q', 'q']],
        rows: () => bo.db.lots.filter((l) => bo.lotNeedsDisposal(l) && (!boVal('#q') || boNorm(l.code + boProdName(l.productId)).includes(boNorm(boVal('#q'))))),
        row: (l) => `<tr><td><strong>${l.code}</strong></td><td>${esc(boProdName(l.productId))}</td><td>${boDate(l.expiry)}</td><td>${boBadge(bo.lotState(l))}</td>
            <td>${bo.db.stock.filter((s) => s.lotId === l.id && s.onHand > 0).map((s) => `${bo.variant(s.variantId).sku}: ${s.onHand}`).join('<br>') || '-'}</td><td>${boKg(bo.rawLeft(l))}</td>
            <td><button class="btn btn-danger btn-sm" type="button" data-act="new" data-id="${l.id}">Lập phiếu hủy</button></td></tr>`
    });
    const form = (lotId) => {
        const m = boModal('disModal', 'Lập phiếu hủy', `
            ${boField('lotId', 'Lô', `<select class="select" id="f-lotId">${boOpt(bo.db.lots.filter(bo.lotHasStock).map((l) => [l.id, `${l.code} - ${boProdName(l.productId)}`]), lotId, 'Chọn lô')}</select>`)}
            <div class="mt-16"></div>${boField('mode', 'Hủy theo', '<select class="select" id="f-mode"><option value="sku">Số lượng gói của một SKU</option><option value="kg">Kg nguyên liệu</option></select>')}
            <div id="bySku" class="mt-16">${boField('variantId', 'SKU', '<select class="select" id="f-variantId"></select>')}<div class="mt-16"></div>${boField('qty', 'Số lượng', '<input class="input" id="f-qty" type="number" min="1" step="1">', '<span id="maxSku"></span>')}</div>
            <div id="byKg" class="mt-16" style="display:none">${boField('kg', 'Khối lượng (kg)', '<input class="input" id="f-kg" type="number" min="0" step="0.1">', '<span id="maxKg"></span>')}</div>
            <div class="mt-16"></div>${boField('reason', 'Lý do (hết hạn, hư...)', '<textarea class="textarea" id="f-reason"></textarea>')}`,
            `${boCancelBtn}<button class="btn btn-danger" type="button" data-save>Lưu phiếu hủy</button>`);
        const lotSel = $('#f-lotId', m), mode = $('#f-mode', m);
        const sync = () => {
            const l = bo.lot(lotSel.value);
            $('#bySku', m).style.display = mode.value === 'sku' ? '' : 'none';
            $('#byKg', m).style.display = mode.value === 'kg' ? '' : 'none';
            const rows = l ? bo.db.stock.filter((s) => s.lotId === l.id && s.onHand > 0) : [];
            $('#f-variantId', m).innerHTML = boOpt(rows.map((s) => [s.variantId, `${bo.variant(s.variantId).sku} (tồn ${s.onHand})`]), '', rows.length ? 'Chọn SKU' : 'Lô không có tồn đóng gói');
            $('#maxKg', m).textContent = l ? `Lô còn ${boKg(bo.rawLeft(l))} nguyên liệu.` : '';
        };
        lotSel.addEventListener('change', sync); mode.addEventListener('change', sync); sync();
        m.querySelector('[data-save]').addEventListener('click', (e) => {
            boClear(m);
            try {
                const d = bo.dispose(Number(lotSel.value), { mode: mode.value, variantId: $('#f-variantId', m).value, qty: $('#f-qty', m).value, kg: $('#f-kg', m).value, reason: $('#f-reason', m).value });
                m.classList.remove('open'); toast('Đã lập phiếu hủy ' + d.code + ', tồn đã giảm'); table.refresh();
            } catch (err) { boFail(m, err, e.target); }
        });
    };
    const handlers = { new: (id) => form(id ? Number(id) : '') };
    boOn($('#boApp'), handlers); boOn($('#boActions'), handlers);
};

/* ---------------- Luồng 12: điều chỉnh tồn ---------------- */
boPages['bo-dieu-chinh-ton'] = () => {
    // API: POST /api/phieu-kho (loại điều chỉnh tồn)
    $('#boApp').innerHTML = `<div class="stack"><div class="card"><div class="card-header"><h3>Phiếu điều chỉnh</h3></div><form class="card-body" id="adjForm" novalidate><div class="form-grid">
        ${boField('variantId', 'SKU', `<select class="select" id="f-variantId">${boOpt(bo.db.variants.map((v) => [v.id, bo.variantLabel(v)]), '', 'Chọn SKU')}</select>`)}
        ${boField('lotId', 'Lô', '<select class="select" id="f-lotId" disabled><option value="">Chọn SKU trước</option></select>')}
        <div class="field"><span class="small muted">Tồn hệ thống</span><strong id="sys">Chọn SKU và lô</strong></div>
        ${boField('counted', 'Số thực đếm', '<input class="input" id="f-counted" type="number" min="0" step="1">', '<span id="diff">Chênh lệch sẽ hiện sau khi nhập số đếm.</span>')}
        ${boField('reason', 'Lý do', '<textarea class="textarea" id="f-reason"></textarea>', 'Phiếu đã lập không sửa được; sai thì lập phiếu điều chỉnh khác.', 'full')}
        </div><div class="mt-24"><button class="btn btn-primary" type="submit">Lưu phiếu điều chỉnh</button></div></form></div>
        <div><div class="toolbar"><h3 style="margin:0">Phiếu điều chỉnh gần đây</h3><span class="spacer"></span><span class="muted small" id="count"></span></div>${boTableHtml('adjs', ['Phiếu', 'Thời điểm', 'SKU', 'Lô', 'Chênh lệch', 'Người lập', 'Ghi chú'])}</div></div>`;
    const table = boTable({
        id: 'adjs', cols: 7, count: '#count', unit: 'phiếu', size: 5, empty: 'Chưa có phiếu điều chỉnh nào.',
        rows: () => bo.db.docs.filter((d) => d.type === 'adjust'),
        row: (d) => `<tr><td><strong>${d.code}</strong></td><td>${boDateTime(d.at)}</td><td>${d.lines[0].item}</td><td>${d.lines[0].lotCode}</td><td>${d.lines[0].qty > 0 ? '+' : ''}${d.lines[0].qty}</td><td>${esc(d.by)}</td><td>${esc(d.note)}</td></tr>`
    });
    const vSel = $('#f-variantId'), lSel = $('#f-lotId'), cnt = $('#f-counted');
    const sys = () => bo.stockRow(Number(vSel.value), Number(lSel.value))?.onHand ?? (lSel.value ? 0 : null);
    const info = () => {
        const s = sys();
        $('#sys').textContent = s === null ? 'Chọn SKU và lô' : s;
        const diff = cnt.value === '' || s === null ? null : Number(cnt.value) - s;
        $('#diff').textContent = diff === null ? 'Chênh lệch sẽ hiện sau khi nhập số đếm.' : `Chênh lệch: ${diff > 0 ? '+' : ''}${diff} (${diff > 0 ? 'thừa' : diff < 0 ? 'thiếu' : 'không lệch'})`;
    };
    vSel.addEventListener('change', () => {
        const v = bo.variant(vSel.value);
        lSel.disabled = !v;
        lSel.innerHTML = v ? boOpt(bo.db.lots.filter((l) => l.productId === v.productId).map((l) => [l.id, `${l.code} (HSD ${boDate(l.expiry)})`]), '', 'Chọn lô') : '<option value="">Chọn SKU trước</option>';
        info();
    });
    lSel.addEventListener('change', info); cnt.addEventListener('input', info);
    $('#adjForm').addEventListener('submit', (e) => {
        e.preventDefault(); boClear(e.target);
        try {
            const d = bo.adjust(Number(vSel.value), Number(lSel.value), cnt.value, $('#f-reason').value);
            toast(`Đã lập phiếu ${d.code}, chênh lệch ${d.lines[0].qty > 0 ? '+' : ''}${d.lines[0].qty}`); cnt.value = ''; $('#f-reason').value = ''; info(); table.refresh();
        } catch (err) { boFail(e.target, err, e.target.querySelector('[type=submit]')); }
    });
};

/* ---------------- Luồng 13: hàng hoàn về kho ---------------- */
boPages['bo-hoan-ve'] = () => {
    // API: POST /api/phieu-kho/hoan-ve
    const docs = bo.issueDocs();
    $('#boApp').innerHTML = `<div class="stack"><div id="result"></div><div class="card"><div class="card-body">
        ${boField('docId', 'Phiếu xuất (đơn đã xuất)', `<select class="select" id="f-docId">${boOpt(docs.map((d) => [d.id, `${d.code} - đơn ${d.orderCode} - ${boDate(d.at)}`]), '', 'Chọn phiếu xuất')}</select>`, 'Chỉ nhận lại hàng đã xuất, không vượt lượng đã xuất.')}</div></div>
        <div class="card" id="linesCard" style="display:none"><div class="card-header"><h3>Hàng nhận lại</h3></div><div class="table-wrap"><table class="data-table"><thead><tr>
            <th>SKU</th><th>Lô</th><th>Đã xuất</th><th>Đã hoàn trước</th><th>Thực nhận</th><th>Chất lượng</th></tr></thead><tbody id="retLines"></tbody></table></div>
            <div class="card-body"><button class="btn btn-primary" type="button" data-act="confirm">Xác nhận hoàn kho</button><p class="small muted mt-16">Hàng đạt nhập lại tồn đúng lô và SKU. Hàng không đạt không nhập lại tồn.</p></div></div></div>`;
    const sel = $('#f-docId');
    const draw = () => {
        const d = bo.doc(sel.value);
        $('#linesCard').style.display = d ? '' : 'none';
        if (!d) return;
        $('#retLines').innerHTML = d.lines.map((l, i) => { const room = l.qty - l.returned; return `<tr><td><strong>${l.item}</strong></td><td>${l.lotCode}</td><td>${l.qty}</td><td>${l.returned}</td>
            <td data-field="recv${i}"><input class="input cell-input" id="recv-${i}" type="number" min="0" step="1" value="0" ${room ? '' : 'disabled'} aria-label="Thực nhận ${l.item}"><small class="muted">Tối đa ${room}</small></td>
            <td><select class="select" id="good-${i}" ${room ? '' : 'disabled'} aria-label="Chất lượng ${l.item}"><option value="1">Đạt</option><option value="0">Không đạt</option></select></td></tr>`; }).join('');
    };
    sel.addEventListener('change', () => { $('#result').innerHTML = ''; draw(); });
    boOn($('#boApp'), { confirm: (_, btn) => {
        const d = bo.doc(sel.value);
        try {
            const r = bo.returnIn(d.id, d.lines.map((_, i) => ({ idx: i, received: Number($('#recv-' + i).value) || 0, good: $('#good-' + i).value === '1' })));
            toast('Đã xác nhận hoàn kho');
            draw();
            $('#result').innerHTML = `<div class="callout">${r.doc ? `Đã lập phiếu hoàn kho <strong>${r.doc.code}</strong>: ${r.good} gói đạt nhập lại tồn.` : 'Không có hàng đạt để nhập lại tồn.'}${r.bad ? ` ${r.bad} gói không đạt, không nhập lại tồn.` : ''}</div>`;
        } catch (e) { boFail($('#boApp'), e, btn); }
    } });
};

/* ---------------- Luồng 14: tra cứu phiếu kho ---------------- */
boPages['bo-phieu-kho'] = () => {
    // API: GET /api/phieu-kho · GET /api/phieu-kho/{id}
    const types = [...Object.entries(BO_DOC_TYPES).map(([k, v]) => [k, v[0]])];
    types.splice(2, 3, ['hold', 'Giữ / nhả hàng'], ['issue', 'Xuất kho']);
    $('#boApp').innerHTML = `<div class="callout">Chứng từ kho chỉ đọc. Phiếu đã lập không sửa, không xóa; nếu sai hãy lập phiếu điều chỉnh.</div>
        <div class="toolbar"><select class="select" id="type" aria-label="Lọc loại phiếu">${boOpt(types, '', 'Mọi loại phiếu')}</select>
        <label class="small muted" for="from">Từ ngày</label><input class="input" style="width:auto" type="date" id="from"><label class="small muted" for="to">Đến ngày</label><input class="input" style="width:auto" type="date" id="to">
        <span class="spacer"></span><span class="muted small" id="count"></span></div>${boTableHtml('docs', ['Phiếu', 'Loại', 'Thời điểm', 'Người lập', 'Số dòng', 'Thao tác'])}`;
    boTable({
        id: 'docs', cols: 6, count: '#count', unit: 'phiếu', size: 10, empty: 'Không có phiếu phù hợp bộ lọc.', filters: [['#type', 'loai'], ['#from', 'tu'], ['#to', 'den']],
        rows: () => bo.db.docs.filter((d) => (!boVal('#type') || (boVal('#type') === 'hold' ? ['reserve', 'release'].includes(d.type) : d.type === boVal('#type')))
            && (!boVal('#from') || boYmdOf(d.at) >= boVal('#from')) && (!boVal('#to') || boYmdOf(d.at) <= boVal('#to'))),
        row: (d) => `<tr><td><strong>${d.code}</strong></td><td>${BO_DOC_TYPES[d.type][0]}</td><td>${boDateTime(d.at)}</td><td>${esc(d.by)}</td><td>${d.lines.length}</td>
            <td><button class="btn btn-outline btn-sm" type="button" data-act="view" data-id="${d.id}">Xem chi tiết</button></td></tr>`
    });
    boOn($('#boApp'), { view: (id) => {
        const d = bo.doc(id), isIssue = d.type === 'issue';
        boModal('docModal', `${BO_DOC_TYPES[d.type][0]} ${d.code}`, `<div class="summary-list"><div class="summary-row"><span>Thời điểm</span><span>${boDateTime(d.at)}</span></div>
            <div class="summary-row"><span>Người lập</span><span>${esc(d.by)}</span></div>${d.note ? `<div class="summary-row"><span>Ghi chú</span><span>${esc(d.note)}</span></div>` : ''}</div>
            <table class="data-table mt-16"><thead><tr><th>Mặt hàng</th><th>Lô</th><th>Số lượng</th><th>Khối lượng</th>${isIssue ? '<th>Giá bán đã ghi</th>' : ''}</tr></thead><tbody>
            ${d.lines.map((l) => `<tr><td>${esc(l.item)}</td><td>${l.lotCode}</td><td>${l.qty ?? '-'}</td><td>${l.kg != null ? boKg(l.kg) : '-'}</td>${isIssue ? `<td>${money(l.price)}</td>` : ''}</tr>`).join('')}</tbody></table>`);
    } });
};
