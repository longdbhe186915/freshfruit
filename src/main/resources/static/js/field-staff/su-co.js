'use strict';
/* field-staff: su-co. Dùng shared/canh-tac.js. */
(() => {
const report = [['crop_cycle_id', 'Mùa vụ', async () => (await CT.get('mua-vu?kichThuoc=100')).map((s) => ({ id: s.id, name: `#${s.id} ${s.greenhouse_name || ''}` }))], ...CT.INCIDENT];
CT.listPage({ path: 'su-co', add: ['Báo sự cố', report, CT.incidentMap], addPath: (b) => `mua-vu/${b.crop_cycle_id}/su-co`, cols: [['Ngày', CT.date('recorded_at')], ['Mùa vụ', CT.text('crop_cycle_id')], ['Mô tả', CT.text('note')], ['Trạng thái', (x) => CT.badge(x.incident_status_code)]],
    acts: (x, reload) => [['Lịch sử', async () => {
        const d = await CT.get(`su-co/${x.id}`);
        BO.modal('Lịch sử xử lý', `<ul class="timeline">${(d.history || []).map((h) => `<li>${BO.date(h.recorded_at)} ${esc(h.note)}</li>`).join('')}</ul>`);
    }], ...(x.incident_status_code === 'resolved' ? [] : [['Cập nhật', () => CT.open('Cập nhật xử lý',
        [['incident_status_code', 'Tình trạng', [['handling', 'Đang xử lý'], ['resolved', 'Đã xử lý']]], ['note', 'Biện pháp và kết quả', 'area'], ['photos', 'Hình ảnh', 'file', true]],
        `su-co/${x.id}/xu-ly`, { method: 'PATCH', done: reload })]])] });
})();
