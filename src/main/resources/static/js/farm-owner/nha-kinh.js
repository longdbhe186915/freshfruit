'use strict';
/* farm-owner: nha-kinh. Dùng shared/canh-tac.js. */
(() => {
function house(x) {
    const [color, label] = x.status_code === 'maintenance' ? ['#ab610b', 'Bảo trì']
        : x.status_code !== 'active' ? ['#667085', 'Ngừng hoạt động']
        : Number(x.occupied) ? ['#187448', 'Đang trồng'] : ['#2265ad', 'Còn trống'];
    return `<span class="row"><svg aria-hidden="true" width="34" height="34" viewBox="0 0 32 32" fill="none" stroke="${color}" stroke-width="2" stroke-linejoin="round">
        <path d="M3 14 16 3l13 11v14H3Z" fill="${color}" fill-opacity=".1"/>
        <path d="M3 14h26M10 14v14m12-14v14M16 3v11M16 26v-5m0 2q-4 0-4-4 4 0 4 4Zm0-2q0-4 4-4 0 4-4 4Z"/>
        </svg>${label}</span>`;
}
const F = [['name', 'Tên'], ['area_m2', 'Diện tích (m²)', 'number'], ['description', 'Mô tả', 'area', true]];
CT.listPage({ path: 'nha-kinh', add: ['Thêm nhà kính', F],
    cols: [['Mã', CT.text('code')], ['Tên', x => esc(x.name) + (Number(x.duplicate_name) ? '<br><small>Trùng tên · kiểm tra mã</small>' : '')], ['Diện tích (m²)', CT.text('area_m2')], ['Trạng thái', house], ['Mùa vụ hiện tại', x => x.cycle_id
        ? '<a class="btn btn-outline btn-sm" href="/farm-owner/mua-vu?id=' + x.cycle_id + '">' + esc(x.variety_name) + ' · #' + x.cycle_id + '</a><br>'
            + esc(x.procedure_name) + '<br>' + BO.date(x.start_date) + ' – ' + BO.date(x.expected_harvest_date)
        : x.status_code === 'active' ? '<a href="/farm-owner/mua-vu?nha=' + x.id + '">Lập vụ</a>' : '—'], ['Mô tả', CT.text('description')]],
    acts: (x, reload) => [['Sửa', () => CT.open('Sửa nhà kính · ' + x.code, Number(x.occupied) ? F.filter(a => a[0] !== 'area_m2') : F, `nha-kinh/${x.id}`, { values: x, extra: Number(x.occupied) ? { area_m2: x.area_m2 } : {}, method: 'PUT', done: reload })],
        ...(Number(x.occupied) ? [] : [['Đổi trạng thái', () => CT.open('Trạng thái', [['status_code', 'Trạng thái', [['active', 'Hoạt động'], ['maintenance', 'Bảo trì'], ['inactive', 'Ngừng']]]], `nha-kinh/${x.id}/trang-thai`, { values: x, method: 'PATCH', done: reload })]])] });
})();
