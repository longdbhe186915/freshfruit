'use strict';

/* =====================================================================
   FreshFruit - bo-report.js
   Luồng 15 (báo cáo), 16 (khóa lô hết hạn) và sơ đồ điều hướng các luồng.
   ===================================================================== */

/* ---------------- Luồng 15: báo cáo ---------------- */
boPages['bo-bao-cao'] = () => {
    // API: GET /api/bao-cao/loi-nhuan-san-pham · /doanh-thu-ngay · /gia-san-pham
    const q = boQuery();
    const state = { tab: q.get('tab') || 'loi-nhuan', from: q.get('tu') || boYmd(-13), to: q.get('den') || boYmd(0) };
    const barRow = (label, value, max, text, alt) => `<div class="mt-16"><div class="summary-row small"><span>${esc(label)}</span><strong>${text}</strong></div>
        <div class="progress ${alt ? 'alt' : ''}"><span style="width:${max ? Math.max(2, (Math.max(value, 0) / max) * 100) : 0}%"></span></div></div>`;
    const dm = (d) => `${d.slice(8)}/${d.slice(5, 7)}`;

    const tabs = {
        'loi-nhuan': {
            title: 'Lợi nhuận gộp theo sản phẩm', note: 'Lợi nhuận gộp, chưa gồm chi phí vận hành.',
            heads: ['Sản phẩm', 'Khối lượng bán', 'Doanh thu', 'Giá vốn', 'Lợi nhuận gộp', 'Biên lợi nhuận'], data: () => bo.reportProfit(state.from, state.to),
            cells: (r) => [r.name, boKg(r.kg), money(r.revenue), money(r.cogs), money(r.profit), Math.round(r.margin * 100) + '%'],
            csv: (r) => [r.name, r.kg, r.revenue, r.cogs, r.profit, (r.margin * 100).toFixed(1)],
            chart: (rows, el) => { const max = Math.max(...rows.map((r) => r.profit), 0); el.innerHTML = rows.map((r) => barRow(r.name, r.profit, max, money(r.profit))).join(''); }
        },
        'doanh-thu': {
            title: 'Doanh thu và lợi nhuận gộp theo ngày', note: 'Lợi nhuận gộp, chưa gồm chi phí vận hành. Báo cáo theo ngày không có chốt sổ nên số liệu có thể đổi khi có chứng từ mới.',
            heads: ['Ngày', 'Số phiếu xuất', 'Doanh thu', 'Giá vốn', 'Lợi nhuận gộp'], data: () => bo.reportDaily(state.from, state.to),
            cells: (r) => [boDate(r.date), r.orders, money(r.revenue), money(r.cogs), money(r.profit)],
            csv: (r) => [boDate(r.date), r.orders, r.revenue, r.cogs, r.profit],
            chart: (rows, el) => {
                const asc = rows.slice(0, 31).reverse();
                el.innerHTML = '<h4>Doanh thu</h4><div class="bar-chart" id="chRev"></div><h4 class="mt-24">Lợi nhuận gộp</h4><div class="bar-chart" id="chPro"></div>';
                renderBarChart($('#chRev'), asc, 'revenue', (d) => dm(d.date));
                renderBarChart($('#chPro'), asc.map((d) => ({ ...d, profit: Math.max(d.profit, 0) })), 'profit', (d) => dm(d.date));
            }
        },
        gia: {
            title: 'Giá nhập và giá bán theo sản phẩm', note: 'Giá nhập trung bình tính theo kg của các lô thu hoạch / nhập trong khoảng ngày; giá bán trung bình tính từ phiếu xuất trong khoảng ngày.',
            heads: ['Sản phẩm', 'SKU', 'Giá nhập TB (đ/kg)', 'Giá nhập quy theo SKU', 'Giá bán hiện hành', 'Giá bán TB trong kỳ', 'Chênh lệch hiện hành'], data: () => bo.reportPrices(state.from, state.to),
            cells: (r) => [r.product, r.sku, r.costKg === null ? '-' : money(r.costKg), r.costSku === null ? '-' : money(r.costSku), r.price === null ? 'Chưa có giá' : money(r.price), r.soldAvg === null ? '-' : money(r.soldAvg),
                r.price === null || r.costSku === null ? '-' : money(r.price - r.costSku)],
            csv: (r) => [r.product, r.sku, r.costKg ?? '', r.costSku ?? '', r.price ?? '', r.soldAvg ?? '', r.price === null || r.costSku === null ? '' : r.price - r.costSku],
            chart: (rows, el) => {
                const withBoth = rows.filter((r) => r.price !== null && r.costSku !== null), max = Math.max(...withBoth.map((r) => Math.max(r.price, r.costSku)), 0);
                el.innerHTML = '<p class="small muted">Thanh xanh: giá bán hiện hành. Thanh vàng: giá nhập quy theo SKU.</p>' + withBoth.map((r) =>
                    barRow(`${r.sku} - giá bán`, r.price, max, money(r.price)) + barRow(`${r.sku} - giá nhập`, r.costSku, max, money(r.costSku), true)).join('');
            }
        }
    };

    $('#boApp').innerHTML = `<div class="tabs">${Object.entries(tabs).map(([k, t]) => `<button type="button" data-act="tab" data-id="${k}" class="${k === state.tab ? 'active' : ''}">${t.title}</button>`).join('')}</div>
        <div class="toolbar" id="range"><label class="small muted" for="from">Từ ngày</label><input class="input" style="width:auto" type="date" id="from" value="${state.from}">
            <label class="small muted" for="to">Đến ngày</label><input class="input" style="width:auto" type="date" id="to" value="${state.to}"><span data-field="range"></span>
            <span class="spacer"></span><span class="muted small" id="count"></span><button class="btn btn-outline" type="button" data-act="csv">Xuất CSV</button></div>
        <div class="callout" id="note"></div><div id="report"></div>`;

    function render() {
        const t = tabs[state.tab];
        $('#note').textContent = t.note;
        $$('.tabs button').forEach((b) => b.classList.toggle('active', b.dataset.id === state.tab));
        $('#report').innerHTML = `<div class="stack"><div class="card"><div class="card-header"><h3>${t.title}</h3></div><div class="card-body" id="chart"></div></div>${boTableHtml('rep', t.heads)}</div>`;
        let rows = [];
        try { if (boSimError()) throw new BoError('Không tải được dữ liệu (đang bật mô phỏng lỗi).'); rows = t.data(); t.chart(rows, $('#chart')); }
        catch (e) { $('#chart').innerHTML = `<p class="text-danger">${esc(e.message)}</p>`; }
        if (!rows.length) $('#chart').innerHTML = '<div class="empty-state">Không có phiếu xuất trong khoảng ngày này.</div>';
        boTable({ id: 'rep', cols: t.heads.length, count: '#count', unit: 'dòng', size: 8, empty: 'Không có dữ liệu trong khoảng ngày này.', rows: () => t.data(), row: (r) => `<tr>${t.cells(r).map((c) => `<td>${esc(c)}</td>`).join('')}</tr>` });
    }
    const setUrl = () => { const u = new URL(location.href); u.searchParams.set('tab', state.tab); u.searchParams.set('tu', state.from); u.searchParams.set('den', state.to); u.searchParams.delete('trang'); history.replaceState(null, '', u); };
    ['from', 'to'].forEach((id) => $('#' + id).addEventListener('change', () => {
        boClear($('#range'));
        const from = $('#from').value, to = $('#to').value;
        if (!from || !to || from > to) { boFail($('#range'), new BoError('Từ ngày phải trước hoặc bằng đến ngày.', 'range')); return; }
        state.from = from; state.to = to; setUrl(); render();
    }));
    boOn($('#boApp'), {
        tab: (k) => { state.tab = k; setUrl(); render(); },
        csv: () => { const t = tabs[state.tab], rows = t.data(); if (!rows.length) { toast('Không có dữ liệu để xuất', 'warning'); return; } boCsv(`bao-cao-${state.tab}-${state.from}-${state.to}.csv`, t.heads, rows.map(t.csv)); toast('Đã tải file CSV'); }
    });
    render();
};

/* ---------------- Luồng 16: khóa lô hết hạn ---------------- */
boPages['bo-khoa-lo'] = () => {
    // API: POST /api/quan-tri/tac-vu/khoa-lo-het-han
    const draw = (result) => {
        const pending = bo.expiredUnlocked();
        $('#boApp').innerHTML = `<div class="stack">
            ${result ? `<div class="callout">${result.length ? `Đã khóa ${result.length} lô: ${result.map((l) => l.code).join(', ')}. Tồn khả dụng của các lô này về 0.` : 'Không có lô nào cần khóa.'}</div>` : ''}
            <div class="card"><div class="card-header"><h3>Tác vụ khóa lô hết hạn</h3></div><div class="card-body">
                <p>Hệ thống tự khóa lô quá hạn dùng; lô bị khóa có tồn khả dụng bằng 0 và hiện nhãn Đã khóa ở danh sách lô. Chủ shop có thể chạy ngay khi không muốn chờ.</p>
                <p><strong>${pending.length}</strong> lô quá hạn chưa khóa${pending.length ? ': ' + pending.map((l) => l.code).join(', ') : ''}.</p>
                <button class="btn btn-primary" type="button" data-act="run" ${pending.length ? '' : 'disabled'}>Chạy ngay</button></div></div>
            <div><div class="toolbar"><h3 style="margin:0">Lô đã khóa</h3><span class="spacer"></span><span class="muted small" id="count"></span></div>${boTableHtml('locked', ['Lô', 'Sản phẩm', 'Hạn dùng', 'Khóa lúc', 'Lý do', ''])}</div></div>`;
        boTable({
            id: 'locked', cols: 6, count: '#count', unit: 'lô', size: 5, empty: 'Chưa có lô nào bị khóa.', rows: () => bo.db.lots.filter((l) => l.locked).sort((a, b) => b.lockedAt.localeCompare(a.lockedAt)),
            row: (l) => `<tr><td><strong>${l.code}</strong></td><td>${esc(boProdName(l.productId))}</td><td>${boDate(l.expiry)}</td><td>${boDateTime(l.lockedAt)}</td><td>${esc(l.lockReason)}</td>
                <td><a class="btn btn-outline btn-sm" href="${boLink('lo-chi-tiet', 'id=' + l.id)}">Chi tiết</a></td></tr>`
        });
    };
    draw();
    boOn($('#boApp'), { run: () => {
        const pending = bo.expiredUnlocked();
        boConfirm({ title: 'Chạy tác vụ khóa lô', okText: 'Chạy ngay', danger: true,
            message: `Sẽ khóa ${pending.length} lô quá hạn (${pending.map((l) => esc(l.code)).join(', ')}). Tồn khả dụng của các lô này về 0 và không hoàn tác được.`,
            onOk: () => { const done = bo.runLockJob(); toast(`Đã khóa ${done.length} lô`); draw(done); } });
    } });
};

/* ---------------- Sơ đồ điều hướng các luồng ---------------- */
boPages['bo-so-do'] = () => {
    const O = 'Shop Owner', S = 'Staff';
    const flows = [
        [1, 'Quản lý danh mục', [O], [['Danh sách danh mục', 'danh-muc'], ['Thêm hoặc sửa (hộp thoại)'], ['Bật/tắt hiển thị'], ['Kéo đổi thứ tự']]],
        [2, 'Tạo và sửa sản phẩm', [O], [['Danh sách sản phẩm', 'san-pham'], ['Thêm hoặc sửa', 'san-pham-sua'], ['Lưu'], ['Tải ảnh, đặt đại diện, xóa ảnh', 'san-pham-sua']]],
        [3, 'Bật/tắt bán sản phẩm', [O], [['Danh sách hoặc trang sửa', 'san-pham'], ['Bật bán, hệ thống kiểm tra'], ['Thành công: khách thấy sản phẩm'], ['Thất bại: lý do và đường dẫn bổ sung', 'san-pham-sua']]],
        [4, 'Biến thể sản phẩm', [O], [['Danh sách biến thể trong trang sản phẩm', 'san-pham-sua'], ['Thêm biến thể (SKU tự sinh)'], ['Sửa'], ['Ngừng bán / mở bán lại']]],
        [5, 'Đặt và đổi giá bán', [O], [['Chọn biến thể, xem giá hiện hành', 'gia'], ['Nhập giá mới'], ['Lưu, hệ thống ghi lịch sử'], ['Lịch sử đổi giá, lọc theo SKU', 'gia']]],
        [6, 'Nhà cung cấp', [O], [['Danh sách', 'nha-cung-cap'], ['Thêm hoặc sửa'], ['Ngừng hợp tác']]],
        [7, 'Nhập hàng mua ngoài', [S], [['Danh sách phiếu mua', 'phieu-mua'], ['Lập phiếu mua', 'phieu-mua-lap'], ['Lô vừa sinh (mã MN, QR)', 'phieu-mua'], ['Kiểm chất lượng từng dòng', 'phieu-mua'], ['Chi tiết phiếu', 'phieu-mua']]],
        [8, 'Quản lý lô', [S, O], [['Danh sách lô', 'lo'], ['Chi tiết lô', 'lo'], ['Nhập giá nhập lô thu hoạch (Shop Owner)', 'lo?nguon=harvest'], ['Xem và in tem QR', 'lo']]],
        [9, 'Đóng gói và tăng tồn', [S], [['Chọn lô đã đạt', 'dong-goi'], ['Chọn SKU, nhập số lượng'], ['Lưu phiếu đóng gói'], ['Mở tem QR để in'], ['Hao hụt', 'dong-goi?tab=hao-hut']]],
        [10, 'Theo dõi tồn kho', [S], [['Tổng quan 3 con số', 'ton-kho'], ['Bảng tồn, lọc theo SKU và lô', 'ton-kho']]],
        [11, 'Xuất kho cho đơn hàng', [S], [['Hàng đợi xuất', 'xuat-kho'], ['Mở đơn, lấy hàng', 'xuat-kho'], ['Quét QR từng dòng'], ['Đổi lô nếu cần'], ['Hoàn tất xuất']]],
        [12, 'Hủy hàng và điều chỉnh tồn', [S, O], [['Lô cần hủy', 'huy-hang'], ['Lập phiếu hủy'], ['Điều chỉnh tồn (cả hai vai trò)', 'dieu-chinh-ton']]],
        [13, 'Hàng hoàn về kho', [S], [['Chọn phiếu xuất', 'hoan-ve'], ['Nhập số nhận và chất lượng từng dòng'], ['Xác nhận, lập phiếu hoàn kho']]],
        [14, 'Tra cứu phiếu kho', [S], [['Danh sách phiếu, lọc loại và ngày', 'phieu-kho'], ['Chi tiết phiếu (chỉ đọc)', 'phieu-kho']]],
        [15, 'Báo cáo', [O], [['Lợi nhuận gộp theo sản phẩm', 'bao-cao?tab=loi-nhuan'], ['Doanh thu và lợi nhuận theo ngày', 'bao-cao?tab=doanh-thu'], ['Giá nhập và giá bán', 'bao-cao?tab=gia'], ['Xuất CSV']]],
        [16, 'Khóa lô hết hạn', [O], [['Hệ thống tự khóa lô quá hạn'], ['Nhãn Đã khóa ở danh sách lô', 'lo?tt=khoa'], ['Shop Owner bấm Chạy ngay, xác nhận', 'khoa-lo'], ['Xem số lô đã khóa', 'khoa-lo']]]
    ];
    $('#boApp').innerHTML = `<div class="callout">Mỗi luồng là một chuỗi bước liên tiếp. Bước có đường dẫn mở được màn hình tương ứng; bước không có đường dẫn nằm ngay trong màn hình trước đó (hộp thoại hoặc nút). Mỗi vai trò chỉ thấy menu của mình, đổi vai trò ở khung bên trái.</div>
        <div class="stack">${flows.map(([n, name, roles, steps]) => `<div class="card"><div class="card-header"><h3>Luồng ${n}: ${name}</h3><div>${roles.map((r) => boBadge([r, r === O ? 'info' : 'success'])).join(' ')}</div></div>
        <div class="card-body"><div class="steps">${steps.map(([label, page], i) => page
            ? `<a href="${boLink(page.split('?')[0], page.split('?')[1] || '')}">${i + 1}. ${label}</a>` : `<span>${i + 1}. ${label}</span>`).join('')}</div></div></div>`).join('')}</div>`;
};
