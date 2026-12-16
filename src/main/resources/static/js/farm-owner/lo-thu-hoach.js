'use strict';
(() => {
    function label(x) {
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
    CT.listPage({ path: 'lo-thu-hoach', cols: CT.lotCols,
        acts: (x, reload) => {
            const actions = [['Chi tiết', () => CT.lotDetail(x)]];
            const route = 'lo/' + x.id + '/qr';
            const visible = !!Number(x.is_public_trace);
            const eligible = (!x.expires_on || x.expires_on >= BO.today()) && Number(x.accepted_kg) > 0 && ['passed', 'depleted'].includes(x.status_code);
            if (eligible && x.qr_code) actions.push(['Xem trước', () => window.open('/farm-owner/lo/' + x.id + '/xem-truoc', '_blank', 'noopener')]);
            if (!x.qr_code) actions.push(['Tạo mã QR', () => CT.act(route, {}, reload)]);
            else if (visible || (eligible && x.status_code === 'passed')) {
                actions.push([visible ? 'Tắt QR' : 'Bật QR', async () => {
                    const apply = () => CT.act(route, { is_public_trace: !visible }, reload, 'PATCH');
                    if (visible) return apply();
                    BO.confirm('Bật QR · ' + x.lot_code, 'Khách sẽ xem được mô tả và ảnh nhật ký mới cùng ảnh thu hoạch. Bạn đã kiểm tra trang xem trước chưa?', 'Bật QR', apply);
                }]);
                if (visible && eligible) actions.push(['Xem và in QR', () => label(x)]);
            }
            return actions;
        }
    });
})();
