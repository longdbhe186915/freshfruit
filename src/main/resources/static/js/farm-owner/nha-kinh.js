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
const F = [['code', 'Mã'], ['name', 'Tên'], ['area_m2', 'Diện tích (m²)', 'number'], ['description', 'Mô tả', 'area', true]];
CT.listPage({ path: 'nha-kinh', add: ['Thêm nhà kính', F],
    cols: [['Mã', CT.text('code')], ['Tên', CT.text('name')], ['Diện tích (m²)', CT.text('area_m2')], ['Trạng thái', house]],
    acts: (x, reload) => [['Sửa', () => CT.open('Sửa nhà kính', F, `nha-kinh/${x.id}`, { values: x, method: 'PUT', done: reload })],
        ['Đổi trạng thái', () => CT.open('Trạng thái', [['status_code', 'Trạng thái', [['active', 'Hoạt động'], ['maintenance', 'Bảo trì'], ['inactive', 'Ngừng']]]], `nha-kinh/${x.id}/trang-thai`, { values: x, method: 'PATCH', done: reload })]] });
})();
