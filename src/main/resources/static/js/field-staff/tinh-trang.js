'use strict';
/* field-staff: tinh-trang. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ bySeason: 'tinh-trang', add: ['Ghi tình trạng', CT.CHECK],
    cols: [['Ngày', CT.date('recorded_at')], ['Sức khỏe', CT.text('health_note')], ['Độ ẩm đất', CT.text('soil_moisture')], ['Môi trường', CT.text('environment_note')]] });
})();
