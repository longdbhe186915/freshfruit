'use strict';
(() => {
    const path = 'quy-trinh-canh-tac';
    const guides = [
        ['watering_guide', 'Tưới nước', ['Tưới nhỏ giọt', 'Tưới gốc', 'Phun sương']],
        ['fertilizing_guide', 'Bón phân · tên, liều và chu kỳ', ['Bón lót', 'Bón thúc', 'Theo dõi dinh dưỡng']],
        ['pest_guide', 'Sâu bệnh', ['Kiểm tra lá', 'Kiểm tra bẫy', 'Vệ sinh dụng cụ']],
        ['environment_guide', 'Tỉa lá và môi trường · việc và chu kỳ', ['Tỉa lá già', 'Kiểm tra độ ẩm', 'Thông gió', 'Che nắng']]
    ];
    const actions = ['Tưới nước', 'Bón phân', 'Kiểm tra sâu bệnh', 'Tỉa lá'];
    const names = ['Ươm cây', 'Trồng cây', 'Sinh trưởng', 'Ra hoa', 'Đậu quả', 'Nuôi quả', 'Thu hoạch'];
    const choices = (id, items) => `<datalist id="${id}">${BO.options(items.map(v => [v, v]))}</datalist>`;

    async function edit(reload, row, copy = false) {
        const [types, p] = await Promise.all([BO.get('/api/quan-tri/loai-cay'), row ? CT.get(path + '/' + row.id) : {}]);
        const form = BO.form(row && !copy ? 'Sửa quy trình' : 'Tạo quy trình',
            `<div class="stack">
            ${BO.select('plant_type_id', 'Loại cây', types.map(t => [t.id, t.ten]), p.plant_type_id, { attrs: 'required' })}
            ${BO.input('name', 'Tên quy trình', { value: copy ? p.name + " (bản sao)" : p.name, attrs: 'required maxlength="200"' })}
            ${BO.input('standards_note', 'Tiêu chuẩn áp dụng (nếu có)', { value: p.standards_note, attrs: 'maxlength="1000"' })}
            ${choices('stageNames', names)}${guides.map(([key,,items]) => choices(key, items)).join('')}
            <div data-stages class="stack"></div>
            <div class="row"><button type="button" class="btn btn-outline" data-add>+ Thêm giai đoạn</button>
            <strong data-total aria-live="polite"></strong></div></div>`, async data => {
                for (const box of list.children) {
                    const configured = Array.from(box.querySelectorAll('[data-every]')).filter(input => input.value);
                    const actions = configured.map(input => box.querySelector('[data-action="' + input.dataset.every + '"]').value);
                    if (new Set(actions).size !== actions.length) throw Object.assign(new Error('Mỗi việc chỉ đặt một chu kỳ trong cùng giai đoạn.'), { status: 400 });
                    if (configured.some(input => !Number.isInteger(Number(input.value)))) throw Object.assign(new Error('Chu kỳ phải là số ngày nguyên.'), { status: 400 });
                }
                const payload = { name: data.name, plant_type_id: data.plant_type_id,
                    standards_note: data.standards_note, stages: Array.from(list.children, read) };
                const update = !!row && !copy;
                await BO.send(CT.api(update ? path + '/' + row.id : path), payload, update ? 'PUT' : 'POST');
                toast('Đã lưu quy trình.');
                reload();
            });
        const list = form.querySelector('[data-stages]');
        const read = box => {
            const stage = {};
            for (const input of box.querySelectorAll('[data-key]')) stage[input.dataset.key] = input.value.trim();
            for (const [key] of guides) {
                const interval = box.querySelector('[data-every="' + key + '"]').value;
                const action = box.querySelector('[data-action="' + key + '"]').value;
                if (interval && stage[key]) stage[key] = 'Mỗi ' + interval + ' ngày · ' + action + ' · ' + stage[key];
            }
            stage.expected_days = Number(stage.expected_days);
            return stage;
        };
        let serial = 0;
        function refresh() {
            let days = 0;
            Array.from(list.children).forEach((box, i) => {
                box.querySelector('strong').textContent = 'Giai đoạn ' + (i + 1);
                box.querySelector('[data-remove]').disabled = list.children.length === 1;
                days += read(box).expected_days;
            });
            form.querySelector('[data-total]').textContent = days + ' ngày';
        }
        function add(stage = {}, after = list.lastElementChild) {
            const box = document.createElement('section');
            box.className = 'card card-body';
            serial++;
            const input = (key, label, attrs, type = 'text') => BO.input(key + serial, label, {
                type, value: guides.some(([k]) => k === key) ? CT.parseGuide(stage[key]).detail : stage[key], attrs: 'data-key="' + key + '" ' + attrs
            });
            box.innerHTML = `<div class="row"><strong></strong><button type="button" class="btn btn-sm btn-outline" data-copy>Nhân bản</button>
                <button type="button" class="btn btn-sm btn-ghost" data-remove>Bỏ</button></div>
                <div class="form-grid">${input('name', 'Tên giai đoạn', 'required list="stageNames" maxlength="150"')}
                ${input('expected_days', 'Số ngày', 'required min="1" step="1"', 'number')}
                </div><p class="small muted">Nhập hướng dẫn cụ thể và số ngày mỗi kỳ kiểm tra. Bỏ trống chu kỳ nếu chỉ cần hướng dẫn.</p>
                ${guides.map(([key,label], i) => {
                    const task = CT.parseGuide(stage[key]);
                    return '<div class="form-grid">' + BO.select('action' + i + serial, 'Việc cần làm',
                        [...actions, 'Phun thuốc', 'Tỉa cành', 'Tỉa quả', 'Kiểm tra độ ẩm', 'Thụ phấn', 'Vệ sinh vườn', 'Bao quả', 'Làm cỏ'].map(a => [a, a]),
                        task.action || actions[i], { attrs: 'required data-action="' + key + '"' })
                        + BO.input('every' + i + serial, 'Mỗi bao nhiêu ngày?', { type: 'number', value: task.interval || '',
                            attrs: 'min="1" max="3650" step="1" data-every="' + key + '"' })
                        + input(key, i === 1 ? 'Hướng dẫn · ghi rõ loại phân, liều và đơn vị nếu bón' : 'Hướng dẫn cụ thể', 'list="' + key + '" maxlength="940"') + '</div>';
                }).join('')}`;
            for (const [key] of guides) {
                const frequency = box.querySelector('[data-every="' + key + '"]');
                frequency.oninput = () => { box.querySelector('[data-key="' + key + '"]').required = !!frequency.value; };
                frequency.oninput();
            }
            if (after) after.after(box); else list.append(box);
            box.querySelector('[data-copy]').onclick = () => add(read(box), box);
            box.querySelector('[data-remove]').onclick = () => { box.remove(); refresh(); };
            refresh();
        }
        (p.stages || [{}]).forEach(s => add(s));
        form.querySelector('[data-add]').onclick = () => add();
        list.oninput = refresh;
    }

    CT.listPage({ path, add: ['Tạo quy trình', reload => edit(reload).catch(e => toast(e.message, 'error'))],
        cols: [['Quy trình', CT.text('name')], ['Sử dụng', x => Number(x.cycles) ? x.cycles + ' mùa vụ' : Number(x.used) ? 'Đã gắn giống' : 'Chưa áp dụng'], ['Tiêu chuẩn', CT.text('standards_note')]],
        acts: (x, reload) => [['Chi tiết', () => CT.showProcedure(x.id)], ['Sao chép', () => edit(reload, x, true)], ...(Number(x.used) ? [] : [
            ['Sửa', () => edit(reload, x)],
            ['Xóa', () => BO.confirm('Xóa quy trình', 'Xóa quy trình “' + esc(x.name) + '” và các giai đoạn?', 'Xóa',
                () => CT.act(path + '/' + x.id, undefined, reload, 'DELETE'))]
        ])] });
})();
