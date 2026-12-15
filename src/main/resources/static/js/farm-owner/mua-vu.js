'use strict';
/* farm-owner: mua-vu. Dùng shared/canh-tac.js. */
(() => {
const id = BO.params().get('id');
if (id && !/^[1-9]\d*$/.test(id)) {
    BO.app.textContent = 'Mã mùa vụ không hợp lệ.';
    return;
}
if (id) {
    const load = () => BO.view(BO.app, () => CT.get(`mua-vu/${id}/ho-so-canh-tac`), (d) => {
        BO.app.innerHTML = CT.seasonDetail(d);
    });
    BO.actions.innerHTML = `<a class="btn btn-primary" href="${CT.api(`mua-vu/${id}/ho-so-canh-tac/xuat-pdf`)}">Bản in hồ sơ</a>`;
    load();
} else {
    async function catalog(path) {
        const rows = [];
        for (let page = 1; ; page++) {
            const { data, meta } = await BO.get(CT.api(path + '?kichThuoc=100&trang=' + page));
            rows.push(...data);
            if (!data.length || rows.length >= meta.tong) return rows;
        }
    }

    async function plan(reload, current = {}) {
        try {
            const [houses, varieties, procedures] = await Promise.all(['nha-kinh', 'giong-cay', 'quy-trinh-canh-tac'].map(catalog));
            const available = houses.filter(h => h.status_code === 'active' && !Number(h.occupied));
            const active = varieties.filter(v => Number(v.is_active));
            const editing = !!current.id;
            if (!available.length) return toast('Không còn nhà kính đang hoạt động và trống.', 'warning');
            const html = `<div class="stack"><div class="form-grid">
                ${BO.select('variety_id', 'Giống cây', active.map(v => [v.id, v.name]), current.variety_id, { attrs: 'required' })}
                ${BO.select('procedure_id', 'Quy trình cùng loại cây', [], '', { attrs: 'required' })}
                ${BO.input('start_date', 'Ngày bắt đầu', { type: 'date', value: current.start_date || BO.today(), attrs: 'required' })}
                ${BO.input('expected_harvest_date', 'Ngày thu dự kiến', { type: 'date', value: current.expected_harvest_date, attrs: 'required' })}
                </div>
                <p class="small muted">Ngày thu gợi ý theo thời gian sinh trưởng của giống. Bạn có thể chỉnh lại.</p>
                <h3>Nhà kính trống</h3>
                <input class="input" type="search" aria-label="Lọc nhà kính" placeholder="Tìm theo mã hoặc tên nhà kính" data-search>
                <p class="small" data-summary aria-live="polite"></p>
                ${available.map(h => {
                    const checked = current.greenhouse_id === h.id;
                    return `<div class="field">
                        <label class="row"><input type="${editing ? 'radio' : 'checkbox'}" name="house" value="${h.id}" ${checked ? 'checked' : ''}>
                        #${h.id} · ${esc(h.code)} · ${esc(h.name)} (${BO.num(h.area_m2)} m²)</label>
                        <div data-house="${h.id}" ${checked ? '' : 'hidden'}><div class="form-grid">
                        ${BO.input('area' + h.id, 'Diện tích trồng (m²)', { type: 'number', value: checked ? current.area_m2 : h.area_m2, attrs: 'required min="0.01" step="0.01" max="' + Number(h.area_m2) + '"' })}
                        ${BO.input('plants' + h.id, 'Số cây dự kiến', { type: 'number', value: checked ? current.planned_plants : '', attrs: 'required min="1" step="1"' })}
                        </div></div></div>`;
                }).join('')}</div>`;
            const form = BO.form(editing ? 'Sửa kế hoạch' : 'Tạo mùa vụ', html, async data => {
                if (data.expected_harvest_date <= data.start_date) {
                    throw Object.assign(new Error('Ngày thu phải sau ngày bắt đầu.'), { status: 400, data: { field: 'expected_harvest_date' } });
                }
                const plans = selected().map(id => ({
                    greenhouse_id: id, area_m2: data['area' + id], planned_plants: data['plants' + id],
                    variety_id: data.variety_id, procedure_id: data.procedure_id,
                    start_date: data.start_date, expected_harvest_date: data.expected_harvest_date
                }));
                if (!plans.length) throw Object.assign(new Error('Chọn ít nhất một nhà kính.'), { status: 400 });
                if (editing) await BO.send(CT.api('mua-vu/' + current.id), plans[0], 'PUT');
                else await BO.send(CT.api('mua-vu/tao-nhieu'), { plans });
                toast(editing ? 'Đã cập nhật kế hoạch.' : 'Đã tạo ' + plans.length + ' kế hoạch.');
                reload();
            });
            const fields = form.elements;
            const selected = () => Array.from(form.querySelectorAll('[name="house"]:checked'), el => el.value);
            const variety = () => active.find(v => String(v.id) === fields.variety_id.value);
            function dates() {
                const start = fields.start_date.valueAsDate;
                const end = fields.expected_harvest_date;
                if (!start) { end.removeAttribute('min'); return; }
                const after = days => new Date(start.getTime() + days * 86400000).toISOString().slice(0, 10);
                end.min = after(1);
                if (!end.value || end.value === end.dataset.suggested) {
                    end.value = variety() ? after(variety().expected_growth_days) : '';
                    end.dataset.suggested = end.value;
                }
            }
            function filterProcedures() {
                const options = procedures.filter(p => p.status_code === 'active' && p.plant_type_id === variety()?.plant_type_id)
                    .map(p => [p.id, p.name + ' · v' + p.version]);
                fields.procedure_id.innerHTML = BO.options(options, current.procedure_id,
                    !variety() ? 'Chọn giống trước' : options.length ? 'Chọn quy trình' : 'Chưa có quy trình phù hợp');
                dates();
            }
            function summary() {
                const ids = new Set(selected());
                let area = 0, count = 0;
                for (const box of form.querySelectorAll('[data-house]')) {
                    box.hidden = !ids.has(box.dataset.house);
                    for (const input of box.querySelectorAll('input')) input.disabled = box.hidden;
                    if (!box.hidden) {
                        area += Number(fields['area' + box.dataset.house].value);
                        count += Number(fields['plants' + box.dataset.house].value);
                    }
                }
                form.querySelector('[data-summary]').textContent = ids.size
                    ? ids.size + ' kế hoạch · ' + BO.num(area) + ' m² · ' + BO.num(count) + ' cây'
                    : editing ? 'Chọn một nhà kính.' : 'Chọn một hoặc nhiều nhà kính. Mỗi nhà có một kế hoạch riêng.';
            }
            form.querySelector('[data-search]').oninput = e => {
                for (const input of form.querySelectorAll('[name="house"]')) {
                    const label = input.closest('label');
                    label.parentElement.hidden = !input.checked && !khopTuKhoa(label.textContent, e.target.value);
                }
            };
            fields.variety_id.onchange = filterProcedures;
            fields.start_date.onchange = dates;
            form.addEventListener('input', summary);
            filterProcedures();
            summary();
        } catch (e) { toast(e.message, 'error'); }
    }

    CT.listPage({ path: 'mua-vu', add: ['Tạo mùa vụ', plan],
        cols: [...CT.cycleCols, ['Trạng thái', x => CT.badge(x.status_code)]],
        acts: (x, reload) => [
            ['Chi tiết', () => { location.href = '/farm-owner/mua-vu?id=' + x.id; }],
            ...(x.status_code === 'planned' ? [
                ['Sửa', () => plan(reload, x)],
                ['Duyệt', () => BO.confirm('Duyệt kế hoạch', 'Duyệt mùa vụ #' + x.id + '?', 'Duyệt', () => CT.act('mua-vu/' + x.id + '/duyet', {}, reload))]
            ] : [])
        ] });
}
})();
