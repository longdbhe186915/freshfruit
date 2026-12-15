'use strict';
/* farm-owner: de-xuat. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'de-xuat-thu-hoach', cols: [['Mùa vụ', CT.text('crop_cycle_id')], ['Ngày đề xuất', CT.date('proposed_at')], ['Ghi chú', CT.text('note')], ['Quyết định', (x) => CT.badge(x.decision_code)], ['Lý do', CT.text('decision_reason')]],
    acts: (x, reload) => x.decision_code ? [] : [
        ['Xác nhận', () => BO.confirm('Xác nhận thu hoạch', `Cho phép thu hoạch mùa vụ #${x.crop_cycle_id}?`, 'Xác nhận', () => CT.act(`de-xuat-thu-hoach/${x.id}/xac-nhan`, { decision_code: 'approved' }, reload))],
        ['Từ chối', () => CT.open('Từ chối', [['decision_reason', 'Lý do', 'area']], `de-xuat-thu-hoach/${x.id}/xac-nhan`, { extra: { decision_code: 'rejected' }, done: reload })]] });
})();
