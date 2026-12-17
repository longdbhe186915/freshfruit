'use strict';
/* farm-owner: de-xuat. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'de-xuat-thu-hoach', cols: [['Mùa vụ', CT.text('crop_cycle_id')], ['Ngày đề xuất', CT.date('proposed_at')], ['Kiểm tra', x => '<a href="/farm-owner/mua-vu?id=' + x.crop_cycle_id + '">Nhật ký và ảnh</a>'
        + (Number(x.stale) && !x.harvest_id && x.decision_code !== 'rejected' && x.cycle_status !== 'cancelled' ? '<br>Chưa hoàn tất sau 7 ngày' : '')
        + (Number(x.unfinished) ? '<br>Chưa hoàn tất giai đoạn' : '')
        + (Number(x.unresolved) ? '<br><strong>Còn sự cố</strong>' : '')
        + (x.proposed_at < x.expected_harvest_date ? '<br>Đề xuất sớm' : '')], ['Cách thu hoạch', CT.text('note')], ['Quyết định', (x) => CT.badge(x.decision_code)], ['Lý do', CT.text('decision_reason')]],
    acts: (x, reload) => x.decision_code ? [] : [
        ...(Number(x.unfinished) || Number(x.unresolved) ? [] : [['Xác nhận', async () => {
            const d = await CT.get('mua-vu/' + x.crop_cycle_id + '/ho-so-canh-tac');
            BO.form('Kiểm tra trước khi duyệt #' + d.id, CT.seasonDetail(d),
                () => CT.act('de-xuat-thu-hoach/' + x.id + '/xac-nhan', { decision_code: 'approved' }, reload), { ok: 'Duyệt thu hoạch' });
        }]]),
        ['Từ chối', () => CT.open('Từ chối', [['decision_reason', 'Lý do', 'area']], `de-xuat-thu-hoach/${x.id}/xac-nhan`, { extra: { decision_code: 'rejected' }, done: reload })]] });
})();
