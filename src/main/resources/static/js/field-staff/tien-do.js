'use strict';
/* field-staff: tiến độ mùa vụ. GET /api/quan-tri/mua-vu/tien-do */
(() => {
CT.listPage({ path: 'mua-vu/tien-do', cols: CT.progressCols, acts: (x) => [['Chi tiết', () => { location.href = `/field-staff/mua-vu?id=${x.id}`; }]] });
})();
