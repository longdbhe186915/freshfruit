'use strict';
/* field-staff: nhat-ky. Dùng shared/canh-tac.js. */
(() => {
CT.listPage({ bySeason: 'nhat-ky', add: ['Ghi nhật ký', CT.diary, CT.diaryMap],
    cols: [['Ngày', CT.date('recorded_at')], ['Giai đoạn', CT.text('stage_name')], ['Hoạt động', CT.text('note')], ['Vật tư', CT.text('inputs_used')], ['Sâu bệnh', CT.text('pest_note')]] });
})();
