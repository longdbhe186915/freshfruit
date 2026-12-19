'use strict';
(() => {
    const path = 'quy-trinh-canh-tac';
    const guides = ['watering_guide','fertilizing_guide','pest_guide','environment_guide'];

    async function edit(reload, row) {
        const p = row ? await CT.get(path + '/' + row.id) : {};
        const groups = new Set();
        for (const v of await CT.catalog('giong-cay')) {
            const words = v.name.trim().normalize().split(/\s+/);
            words.forEach((_,i) => groups.add(words.slice(0,i+1).join(' ')));
        }
        if (!groups.size) return toast('Cần có giống từ danh mục Nhà vườn trước khi tạo quy trình.', 'error');
        const parts = (p.name || '').split(' · ');
        const group = parts.length > 1 ? parts.shift() : '';
        const form = BO.form(row ? 'Sửa quy trình' : 'Tạo quy trình',
            `<div class="stack">
            ${BO.select('crop_group','Nhóm cây · chọn đủ cụm từ, ví dụ Dưa lưới',[...groups].sort((a,b)=>a.localeCompare(b,'vi')).map(g=>[g,g]),group,{attrs:'required'})}
            ${BO.select('procedure_type','Mục đích',[['initial','Canh tác ban đầu'],['aftercare','Chăm sóc sau thu hoạch']],p.procedure_type,{attrs:'required'})}
            ${BO.input('name', 'Tên quy trình', { value: parts.join(" · "), attrs: 'required maxlength="200"' })}
            ${BO.input('standards_note', 'Tiêu chuẩn áp dụng (nếu có)', { value: p.standards_note, attrs: 'maxlength="1000"' })}
            <div data-stages class="stack"></div>
            <div class="row"><button type="button" class="btn btn-outline" data-add>+ Thêm giai đoạn</button>
            <strong data-total aria-live="polite"></strong></div></div>`, async data => {
                const payload = { name: data.crop_group + " · " + data.name, procedure_type: data.procedure_type,
                    standards_note: data.standards_note, stages: Array.from(list.children, read) };
                const update = !!row;
                await BO.send(CT.api(update ? path + '/' + row.id : path), payload, update ? 'PUT' : 'POST');
                toast('Đã lưu quy trình.');
                reload();
            });
        const list = form.querySelector('[data-stages]');
        function read(box) {
            const stage = {};
            for (const input of box.querySelectorAll('[data-key]')) stage[input.dataset.key] = input.value.trim();
            stage.expected_days = Number(stage.expected_days);
            return stage;
        }
        function refresh() {
            const total = Array.from(list.children).reduce((sum, box) => sum + read(box).expected_days, 0);
            form.querySelector('[data-total]').textContent = total + ' ngày';
        }
        function add(stage = {}) {
            const n = list.children.length + 1;
            const box = document.createElement('section');
            box.className = 'card card-body stack';
            const label = 'Giai đoạn ' + n;
            box.innerHTML = '<strong>' + label + '</strong><div class="form-grid">'
                + BO.input('stage'+n, 'Tên giai đoạn', {value:stage.name, attrs:'required maxlength="150" data-key="name"'})
                + BO.input('days'+n, 'Số ngày', {type:'number',value:stage.expected_days,attrs:'required min="1" step="1" data-key="expected_days"'})
                + '</div>';
            // Giữ các hướng dẫn cũ khi chỉnh quy trình đã lưu.
            for (const [i, key] of guides.entries()) {
                if (i && !stage[key]) continue;
                const name = key + n;
                box.insertAdjacentHTML('beforeend', BO.field(name, i ? 'Hướng dẫn bổ sung ' + i : 'Hướng dẫn thực hiện',
                    '<textarea class="textarea" rows="3" maxlength="1000" id="f-' + name + '" name="' + name + '" data-key="' + key + '">' + esc(stage[key] || '') + '</textarea>'));
            }
            list.append(box);
            refresh();
        }
        (p.stages || [{}]).forEach(s => add(s));
        form.querySelector('[data-add]').onclick = () => add();
        list.oninput = refresh;
    }

    CT.listPage({ path, add: ['Tạo quy trình', reload => edit(reload).catch(e => toast(e.message, 'error'))],
        cols: [['Quy trình', CT.text('name')], ['Mục đích', x => x.procedure_type==='aftercare'?'Chăm sóc sau thu hoạch':'Canh tác ban đầu'], ['Sử dụng', x => Number(x.cycles) ? x.cycles + ' mùa vụ' : Number(x.used) ? 'Đã gắn giống' : 'Chưa áp dụng'], ['Tiêu chuẩn', CT.text('standards_note')]],
        acts: (x, reload) => [['Chi tiết', () => CT.showProcedure(x.id)], ...(Number(x.used) ? [] : [
            ['Sửa', () => edit(reload, x)],
            ['Xóa', () => BO.confirm('Xóa quy trình', 'Xóa quy trình “' + esc(x.name) + '” và các giai đoạn?', 'Xóa',
                () => CT.act(path + '/' + x.id, undefined, reload, 'DELETE'))]
        ])] });
})();
