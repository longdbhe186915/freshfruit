'use strict';
/* farm-owner: tiến độ mùa vụ. GET /api/quan-tri/mua-vu/tien-do */
(() => {
CT.listPage({ path: 'mua-vu/tien-do', cols: CT.progressCols, acts: (x) => [['Chi tiết', () => { location.href = `/farm-owner/mua-vu?id=${x.id}`; }]] });
})();
