'use strict';
/*
 * Màn báo cáo: chọn tab và khoảng ngày -> GET /api/quan-tri/bao-cao/*?tu=&den= -> vẽ biểu đồ và bảng.
 * Tab, ngày giữ trên URL để tải lại không mất.
 */
(() => {
    const sum = (rows, key) => rows.reduce((total, r) => total + r[key], 0);
    // series: [[khóa, tên, class]], cùng một đơn vị tiền nên chung một trục.
    const REPORTS = {
        san_pham: {
            label: 'Lợi nhuận theo sản phẩm', url: '/api/quan-tri/bao-cao/loi-nhuan-san-pham', name: (r) => r.ten_san_pham,
            heads: ['Sản phẩm', 'Doanh thu', 'Giá vốn', 'Lợi nhuận gộp'], cells: ['doanh_thu', 'gia_von', 'loi_nhuan'], totals: true,
            series: [['loi_nhuan', 'Lợi nhuận gộp', '']]
        },
        ngay: {
            label: 'Doanh thu theo ngày', url: '/api/quan-tri/bao-cao/doanh-thu-ngay', name: (r) => BO.date(r.ngay),
            heads: ['Ngày', 'Doanh thu', 'Lợi nhuận gộp'], cells: ['doanh_thu', 'loi_nhuan'], totals: true,
            series: [['doanh_thu', 'Doanh thu', ''], ['loi_nhuan', 'Lợi nhuận gộp', 'alt']]
        },
        gia: {
            label: 'Giá nhập và giá bán', url: '/api/quan-tri/bao-cao/gia-san-pham', name: (r) => `${r.ten_san_pham}, ${r.sku}`,
            heads: ['Sản phẩm, SKU', 'Giá nhập TB mỗi kg', 'Giá bán', 'Giá bán quy ra mỗi kg'], cells: ['gia_nhap_kg_tb', 'gia_ban', 'gia_ban_kg'], totals: false,
            series: [['gia_nhap_kg_tb', 'Giá nhập mỗi kg', 'alt'], ['gia_ban_kg', 'Giá bán mỗi kg', '']]
        }
    };
    const params = BO.params();
    let tab = REPORTS[params.get('tab')] ? params.get('tab') : 'san_pham';
    const monthAgo = new Date(Date.now() - 29 * 864e5).toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });

    BO.app.innerHTML = `<p class="callout">Lợi nhuận gộp, chưa gồm chi phí vận hành.</p>
        <div class="tabs">${Object.entries(REPORTS).map(([key, r]) => `<button type="button" data-tab="${key}">${r.label}</button>`).join('')}</div>
        <form class="toolbar" novalidate>
            ${BO.input('tu', 'Từ ngày', { type: 'date', value: params.get('tu') || monthAgo, attrs: 'required' })}
            ${BO.input('den', 'Đến ngày', { type: 'date', value: params.get('den') || BO.today(), attrs: 'required' })}
            <button class="btn btn-primary" type="submit">Xem</button></form>
        <div id="report"></div>`;
    const form = $('form', BO.app), host = $('#report');

    function chart(rows, report) {
        const max = Math.max(1, ...rows.flatMap((r) => report.series.map(([key]) => Math.abs(r[key] || 0))));
        const legend = report.series.length < 2 ? '' : `<div class="legend">${report.series.map(([, label, cls]) => `<span><i class="${cls}"></i>${label}</span>`).join('')}</div>`;
        return `<div class="card"><div class="card-body">${legend}${rows.map((r) => `<div class="hbar"><div>${esc(report.name(r))}</div><div>
            ${report.series.map(([key, label, cls]) => `<div class="hbar-line" title="${label}: ${money(r[key])}">
                <div class="hbar-track"><span class="${cls}" data-width="${Math.abs(r[key] || 0) / max * 100}"></span></div>
                <span class="small ${r[key] < 0 ? 'text-danger' : ''}">${money(r[key])}</span></div>`).join('')}</div></div>`).join('')}</div></div>`;
    }

    function show() {
        const report = REPORTS[tab];
        $$('[data-tab]', BO.app).forEach((b) => b.classList.toggle('active', b.dataset.tab === tab));
        const query = new URLSearchParams({ tu: form.elements.tu.value, den: form.elements.den.value });
        BO.view(host, () => BO.get(`${report.url}?${query}`), (rows) => {
            if (!rows.length) { host.innerHTML = '<div class="card"><div class="empty-state">Không có dữ liệu trong khoảng ngày này.</div></div>'; return; }
            host.innerHTML = `<div class="stack">${chart(rows, report)}<div data-table></div></div>`;
            const total = report.totals
                ? `Tổng: ${report.cells.map((key, i) => `${report.heads[i + 1].toLowerCase()} ${money(sum(rows, key))}`).join(', ')}.` : '';
            $('[data-table]', host).insertAdjacentHTML('beforebegin', `<p class="muted">${total}</p>`);
            BO.list($('[data-table]', host), {
                heads: report.heads,
                load: async () => rows,
                row: (r) => `<tr><td>${esc(report.name(r))}</td>${report.cells.map((key) => `<td>${money(r[key])}</td>`).join('')}</tr>`
            });
        });
    }

    form.onsubmit = (e) => {
        e.preventDefault();
        BO.clearErrors(form);
        if (!BO.validate(form)) return;
        const from = form.elements.tu.value, to = form.elements.den.value;
        if (from > to) return BO.fieldError(form, 'den', 'Đến ngày phải bằng hoặc sau Từ ngày.');
        BO.setParam('tu', from); BO.setParam('den', to); BO.setParam('trang', '');
        show();
    };
    BO.app.addEventListener('click', (e) => {
        const b = e.target.closest('[data-tab]');
        if (!b) return;
        tab = b.dataset.tab; BO.setParam('tab', tab); BO.setParam('trang', '');
        show();
    });
    show();
})();
