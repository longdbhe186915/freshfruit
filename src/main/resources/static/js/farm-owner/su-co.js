'use strict';
/* farm-owner: su-co. Dùng shared/canh-tac.js. */
(() => {
const ask = (x, title, path, reload) => [title, () => CT.open(title, [['note', 'Nội dung', 'area']], `su-co/${x.id}/${path}`, { done: reload })];
CT.listPage({ path: 'su-co', cols: [['Ngày', CT.date('recorded_at')], ['Mùa vụ', CT.text('crop_cycle_id')], ['Mô tả', CT.text('note')], ['Trạng thái', (x) => x.cycle_status === 'cancelled' ? 'Đã kết thúc vụ' : CT.badge(x.incident_status_code) + (Number(x.overdue) ? '<strong class="text-danger"> · 7 ngày chưa cập nhật</strong>' : '')]],
    acts: (x, reload) => [['Lịch sử', async () => {
        const d = await CT.get(`su-co/${x.id}`);
        BO.modal('Lịch sử xử lý', `<ul class="timeline">${(d.history || []).map((h) => `<li>${BO.date(h.recorded_at)} ${esc(h.note)}</li>`).join('')}</ul>`);
    }], ...(x.cycle_status === 'cancelled' || x.incident_status_code === 'resolved' ? [] : [ask(x, 'Xác nhận đã xử lý', 'xac-nhan', reload), ['Kết thúc mất mùa', () => CT.closeSeason(x.crop_cycle_id, reload)], ask(x, 'Yêu cầu bổ sung', 'yeu-cau-bo-sung', reload), ask(x, 'Hướng xử lý', 'phan-hoi', reload)])] });
})();
