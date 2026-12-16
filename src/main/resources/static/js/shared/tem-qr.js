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
