'use strict';
(() => {
    async function edit(reload, x = {}) {
        try {
            const [types, procedures] = await Promise.all([BO.get('/api/quan-tri/loai-cay'), CT.catalog('quy-trinh-canh-tac')]);
            const html = `<div class="stack"><div class="form-grid">
                ${BO.select('plant_type_id', 'Loại cây', types.map(t => [t.id, t.ten]), x.plant_type_id, { attrs: 'required' })}
                ${BO.input('name', 'Tên giống', { value: x.name, attrs: 'required maxlength="150"' })}
                ${BO.input('expected_growth_days', 'Số ngày sinh trưởng', { type: 'number', value: x.expected_growth_days, attrs: 'required min="1" step="1"' })}
                ${BO.input('density', 'Mật độ (cây/m²)', { type: 'number', value: x.density, attrs: 'required min="0.0001" step="0.0001"' })}
                </div>
                ${BO.select('procedure_id', 'Quy trình mặc định', [], x.procedure_id, { hint: 'Có thể đổi khi lập mùa vụ.' })}
                ${BO.field('traits', 'Mô tả giống', '<textarea class="textarea" name="traits" required rows="4" maxlength="1000">' + esc(x.traits || '') + '</textarea>')}</div>`;
            const form = BO.form(x.id ? 'Sửa giống' : 'Thêm giống', html, async data => {
                const { plant_type_id, name, expected_growth_days, traits } = data;
                await BO.send(CT.api(x.id ? 'giong-cay/' + x.id : 'giong-cay'),
                    { plant_type_id, name, expected_growth_days, traits, suitable_conditions: x.suitable_conditions || '', density: data.density, procedure_id: data.procedure_id || null }, x.id ? 'PUT' : 'POST');
                toast('Đã lưu giống cây.');
                reload();
            });
            const fields = form.elements;
            fields.plant_type_id.onchange = () => {
                const options = procedures.filter(p => p.status_code === 'active' && String(p.plant_type_id) === fields.plant_type_id.value);
                fields.procedure_id.innerHTML = BO.options(options.map(p => [p.id, p.name]), x.procedure_id, 'Chưa chọn');
            };
            fields.plant_type_id.onchange();
        } catch (e) { toast(e.message, 'error'); }
    }

    CT.listPage({ path: 'giong-cay', add: ['Thêm giống', edit],
        cols: [['Tên giống', CT.text('name')], ['Mật độ (cây/m²)', x => esc(x.density || 'Chưa có')], ['Quy trình', x => esc(x.procedure_name || 'Chưa chọn')], ['Số ngày', CT.text('expected_growth_days')],
            ['Mô tả', CT.text('traits')], ['Đang dùng', x => x.is_active ? 'Có' : 'Không']],
        acts: (x, reload) => [['Chi tiết', () => BO.modal(x.name,
            '<h3>Mô tả giống</h3><p>' + esc(x.traits) + (x.suitable_conditions ? '</p><h3>Điều kiện đã lưu</h3><p>' + esc(x.suitable_conditions) : '')
            + '</p><h3>Quy trình mặc định</h3><p>' + esc(x.procedure_name || 'Chưa chọn') + '</p>')],
            ...(x.procedure_id ? [['Xem quy trình', () => CT.showProcedure(x.procedure_id)]] : []), ['Sửa', () => edit(reload, x)],
            [x.is_active ? 'Ngừng' : 'Kích hoạt', () => CT.act(`giong-cay/${x.id}/trang-thai`, { is_active: !x.is_active }, reload, 'PATCH')]]
    });
})();
