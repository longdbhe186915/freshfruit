'use strict';
/* field-staff: de-xuat. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'de-xuat-thu-hoach', cols: [['Mùa vụ', CT.text('crop_cycle_id')], ['Ngày đề xuất', CT.date('proposed_at')], ['Ghi chú', CT.text('note')], ['Quyết định', x => x.cycle_status === 'cancelled' && !x.harvest_id ? 'Đã kết thúc vụ' : CT.badge(x.decision_code)
        + (Number(x.stale) && !x.harvest_id && x.decision_code === 'approved' ? '<br>Đã duyệt từ 7 ngày trước' : '')
        + (Number(x.unresolved) && !x.harvest_id ? '<br>Cần xử lý sự cố' : '')], ['Lý do', CT.text('decision_reason')]],
    acts: (x, reload) => !Number(x.unresolved) && x.cycle_status !== 'cancelled' && x.decision_code === 'approved' && !x.harvest_id ? [['Ghi thu hoạch', () => CT.open('Thu hoạch',
        [['product_id', 'Sản phẩm', () => CT.get(`mua-vu/${x.crop_cycle_id}/san-pham`)], ['harvested_on', 'Ngày thu hoạch', 'date'], ['expires_on', 'Hạn dùng', 'date'],
        ['final_harvest', 'Đợt cuối (kết thúc mùa vụ)', [['false', 'Chưa'], ['true', 'Phải']]], ['quantity_kg', 'Sản lượng (kg)', 'number'], ['photos', 'Ảnh thu hoạch · hiển thị khi bật QR', 'file', true]],
        `mua-vu/${x.crop_cycle_id}/thu-hoach`, { values: { harvested_on: BO.today() }, extra: { proposal_id: x.id }, done: reload })]] : [] });
})();
