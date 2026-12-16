'use strict';
/* field-staff: su-co. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'su-co', add: ['Xem mùa vụ để báo sự cố', () => { location.href = '/field-staff/mua-vu'; }], cols: [['Ngày', CT.date('recorded_at')], ['Mùa vụ', CT.text('crop_cycle_id')], ['Mô tả', CT.text('note')], ['Trạng thái', (x) => x.cycle_status === 'cancelled' ? 'Đã kết thúc vụ' : CT.badge(x.incident_status_code) + (Number(x.overdue) ? '<strong class="text-danger"> · 7 ngày chưa cập nhật</strong>' : '')]],
    acts: (x, reload) => [['Lịch sử', async () => {
        const d = await CT.get(`su-co/${x.id}`);
        BO.modal('Lịch sử xử lý', `<ul class="timeline">${(d.history || []).map((h) => `<li>${BO.date(h.recorded_at)} ${esc(h.note)}</li>`).join('')}</ul>`);
    }], ...(x.cycle_status === 'cancelled' || x.incident_status_code === 'resolved' ? [] : [['Cập nhật', () => CT.open('Cập nhật xử lý',
        [['incident_status_code', 'Tình trạng', [['handling', 'Đang xử lý'], ['resolved', 'Đã xử lý']]], ['note', 'Biện pháp và kết quả', 'area'], ['photos', 'Hình ảnh', 'file', true]],
        `su-co/${x.id}/xu-ly`, { method: 'PATCH', done: reload })]])] });
})();
