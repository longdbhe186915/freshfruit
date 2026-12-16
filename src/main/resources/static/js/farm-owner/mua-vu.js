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
    const back = document.createElement('a');
    back.className = 'btn btn-outline';
    back.href = CT.seasonUrl();
    back.textContent = BO.params().get('tu') === 'nhat-ky' ? '← Nhật ký chăm sóc' : '← Danh sách mùa vụ';
    BO.actions.prepend(back);
    load();
} else {
    async function plan(reload, current = {}) {
        try {
            const [houses, varieties, procedures] = await Promise.all(['nha-kinh', 'giong-cay', 'quy-trinh-canh-tac'].map(CT.catalog));
            const available = houses.filter(h => h.status_code === 'active' && !Number(h.occupied));
            const active = varieties.filter(v => Number(v.is_active));
            const editing = !!current.id;
            if (!available.length) return toast('Không còn nhà kính đang hoạt động và trống.', 'warning');
            const html = `<div class="stack"><div class="form-grid">
                ${BO.select('variety_id', 'Giống cây', active.map(v => [v.id, v.name + (Number(v.density) ? '' : ' · thiếu mật độ')]), current.variety_id, { attrs: 'required' })}
                ${BO.select('procedure_id', 'Quy trình cùng loại cây', [], '', { attrs: 'required' })}
                ${BO.input('start_date', 'Ngày bắt đầu', { type: 'date', value: current.start_date || BO.today(), attrs: 'required' })}
                ${BO.input('expected_harvest_date', 'Ngày thu dự kiến', { type: 'date', value: current.expected_harvest_date, attrs: 'required' })}
                </div>
                <p class="small muted">Ngày thu gợi ý theo quy trình hoặc thời gian sinh trưởng. <strong data-duration></strong></p>
                <div data-seed></div>
                <h3>Nhà kính trống</h3>
                <input class="input" type="search" aria-label="Lọc nhà kính" placeholder="Tìm theo mã hoặc tên nhà kính" data-search>
                <p class="small" data-summary aria-live="polite"></p>
                ${available.map(h => {
                    const checked = current.greenhouse_id === h.id;
                    return `<div class="field">
                        <label class="row"><input type="${editing ? 'radio' : 'checkbox'}" name="house" value="${h.id}" ${checked ? 'checked' : ''}>
                        #${h.id} · ${esc(h.code)} · ${esc(h.name)} (${BO.num(h.area_m2)} m²)</label>
                        ${editing ? '' : '<details data-override hidden><summary>Dùng nguồn hoặc lô giống khác cho nhà này</summary>'
                            + BO.input('supplier_' + h.id, 'Nhà cung cấp riêng', { attrs: 'maxlength="150"' })
                            + BO.input('origin_' + h.id, 'Nơi sản xuất riêng', { attrs: 'maxlength="150"' })
                            + BO.input('lot_' + h.id, 'Mã lô riêng', { attrs: 'maxlength="60"' }) + '</details>'}
                        </div>`;
                }).join('')}</div>`;
            const form = BO.form(editing ? 'Sửa kế hoạch' : 'Tạo mùa vụ', html, async data => {
                if (!Number(variety()?.density)) {
                    throw Object.assign(new Error('Mở Giống cây và bổ sung mật độ cây/m² cho giống này.'), { status: 400, data: { field: 'variety_id' } });
                }
                if (data.expected_harvest_date <= data.start_date) {
                    throw Object.assign(new Error('Ngày thu phải sau ngày bắt đầu.'), { status: 400, data: { field: 'expected_harvest_date' } });
                }
                const plans = selected().map(id => ({
                    greenhouse_id: id,
                    seed_source: data['supplier_' + id] || data['origin_' + id] || data['lot_' + id]
                        ? CT.readSeed({ supplier: data['supplier_' + id] || data.supplier, origin: data['origin_' + id] || data.origin,
                            lot_code: data['lot_' + id] }) : CT.readSeed(data), variety_id: data.variety_id, procedure_id: data.procedure_id,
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
                const days = Number(procedures.find(p => String(p.id) === fields.procedure_id.value)?.days);
                if (!end.value || end.value === end.dataset.suggested) end.value = variety() ? after(days || variety().expected_growth_days) : '';
                form.querySelector('[data-duration]').textContent = days && days !== Number(variety()?.expected_growth_days)
                        ? 'Quy trình ' + days + ' ngày, giống ' + variety().expected_growth_days + ' ngày. Kiểm tra ngày thu dự kiến.' : '';
                end.dataset.suggested = variety() ? after(days || variety().expected_growth_days) : '';
            }
            function filterProcedures() {
                const source = editing && current.variety_id === variety()?.id ? current.seed_source : null;
                form.querySelector("[data-seed]").innerHTML = CT.seedForm(source);
                const options = procedures.filter(p => p.status_code === 'active' && p.plant_type_id === variety()?.plant_type_id)
                    .map(p => [p.id, p.name]);
                fields.procedure_id.innerHTML = BO.options(options, current.variety_id === variety()?.id ? current.procedure_id : variety()?.procedure_id,
                    !variety() ? 'Chọn giống trước' : options.length ? 'Chọn quy trình' : 'Chưa có quy trình phù hợp');
                dates();
            }
            function summary() {
                const ids = new Set(selected());
                for (const box of form.querySelectorAll('[name="house"]')) {
                    const panel = box.parentElement.nextElementSibling;
                    if (panel) panel.hidden = !box.checked;
                }
                const area = available.filter(h => ids.has(String(h.id))).reduce((sum, h) => sum + Number(h.area_m2), 0);
                form.querySelector('[data-summary]').textContent = ids.size
                    ? ids.size + ' kế hoạch · ' + BO.num(area) + ' m² · toàn bộ nhà kính'
                    : editing ? 'Chọn một nhà kính.' : 'Chọn một hoặc nhiều nhà kính. Mỗi nhà có một kế hoạch riêng.';
            }
            form.querySelector('[data-search]').oninput = e => {
                for (const input of form.querySelectorAll('[name="house"]')) {
                    const label = input.closest('label');
                    label.parentElement.hidden = !input.checked && !khopTuKhoa(label.textContent, e.target.value);
                }
            };
            fields.variety_id.onchange = () => {
                for (const input of form.querySelectorAll('[data-override] input')) input.value = '';
                filterProcedures();
            };
            fields.procedure_id.onchange = dates;
            fields.start_date.onchange = dates;
            form.addEventListener('input', summary);
            filterProcedures();
            if (!editing) for (const house of form.querySelectorAll('[name="house"]')) {
                if (house.value === BO.params().get('nha')) house.checked = true;
            }
            summary();
        } catch (e) { toast(e.message, 'error'); }
    }

    CT.listPage({ path: 'mua-vu', all: true, add: ['Tạo mùa vụ', plan],
        cols: [['Duyệt', x => x.status_code === 'planned' ? '<input type="checkbox" aria-label="Duyệt vụ ' + x.id + '" data-approve value="' + x.id + '">' : ''], ...CT.cycleCols, ['Trạng thái', x => CT.seasonBadge(x)
            + (x.status_code === 'planned' && Number(x.overlaps_plan) ? '<br><small>Trùng lịch kế hoạch khác</small>' : '')
            + (x.progress_status === 'late' ? '<br><small>Quá ngày thu dự kiến</small>' : '')]],
        acts: (x, reload) => [
            ['Chi tiết', () => { location.href = CT.seasonUrl(x.id); }],
            ...(['planned', 'approved', 'growing', 'harvesting'].includes(x.status_code) ? [[x.status_code === 'planned' ? 'Hủy kế hoạch' : 'Mất mùa',
                () => CT.closeSeason(x.id, reload, x.status_code === 'planned')]] : []),
            ...(x.status_code === 'planned' ? [
                ['Sửa', () => plan(reload, x)],
                ['Duyệt', () => BO.confirm('Duyệt kế hoạch', 'Duyệt mùa vụ #' + x.id + '?', 'Duyệt', () => CT.act('mua-vu/' + x.id + '/duyet', {}, reload))]
            ] : [])
        ] });
    const bulk = document.createElement('button');
    bulk.className = 'btn btn-outline';
    bulk.textContent = 'Duyệt các vụ đã chọn';
    bulk.onclick = event => {
        event.stopPropagation();
        const ids = Array.from(BO.app.querySelectorAll('[data-approve]:checked'), el => el.value);
        if (!ids.length) return toast('Chọn kế hoạch chờ duyệt.', 'warning');
        BO.confirm('Duyệt ' + ids.length + ' vụ', 'Duyệt cùng lúc các vụ #' + ids.join(', #') + '?', 'Duyệt',
            () => CT.act('mua-vu/duyet-nhieu', { ids }, () => location.reload()));
    };
    BO.actions.append(bulk);
    if (BO.params().get('nha')) plan(() => location.assign(location.pathname));
}
})();
