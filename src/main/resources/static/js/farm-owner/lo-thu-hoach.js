'use strict';
(() => {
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
                if (visible && eligible) actions.push(['Xem và in QR', () => showTraceLabel(x)]);
            }
            return actions;
        }
    });
})();
