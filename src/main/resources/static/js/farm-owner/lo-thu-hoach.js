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
    async function review(x) {
        const route = CT.api('lo/' + x.id + '/anh-truy-xuat');
        const { data } = await BO.get(route);
        if (!data.length) return toast('Chưa có ảnh nhật ký hoặc thu hoạch của lô này.', 'warning');
        BO.form('Ảnh trên phiếu · ' + x.lot_code,
            '<p>Chỉ chọn ảnh không chứa thông tin cá nhân. Bỏ chọn để ẩn ảnh trên phiếu.</p><div class="form-grid">'
            + data.map(p => `<label><img loading="lazy" width="150" src="${esc(p.url)}" alt="${esc(p.stage)}">
                <br><input name="photo" type="checkbox" value="${esc(p.url)}" ${p.selected ? 'checked' : ''}>
                ${esc(p.stage)} · ${BO.date(p.day)}</label>`).join('') + '</div>',
            async (_, form) => {
                await BO.send(route, { photos: new FormData(form).getAll('photo') }, 'PUT');
                toast('Đã cập nhật ảnh minh chứng.');
            });
    }

    CT.listPage({ path: 'lo-thu-hoach', cols: CT.lotCols,
        acts: (x, reload) => {
            const actions = [['Chi tiết', () => CT.lotDetail(x)], ['Duyệt ảnh', () => review(x)]];
            const route = 'lo/' + x.id + '/qr';
            const visible = !!Number(x.is_public_trace);
            const eligible = (!x.expires_on || x.expires_on >= BO.today()) && Number(x.accepted_kg) > 0 && ['passed', 'depleted'].includes(x.status_code);
            if (eligible && x.qr_code) actions.push(['Xem trước', () => window.open('/farm-owner/lo/' + x.id + '/xem-truoc', '_blank', 'noopener')]);
            if (!x.qr_code) actions.push(['Tạo mã QR', () => CT.act(route, {}, reload)]);
            else if (visible || (eligible && x.status_code === 'passed')) {
                actions.push([visible ? 'Tắt QR' : 'Bật QR', async () => {
                    const apply = () => CT.act(route, { is_public_trace: !visible }, reload, 'PATCH');
                    if (visible) return apply();
                    const [d, photos] = await Promise.all([CT.get('mua-vu/' + x.crop_cycle_id + '/ho-so-canh-tac'),
                        CT.get('lo/' + x.id + '/anh-truy-xuat')]);
                    const missing = d.stages.filter(s => !photos.some(p => p.selected && p.stage === s.name));
                    BO.confirm('Kiểm tra công khai · ' + x.lot_code, (d.seed_source ? '' : 'Thiếu nguồn giống. ')
                        + (missing.length ? 'Chưa có ảnh công khai ở ' + missing.map(s => esc(s.name)).join(', ') + '. ' : '')
                        + 'Công khai nhật ký và ' + photos.filter(p => p.selected).length + ' ảnh đã duyệt?', 'Bật QR', apply);
                }]);
                if (visible && eligible) actions.push(['Xem và in QR', () => label(x)]);
            }
            return actions;
        }
    });
})();
