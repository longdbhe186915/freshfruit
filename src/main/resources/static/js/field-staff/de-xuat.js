'use strict';
/* field-staff: de-xuat. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'de-xuat-thu-hoach', cols: [['Sản phẩm', CT.text('product_name')], ['Mùa vụ', CT.text('crop_cycle_id')], ['Ngày đề xuất', CT.date('proposed_at')], ['Cách thu hoạch', x => esc(x.note) + (x.final_harvest==null?'':Number(x.final_harvest)?' · Kết thúc vụ':' · Chăm sóc tiếp')], ['Quyết định', x => x.cycle_status === 'cancelled' && !x.harvest_id ? 'Đã kết thúc vụ' : CT.badge(x.decision_code)
        + (Number(x.stale) && !x.harvest_id && x.decision_code === 'approved' ? '<br>Đã duyệt từ 7 ngày trước' : '')
        + (Number(x.unresolved) && !x.harvest_id ? '<br>Cần xử lý sự cố' : '')], ['Lý do', CT.text('decision_reason')]],
    acts: (x, reload) => x.decision_code === 'rejected' && Number(x.latest) && !Number(x.unfinished)
        && ['approved','growing','harvesting'].includes(x.cycle_status)
        ? [['Đề xuất lại', () => BO.confirm('Đề xuất lại', 'Gửi đề xuất thu hoạch mới cho vụ #' + x.crop_cycle_id + '?',
            'Gửi đề xuất', () => CT.act('mua-vu/' + x.crop_cycle_id + '/de-xuat-thu-hoach', {}, reload))]]
        : !Number(x.unfinished) && !Number(x.unresolved) && x.cycle_status !== 'cancelled' && x.decision_code === 'approved' && x.final_harvest!=null && !x.harvest_id ? [['Ghi thu hoạch', () => CT.open('Thu hoạch · ' + (x.product_name || 'Chưa liên kết sản phẩm'),
        [['harvested_on', Number(x.final_harvest) ? 'Hôm nay · kết thúc vụ và trả nhà kính' : 'Hôm nay · tiếp tục chăm sóc', 'date'],
        ['shelf_days','Hạn sử dụng (ngày)','number'],
        ['quantity_kg', 'Sản lượng (kg)', 'number'], ['photos', 'Ảnh thu hoạch · hiển thị khi bật QR', 'file', true]],
        `mua-vu/${x.crop_cycle_id}/thu-hoach`, { confirmMessage:d=>'Ghi thu hoạch '+d.quantity_kg+' kg, hạn dùng '+BO.date(CT.expiry(d.harvested_on,d.shelf_days))+(Number(x.final_harvest)?' và kết thúc vụ?':' và chăm sóc tiếp?'), values: { harvested_on: BO.today() }, extra: { proposal_id: x.id }, done: reload })]] : [] });
})();
