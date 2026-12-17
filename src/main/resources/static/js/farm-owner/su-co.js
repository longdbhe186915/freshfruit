'use strict';
/* farm-owner: su-co. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'su-co', cols: [['Ngày', CT.date('recorded_at')], ['Nhà kính · Mùa vụ', CT.incidentLocation], ['Mô tả', CT.text('note')], ['Trạng thái', (x) => x.cycle_status === 'cancelled' ? 'Đã kết thúc vụ' : CT.badge(x.incident_status_code) + (Number(x.overdue) ? '<strong class="text-danger"> · 7 ngày chưa cập nhật</strong>' : '')]],
    acts: (x, reload) => [['Lịch sử', () => CT.incidentHistory(x.id)], ...(x.cycle_status === 'cancelled' || x.incident_status_code === 'resolved' ? [] : [['Hướng xử lý', () => CT.open('Hướng xử lý', [['note','Hướng dẫn cho nhân viên','area']], 'su-co/' + x.id + '/phan-hoi', {done:reload})], ['Kết thúc mất mùa', () => CT.closeSeason(x.crop_cycle_id, reload)]])] });
})();
