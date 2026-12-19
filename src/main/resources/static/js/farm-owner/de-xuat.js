'use strict';
/* farm-owner: de-xuat. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ path: 'de-xuat-thu-hoach', cols: [['Mùa vụ', CT.text('crop_cycle_id')], ['Ngày đề xuất', CT.date('proposed_at')], ['Kiểm tra', x => '<a href="/farm-owner/mua-vu?id=' + x.crop_cycle_id + '">Nhật ký và ảnh</a>'
        + (Number(x.stale) && !x.harvest_id && x.decision_code !== 'rejected' && x.cycle_status !== 'cancelled' ? '<br>Chưa hoàn tất sau 7 ngày' : '')
        + (Number(x.unfinished) ? '<br>Chưa hoàn tất giai đoạn' : '')
        + (Number(x.unresolved) ? '<br><strong>Còn sự cố</strong>' : '')
        + (x.proposed_at < x.expected_harvest_date ? '<br>Đề xuất sớm' : '')], ['Cách thu hoạch', x => esc(x.note) + (x.final_harvest==null?'':Number(x.final_harvest)?' · Kết thúc vụ':' · Chăm sóc tiếp')], ['Quyết định', (x) => CT.badge(x.decision_code)], ['Lý do', CT.text('decision_reason')]],
    acts: (x, reload) => x.decision_code && !(x.decision_code==='approved' && x.final_harvest==null && !x.harvest_id && x.cycle_status!=='cancelled') ? (
        x.decision_code==='approved' && !x.harvest_id && x.cycle_status==='harvesting' ?
        [['Thu hồi', () => CT.open('Thu hồi đề xuất #' + x.id, [['note','Lý do thu hồi','area']],
            'de-xuat-thu-hoach/'+x.id+'/thu-hoi',{done:reload,confirmMessage:()=> 'Thu hồi quyết định duyệt thu hoạch?'})]] : []) : [
        ...(Number(x.unfinished) || Number(x.unresolved) ? [] : [['Xác nhận', async () => {
            const d = await CT.get('mua-vu/' + x.crop_cycle_id + '/ho-so-canh-tac');
            if (!d.harvest_type) return toast('Hãy bổ sung hình thức thu hoạch trong Giống cây.', 'error');
            const multiple = d.harvest_type === 'multiple';
            const decision = multiple ? BO.select('final_harvest','Sau đợt thu này',[
                ['continue','Tiếp tục chăm sóc và giữ nhà kính'],['finish','Thu lần cuối và trả nhà kính']
            ],'',{attrs:'required'}) : '<p>Giống thu một lần. Vụ kết thúc khi Staff ghi thu hoạch.</p>';
            BO.form('Kiểm tra trước khi duyệt #' + d.id, CT.seasonDetail(d)+decision,
                data => CT.act('de-xuat-thu-hoach/' + x.id + '/xac-nhan', { decision_code: 'approved', final_harvest: !multiple || data.final_harvest==='finish' }, reload), { ok: 'Duyệt thu hoạch', confirmMessage:v=> 'Duyệt thu hoạch và ' + (v.final_harvest==='continue'?'tiếp tục chăm sóc?':'kết thúc vụ sau khi thu?') });
        }]]),
        ...(x.decision_code ? [] : [['Từ chối', () => CT.open('Từ chối', [['decision_reason', 'Lý do', 'area']], `de-xuat-thu-hoach/${x.id}/xac-nhan`, { confirmMessage:()=> 'Từ chối đề xuất này?', extra: { decision_code: 'rejected' }, done: reload })]]) ] });
})();
