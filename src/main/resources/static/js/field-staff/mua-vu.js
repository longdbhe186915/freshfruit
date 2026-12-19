'use strict';
/* field-staff: mua-vu. Dùng shared/canh-tac.js. */
(() => {
const id = BO.params().get('id');
if (id && !/^[1-9]\d*$/.test(id)) {
    BO.app.textContent = 'Mã mùa vụ không hợp lệ.';
    return;
}
if (id) {
    let current;
    const load = () => BO.view(BO.app, () => CT.get(`mua-vu/${id}/ho-so-canh-tac`), (d) => {
        current = d;
        const active = ['approved', 'growing', 'harvesting'].includes(d.status_code) && d.progress_status !== 'upcoming';
        BO.app.innerHTML = CT.seasonDetail(d, active);
        const open = d.cycle_stages?.find(s => ['pending','in_progress'].includes(s.status_code));
        const waiting = d.proposal_status === 'pending' || d.proposal_status === 'approved';
        for (const btn of BO.actions.querySelectorAll('[data-q]')) {
            btn.hidden = !active || (btn.dataset.q === '1' && !Number(d.has_open_stage)) || (btn.dataset.q === '0' && !d.active_stage_id) || (btn.dataset.q === '2' && waiting);
            btn.disabled = btn.dataset.q === '2' && (!!open || waiting);
        }
        if (active && waiting) {
            const message = d.proposal_status === 'pending' ? 'Đề xuất đang chờ Farm Owner duyệt.' : 'Đề xuất đã duyệt. Hãy ghi thu hoạch cho đợt này.';
            BO.app.insertAdjacentHTML('afterbegin', '<p role="status">' + message + ' <a href="/field-staff/de-xuat">Xem đề xuất</a></p>');
        } else if (active && open?.status_code === 'pending') {
            BO.app.insertAdjacentHTML('afterbegin', '<p role="status">Giai đoạn ' + esc(open.name)
                + ' tự mở ngày ' + BO.date(open.planned_start_date) + '. Khi đó bạn có thể ghi nhật ký.</p>');
        } else if (active && open?.harvest_id) BO.app.insertAdjacentHTML('afterbegin','<p role="status"><strong>' + esc(open.name)
            + '</strong> · Ghi nhật ký và hoàn thành chăm sóc trước khi đề xuất đợt thu tiếp theo.</p>');
        else if (active && open) BO.app.insertAdjacentHTML('afterbegin','<p role="status">Chưa thể đề xuất thu hoạch. Giai đoạn ' + esc(open.seq) + ' (' + esc(open.name) + ') chưa kết thúc. Hãy ghi nhật ký và hoàn thành giai đoạn này.</p>');
        BO.app.onclick = e => {
            const btn = e.target.closest('[data-step]');
            if (!btn) return;
            const step = d.cycle_stages.find(s => String(s.id) === btn.dataset.id);
            const action = btn.dataset.step;
            const path = 'mua-vu/' + id + '/giai-doan/' + step.id;
            if (action === 'log') return BO.actions.querySelector('[data-q="0"]').click();
            const hasNext = d.cycle_stages.some(s => Number(s.seq) > Number(step.seq) && s.status_code === 'pending');
            const notice = (!Number(step.has_photo) ? 'Chưa có ảnh. ' : '') +
                (hasNext ? 'Đóng nhật ký giai đoạn này? Giai đoạn tiếp theo sẽ mở ngày mai. Ngày thu dự kiến giữ nguyên.'
                    : 'Hoàn thành giai đoạn cuối? Sau khi xác nhận, bạn không thể báo sự cố mới cho đợt này.');
            BO.confirm(step.name, notice, btn.textContent, () => CT.act(path, { action }, load));
        };
        if (active && !open && d.harvests?.length) BO.actions.querySelector('[data-q="2"]').textContent = 'Đề xuất đợt thu tiếp theo';
        if (active && !waiting && !open && !d.harvests?.length && d.expected_harvest_date > BO.today()) {
            BO.app.insertAdjacentHTML('afterbegin', '<p class="small">Chưa đến ngày thu dự kiến. Kiểm tra giai đoạn thực tế trước khi đề xuất.</p>');
        }
    });
    const quick = [['Ghi nhật ký', CT.diary(id), 'nhat-ky'], ['Báo sự cố', CT.INCIDENT, 'su-co', CT.incidentMap], ['Đề xuất thu hoạch', [], 'de-xuat-thu-hoach']];
    BO.actions.innerHTML = quick.map((q, i) => `<button class="btn btn-outline" type="button" disabled data-q="${i}">${q[0]}</button>`).join(' ');
    BO.actions.onclick = (e) => {
        const q = quick[e.target.closest('[data-q]')?.dataset.q];
        if (q?.[2] === 'nhat-ky') return CT.open('Ghi nhật ký · ' + current.active_stage_name, CT.diary(), 'mua-vu/' + id + '/nhat-ky', { extra: { cycle_stage_id: current.active_stage_id }, done: load });
        if (q?.[2] === 'de-xuat-thu-hoach') {
            if (!current?.harvest_type) return toast('Farm Owner cần bổ sung thông tin giống trước khi đề xuất.', 'error');
            const label = current.harvest_type==='single'?'thu một lần':'thu nhiều lần';
            return BO.confirm('Đề xuất thu hoạch','Gửi đề xuất cho giống '+label+'?', 'Gửi đề xuất',
                () => CT.act('mua-vu/' + id + '/de-xuat-thu-hoach',{},load));
        }
        if (q) CT.open(q[0], q[1], `mua-vu/${id}/${q[2]}`, { done: load, map: q[3] });
    };
    const back = document.createElement('a');
    back.className = 'btn btn-outline';
    back.href = CT.seasonUrl();
    back.textContent = BO.params().get('tu') === 'nhat-ky' ? '← Nhật ký chăm sóc' : '← Danh sách mùa vụ';
    BO.actions.prepend(back);
    load();
} else {
    CT.staffSeasons();
}
})();
