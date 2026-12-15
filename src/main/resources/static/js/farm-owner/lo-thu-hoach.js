'use strict';
(() => {
    function label(x) {
        const url = new URL('/truy-xuat/' + encodeURIComponent(x.qr_code), location.origin);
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
        const modal = BO.modal('Tem truy xuất', `<div class="trace-label">
            <strong>FreshFruit · ${esc(x.product_name)}</strong>
            <svg width="224" height="224" viewBox="-4 -4 ${count + 8} ${count + 8}" shape-rendering="crispEdges" role="img" aria-label="QR truy xuất nguồn gốc">
                <rect x="-4" y="-4" width="100%" height="100%" fill="white"/><path d="${path}" fill="black"/>
            </svg>
            <strong>${esc(x.lot_code)}</strong><p>Quét mã để xem nhật ký chăm sóc</p></div>
            ${local ? '<p class="text-danger">Đang dùng localhost. Mở trang bằng địa chỉ điện thoại truy cập được trước khi in.</p>' : ''}
            <a class="btn btn-outline" target="_blank" rel="noopener" href="${esc(url.href)}">Xem trang khách</a>
            <button class="btn btn-primary" type="button" data-print>In tem</button>`);
        modal.querySelector('[data-print]').onclick = () => window.print();
    }
    CT.listPage({ path: 'lo-thu-hoach', cols: CT.lotCols,
        acts: (x, reload) => {
            const actions = [['Chi tiết', () => CT.lotDetail(x)]];
            const route = 'lo/' + x.id + '/qr';
            const visible = !!Number(x.is_public_trace);
            const eligible = Number(x.accepted_kg) > 0 && ['passed', 'depleted'].includes(x.status_code);
            if (!x.qr_code) actions.push(['Tạo mã QR', () => CT.act(route, {}, reload)]);
            else if (visible || (eligible && x.status_code === 'passed')) {
                actions.push([visible ? 'Tắt QR' : 'Bật QR', () => CT.act(route, { is_public_trace: !visible }, reload, 'PATCH')]);
                if (visible && eligible) actions.push(['Xem và in QR', () => label(x)]);
            }
            return actions;
        }
    });
})();
