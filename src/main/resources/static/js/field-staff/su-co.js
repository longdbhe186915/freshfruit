'use strict';
/* field-staff: su-co. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'su-co', add: ['Xem mùa vụ để báo sự cố', () => { location.href = '/field-staff/mua-vu'; }], cols: [['Ngày', CT.date('recorded_at')], ['Nhà kính · Mùa vụ', CT.incidentLocation], ['Mô tả', CT.text('note')], ['Trạng thái', (x) => x.cycle_status === 'cancelled' ? 'Đã kết thúc vụ' : CT.badge(x.incident_status_code) + (Number(x.overdue) ? '<strong class="text-danger"> · 7 ngày chưa cập nhật</strong>' : '')]],
    acts: (x, reload) => [['Lịch sử', () => CT.incidentHistory(x.id)], ...(x.cycle_status === 'cancelled' || x.incident_status_code === 'resolved' ? [] : [['Cập nhật', () => CT.open('Cập nhật xử lý',
        [['note','Biện pháp đang thực hiện','area'],['photos','Hình ảnh','file',true]],
        'su-co/'+x.id+'/xu-ly',{method:'PATCH',extra:{incident_status_code:'handling'},done:reload})],
        ['Không thể khắc phục', () => CT.open('Không thể khắc phục',
        [['note','Biện pháp và kết quả','area'],['photos','Hình ảnh','file',true]],
        'su-co/'+x.id+'/xu-ly',{method:'PATCH',extra:{incident_status_code:'unrecoverable'},done:reload,confirmMessage:()=> 'Báo cho chủ trại rằng sự cố không thể khắc phục?'})],
        ['Xác nhận đã xử lý', () => CT.open('Xác nhận đã xử lý',
        [['note','Biện pháp và kết quả','area'],['photos','Hình ảnh','file',true]],
        'su-co/'+x.id+'/xu-ly',{method:'PATCH',extra:{incident_status_code:'resolved'},done:reload,confirmMessage:()=> 'Đóng sự cố này?'})]])] });
})();
