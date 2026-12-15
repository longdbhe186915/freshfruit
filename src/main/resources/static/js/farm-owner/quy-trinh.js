'use strict';
(() => {
    const path = 'quy-trinh-canh-tac';
    const guides = [
        ['watering_guide', 'Tưới nước', ['Tưới nhỏ giọt', 'Tưới gốc', 'Phun sương']],
        ['fertilizing_guide', 'Dinh dưỡng', ['Bón lót', 'Bón thúc', 'Theo dõi dinh dưỡng']],
        ['pest_guide', 'Sâu bệnh', ['Kiểm tra lá', 'Kiểm tra bẫy', 'Vệ sinh dụng cụ']],
        ['environment_guide', 'Môi trường', ['Kiểm tra độ ẩm', 'Thông gió', 'Che nắng']]
    ];
    const names = ['Ươm cây', 'Trồng cây', 'Sinh trưởng', 'Ra hoa', 'Đậu quả', 'Nuôi quả', 'Thu hoạch'];
    const choices = (id, items) => `<datalist id="${id}">${BO.options(items.map(v => [v, v]))}</datalist>`;

    async function edit(reload, row) {
        const [types, p] = await Promise.all([BO.get('/api/quan-tri/loai-cay'), row ? CT.get(path + '/' + row.id) : {}]);
        const version = !!Number(row?.used);
        const form = BO.form(version ? 'Tạo phiên bản mới' : row ? 'Sửa quy trình' : 'Tạo quy trình',
            `<div class="stack">
            ${BO.select('plant_type_id', 'Loại cây', types.map(t => [t.id, t.ten]), p.plant_type_id, { attrs: version ? 'disabled' : 'required' })}
            ${BO.input('name', 'Tên quy trình', { value: p.name, attrs: version ? 'readonly' : 'required maxlength="200"' })}
            ${BO.input('standards_note', 'Tiêu chuẩn áp dụng (nếu có)', { value: p.standards_note, attrs: 'maxlength="1000"' })}
            ${choices('stageNames', names)}${guides.map(([key,,items]) => choices(key, items)).join('')}
            <div data-stages class="stack"></div>
            <div class="row"><button type="button" class="btn btn-outline" data-add>+ Thêm giai đoạn</button>
            <strong data-total aria-live="polite"></strong></div></div>`, async data => {
                const payload = { name: data.name, plant_type_id: version ? p.plant_type_id : data.plant_type_id,
                    standards_note: data.standards_note, stages: Array.from(list.children, read) };
                if (version) payload.source_id = row.id;
                const update = row && !version;
                await BO.send(CT.api(update ? path + '/' + row.id : path), payload, update ? 'PUT' : 'POST');
                toast('Đã lưu quy trình.');
                reload();
            });
        const list = form.querySelector('[data-stages]');
        const read = (box, i) => {
            const stage = { seq: i + 1 };
            for (const input of box.querySelectorAll('input')) stage[input.dataset.key] = input.value.trim();
            stage.expected_days = Number(stage.expected_days);
            return stage;
        };
        let serial = 0;
        function refresh() {
            let days = 0;
            Array.from(list.children).forEach((box, i) => {
                box.querySelector('strong').textContent = 'Giai đoạn ' + (i + 1);
                box.querySelector('[data-remove]').disabled = list.children.length === 1;
                days += read(box, i).expected_days;
            });
            form.querySelector('[data-total]').textContent = days + ' ngày';
        }
        function add(stage = {}, after = list.lastElementChild) {
            const box = document.createElement('section');
            box.className = 'card card-body';
            serial++;
            const input = (key, label, attrs, type = 'text') => BO.input(key + serial, label, {
                type, value: stage[key], attrs: 'data-key="' + key + '" ' + attrs
            });
            box.innerHTML = `<div class="row"><strong></strong><button type="button" class="btn btn-sm btn-outline" data-copy>Nhân bản</button>
                <button type="button" class="btn btn-sm btn-ghost" data-remove>Bỏ</button></div>
                <div class="form-grid">${input('name', 'Tên giai đoạn', 'required list="stageNames" maxlength="150"')}
                ${input('expected_days', 'Số ngày', 'required min="1" step="1"', 'number')}
                ${guides.map(([key,label]) => input(key, label, 'list="' + key + '" maxlength="1000"')).join('')}</div>`;
            if (after) after.after(box); else list.append(box);
            box.querySelector('[data-copy]').onclick = () => add(read(box, 0), box);
            box.querySelector('[data-remove]').onclick = () => { box.remove(); refresh(); };
            refresh();
        }
        (p.stages || [{}]).forEach(s => add(s));
        form.querySelector('[data-add]').onclick = () => add();
        list.oninput = refresh;
    }

    CT.listPage({ path, add: ['Tạo quy trình', reload => edit(reload).catch(e => toast(e.message, 'error'))],
        cols: [['Quy trình', CT.text('name')], ['Phiên bản', CT.text('version')], ['Tiêu chuẩn', CT.text('standards_note')]],
        acts: (x, reload) => [[Number(x.used) ? 'Tạo phiên bản mới' : 'Sửa', () => edit(reload, x)]] });
})();
