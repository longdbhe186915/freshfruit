'use strict';
(() => {
    const choice = (key, label, options) => BO.select(key, label, options.map(v => [v, v]), '', { placeholder: 'Bỏ qua' });
    const description = (key, label, value) => BO.field(key, label,
        `<textarea class="textarea" id="f-${key}" name="${key}" rows="3" maxlength="1000" required>${esc(value || '')}</textarea>
         <button type="button" class="btn btn-outline btn-sm" data-append="${key}" hidden></button>`);

    async function edit(reload, x = {}) {
        try {
            const types = await BO.get('/api/quan-tri/loai-cay');
            const html = `<div class="stack"><div class="form-grid">
                ${BO.select('plant_type_id', 'Loại cây', types.map(t => [t.id, t.ten]), x.plant_type_id, { attrs: 'required' })}
                ${BO.input('name', 'Tên giống', { value: x.name, attrs: 'required maxlength="150"' })}
                ${BO.input('expected_growth_days', 'Số ngày sinh trưởng', { type: 'number', value: x.expected_growth_days, attrs: 'required min="1" step="1"' })}
                </div>
                <p class="muted small">Chọn thông số để soạn mô tả hoặc nhập trực tiếp. Bạn có thể sửa nội dung trước khi lưu.</p>
                <div class="form-grid">
                ${choice('taste', 'Vị', ['Ngọt thanh', 'Ngọt đậm', 'Chua ngọt', 'Chua nhẹ', 'Chua'])}
                ${choice('color', 'Màu vỏ', ['Xanh', 'Vàng', 'Cam', 'Đỏ', 'Hồng', 'Tím'])}
                ${choice('texture', 'Kết cấu', ['Giòn', 'Mềm', 'Mọng nước', 'Dẻo', 'Chắc thịt'])}
                </div>
                ${description('traits', 'Đặc tính', x.traits)}
                <div class="form-grid">
                ${choice('light', 'Ánh sáng', ['Nắng trực tiếp', 'Ánh sáng tán xạ', 'Bóng râm một phần'])}
                ${choice('water', 'Cách tưới', ['Nhỏ giọt', 'Phun sương', 'Tưới gốc', 'Phun mưa'])}
                ${BO.input('low', 'Nhiệt độ từ (°C)', { type: 'number', attrs: 'step="0.1"' })}
                ${BO.input('high', 'Đến (°C)', { type: 'number', attrs: 'step="0.1"' })}
                </div>
                ${description('suitable_conditions', 'Điều kiện canh tác', x.suitable_conditions)}</div>`;
            const form = BO.form(x.id ? 'Sửa giống' : 'Thêm giống', html, async data => {
                const { plant_type_id, name, expected_growth_days, traits, suitable_conditions } = data;
                await BO.send(CT.api(x.id ? 'giong-cay/' + x.id : 'giong-cay'),
                    { plant_type_id, name, expected_growth_days, traits, suitable_conditions }, x.id ? 'PUT' : 'POST');
                toast('Đã lưu giống cây.');
                reload();
            });
            const fields = form.elements;
            function suggest(key, parts) {
                const area = fields[key], button = form.querySelector('[data-append="' + key + '"]');
                const sentence = parts.filter(Boolean).join(', ').replace(/^./, c => c.toUpperCase());
                const next = sentence ? sentence + '.' : '';
                if (!area.value || area.value === area.dataset.generated) {
                    area.value = next;
                    area.dataset.generated = next;
                }
                button.hidden = !next || area.value.includes(next);
                button.textContent = 'Thêm vào mô tả · ' + next;
                button.onclick = () => {
                    area.value = (area.value.trim() + ' ' + next).trim();
                    button.hidden = true;
                    area.focus();
                };
            }
            form.addEventListener('input', e => {
                if (e.target.tagName === 'TEXTAREA') return;
                const value = k => fields[k].value.toLowerCase();
                const low = value('low'), high = value('high');
                fields.high.min = low;
                suggest('traits', [value('taste') && 'vị ' + value('taste'), value('color') && 'vỏ màu ' + value('color'), value('texture')]);
                const temp = low && high ? low + '–' + high : low ? 'từ ' + low : high ? 'đến ' + high : '';
                suggest('suitable_conditions', [value('light') && 'ưa ' + value('light'),
                    value('water') && 'tưới ' + value('water').replace(/^tưới /, ''), temp && 'nhiệt độ ' + temp + ' °C']);
            });
        } catch (e) { toast(e.message, 'error'); }
    }

    CT.listPage({ path: 'giong-cay', add: ['Thêm giống', edit],
        cols: [['Tên giống', CT.text('name')], ['Đặc tính', CT.text('traits')], ['Số ngày', CT.text('expected_growth_days')],
            ['Điều kiện', CT.text('suitable_conditions')], ['Đang dùng', x => x.is_active ? 'Có' : 'Không']],
        acts: (x, reload) => [['Sửa', () => edit(reload, x)],
            [x.is_active ? 'Ngừng' : 'Kích hoạt', () => CT.act(`giong-cay/${x.id}/trang-thai`, { is_active: !x.is_active }, reload, 'PATCH')]]
    });
})();
