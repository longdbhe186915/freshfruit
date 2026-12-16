'use strict';
/* field-staff: mua-vu. Dùng shared/canh-tac.js. */
(() => {
const id = BO.params().get('id');
if (id && !/^[1-9]\d*$/.test(id)) {
    BO.app.textContent = 'Mã mùa vụ không hợp lệ.';
    return;
}
if (id) {
    const load = () => BO.view(BO.app, () => CT.get(`mua-vu/${id}/ho-so-canh-tac`), (d) => {
        BO.app.innerHTML = CT.seasonDetail(d);
        const active = ['approved', 'growing', 'harvesting'].includes(d.status_code) && d.progress_status !== 'upcoming';
        for (const btn of BO.actions.querySelectorAll('[data-q]')) btn.hidden = !active;
        if (active && d.expected_harvest_date > BO.today()) {
            BO.app.insertAdjacentHTML('afterbegin', '<p class="small">Chưa đến ngày thu dự kiến. Kiểm tra giai đoạn thực tế trước khi đề xuất.</p>');
        }
    });
    const quick = [['Ghi nhật ký', CT.diary(id), 'nhat-ky', CT.diaryMap], ['Báo sự cố', CT.INCIDENT, 'su-co', CT.incidentMap], ['Đề xuất thu hoạch', CT.PROPOSAL, 'de-xuat-thu-hoach']];
    BO.actions.innerHTML = quick.map((q, i) => `<button class="btn btn-outline" type="button" data-q="${i}">${q[0]}</button>`).join(' ');
    BO.actions.onclick = (e) => {
        const q = quick[e.target.closest('[data-q]')?.dataset.q];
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
