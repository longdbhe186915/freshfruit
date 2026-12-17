'use strict';
/* field-staff: de-xuat. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'de-xuat-thu-hoach', cols: [['Sản phẩm', CT.text('product_name')], ['Mùa vụ', CT.text('crop_cycle_id')], ['Ngày đề xuất', CT.date('proposed_at')], ['Cách thu hoạch', CT.text('note')], ['Quyết định', x => x.cycle_status === 'cancelled' && !x.harvest_id ? 'Đã kết thúc vụ' : CT.badge(x.decision_code)
        + (Number(x.stale) && !x.harvest_id && x.decision_code === 'approved' ? '<br>Đã duyệt từ 7 ngày trước' : '')
        + (Number(x.unresolved) && !x.harvest_id ? '<br>Cần xử lý sự cố' : '')], ['Lý do', CT.text('decision_reason')]],
    acts: (x, reload) => !Number(x.unfinished) && !Number(x.unresolved) && x.cycle_status !== 'cancelled' && x.decision_code === 'approved' && !x.harvest_id ? [['Ghi thu hoạch', () => CT.open('Thu hoạch · ' + (x.product_name || 'Chưa liên kết sản phẩm'),
        [['harvested_on', x.note === 'Thu một lần' ? 'Ngày thu hoạch · lưu sẽ kết thúc vụ' : 'Ngày thu hoạch', 'date'],
        ...(x.note === 'Thu một lần' ? [] : [['final_harvest', 'Sau đợt thu này', [['false', 'Thu tiếp · mở giai đoạn chăm sóc và giữ nhà kính'], ['true', 'Thu lần cuối · kết thúc vụ và giải phóng nhà kính']]]]),
        ['quantity_kg', 'Sản lượng (kg)', 'number'], ['photos', 'Ảnh thu hoạch · hiển thị khi bật QR', 'file', true]],
        `mua-vu/${x.crop_cycle_id}/thu-hoach`, { values: { harvested_on: BO.today() }, extra: { proposal_id: x.id }, shelfDays: x.shelf_life_days, done: reload })]] : [] });
})();
