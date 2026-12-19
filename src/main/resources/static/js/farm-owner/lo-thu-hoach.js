'use strict';
(() => {
    CT.listPage({ path: 'lo-thu-hoach', cols: [...CT.lotCols,['Giá xuất/kg',x=>x.gia_nhap_kg==null?'Chưa chốt':BO.num(x.gia_nhap_kg)+' đ']],
        acts: (x, reload) => {
            const actions = [['Chi tiết', () => CT.lotDetail(x)]];
            if (x.gia_nhap_kg == null) actions.push(['Chốt giá xuất', () => BO.form('Giá xuất · '+x.lot_code,
                BO.input('gia_nhap_kg','Đồng/kg',{type:'number',attrs:'required min="1" step="0.01"',hint:'Chỉ chốt một lần. Kho sẽ dùng giá này làm giá nhập.'}),
                data=>CT.act('lo/'+x.id,{gia_nhap_kg:data.gia_nhap_kg},reload,'PATCH'),{ok:'Chốt giá',confirmMessage:d=>'Chốt giá xuất '+Number(d.gia_nhap_kg).toLocaleString('vi-VN')+' đ/kg cho lô '+x.lot_code+'? Giá này chỉ được chốt một lần.'})]);
            const route = 'lo/' + x.id + '/qr';
            const visible = !!Number(x.is_public_trace);
            const eligible = (!x.expires_on || x.expires_on >= BO.today()) && Number(x.accepted_kg) > 0 && ['passed', 'depleted'].includes(x.status_code);
            if (eligible && x.qr_code) actions.push(['Xem trước', () => window.open('/farm-owner/lo/' + x.id + '/xem-truoc', '_blank', 'noopener')]);
            if (!x.qr_code) actions.push(['Tạo mã QR', () => CT.act(route, {}, reload)]);
            else if (visible || (eligible && x.status_code === 'passed')) {
                actions.push([visible ? 'Tắt QR' : 'Bật QR', async () => {
                    const apply = () => CT.act(route, { is_public_trace: !visible }, reload, 'PATCH');
                    if (visible) return BO.confirm('Tắt QR · ' + x.lot_code, 'Khách sẽ không còn xem được hành trình của lô này. Tiếp tục?', 'Tắt QR', apply);
                    BO.confirm('Bật QR · ' + x.lot_code, 'Khách sẽ xem được mô tả và ảnh nhật ký mới cùng ảnh thu hoạch. Bạn đã kiểm tra trang xem trước chưa?', 'Bật QR', apply);
                }]);
                if (visible && eligible) actions.push(['Xem và in QR', () => showTraceLabel(x)]);
            }
            return actions;
        }
    });
})();
