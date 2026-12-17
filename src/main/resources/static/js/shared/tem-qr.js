'use strict';

function traceLabel(code, size) {
    const url = new URL('/truy-xuat/' + encodeURIComponent(code), location.origin);
    const qr = new QRCode(0, 0);
    qr.addData(url.href);
    qr.make();
    const count = qr.getModuleCount();
    let path = '';
    for (let y = 0; y < count; y++) {
        for (let x = 0; x < count; x++) {
            if (qr.isDark(y, x)) path += 'M' + x + ' ' + y + 'h1v1h-1z';
        }
    }
    const local = ['localhost', '127.0.0.1', '[::1]'].includes(location.hostname);
    const svg = `<svg width="${size}" height="${size}" viewBox="-4 -4 ${count + 8} ${count + 8}" shape-rendering="crispEdges" role="img" aria-label="QR truy xuất nguồn gốc">
        <rect x="-4" y="-4" width="100%" height="100%" fill="white"/><path d="${path}" fill="black"/>
    </svg>`;
    return { url, svg, local };
}

function showTraceLabel(x) {
    const { url, svg, local } = traceLabel(x.qr_code, 224);
    const modal = BO.modal('Tem truy xuất', `<div class="trace-label">
        <strong>FreshFruit · ${esc(x.product_name)}</strong>
        ${svg}
        <strong>${esc(x.lot_code)}</strong><p>Quét mã để xem nhật ký chăm sóc</p></div>
        ${local ? '<p class="text-danger">Đang dùng localhost. Mở trang bằng địa chỉ điện thoại truy cập được trước khi in.</p>' : ''}
        <a class="btn btn-outline" target="_blank" rel="noopener" href="${esc(url.href)}">Xem trang khách</a>
        <button class="btn btn-primary" type="button" data-print>In tem</button>`);
    modal.querySelector('[data-print]').onclick = () => window.print();
}

function stockTrace(lot) {
    if (lot.nguon !== 'thu_hoach') return '';
    if (!lot.qr_code) return '<div class="muted small">QR chưa khả dụng. Kiểm tra nhận kho, hạn dùng và quyền công khai của Farm Owner.</div>';
    return ' <button type="button" class="btn btn-outline btn-sm" data-act="stockQr" data-id="' + esc(lot.id) + '">Xem và in QR</button>';
}

async function stockQr(id) {
    const lot = await BO.get('/api/quan-tri/lo/' + encodeURIComponent(id));
    if (!lot.qr_code) throw new Error('QR không còn khả dụng. Hãy tải lại danh sách lô.');
    showTraceLabel({ qr_code: lot.qr_code, product_name: lot.ten_san_pham, lot_code: lot.ma_lo });
}
