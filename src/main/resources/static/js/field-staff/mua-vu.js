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
    });
    const quick = [['Ghi nhật ký', CT.diary(id), 'nhat-ky', CT.diaryMap], ['Ghi tình trạng', CT.CHECK, 'tinh-trang'], ['Báo sự cố', CT.INCIDENT, 'su-co', CT.incidentMap], ['Đề xuất thu hoạch', CT.PROPOSAL, 'de-xuat-thu-hoach']];
    BO.actions.innerHTML = quick.map((q, i) => `<button class="btn btn-outline" type="button" data-q="${i}">${q[0]}</button>`).join(' ');
    BO.actions.onclick = (e) => {
        const q = quick[e.target.closest('[data-q]')?.dataset.q];
        if (q) CT.open(q[0], q[1], `mua-vu/${id}/${q[2]}`, { done: load, map: q[3] });
    };
    load();
} else {
    CT.listPage({ path: 'mua-vu', cols: [...CT.cycleCols, ['Trạng thái', (x) => CT.badge(x.status_code)]], acts: (x) => [['Chi tiết', () => { location.href = `/field-staff/mua-vu?id=${x.id}`; }]] });
}
})();
