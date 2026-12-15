'use strict';
/* Canh tác: tiện ích chung cho farm-owner và field-staff. API theo docs/api/CRMS-API.md, tên trường theo docs/DB/database.md.
   Gửi JSON qua BO.send; ảnh tải qua POST /api/tep rồi gửi mảng URL "photos". Nhận {data, meta}. */
const CT = (() => {
    const api = (p) => '/api/quan-tri/' + p;
    const get = async (p) => (await BO.get(api(p))).data;
    const STATUS = { planned: ['Chờ duyệt', 'warning'], approved: ['Đã duyệt', 'info'], growing: ['Đang trồng', 'success'], harvesting: ['Đang thu hoạch', 'info'],
        completed: ['Hoàn thành', ''], cancelled: ['Đã hủy', 'danger'], active: ['Hoạt động', 'success'], maintenance: ['Bảo trì', 'warning'], inactive: ['Ngừng', ''],
        open: ['Mới', 'danger'], handling: ['Đang xử lý', 'warning'], resolved: ['Đã xử lý', 'success'], rejected: ['Từ chối', 'danger'] };
    const badge = (s) => BO.badge(...(STATUS[s] || [s || 'Chờ quyết định', '']));
    const text = (k) => (x) => esc(x[k]);
    const date = (k) => (x) => BO.date(x[k]);

    async function upload(files) {
        const urls = [];
        for (const f of files) {
            const body = new FormData();
            body.append('file', f);
            urls.push((await BO.upload('/api/tep', body)).data.url);
        }
        return urls;
    }
    // Ô nhập [tên, nhãn, kiểu, không bắt buộc]. Kiểu: text|number|date|area|file|[[mã,nhãn]]|hàm trả danh sách.
    async function open(title, fields, path, { values = {}, method = 'POST', extra = {}, map, done } = {}) {
        try {
            const profile = map === diaryMap ? await get(path.replace(/nhat-ky$/, 'ho-so-canh-tac')) : null;
            const html = await Promise.all(fields.map(async ([name, label, type = 'text', optional]) => {
                const value = values[name] ?? '', req = optional ? '' : 'required';
                if (name === 'stage_id' && profile) {
                    return BO.select(name, label, profile.stages.map(s => [s.id, s.name]), profile.stage_id,
                        { placeholder: 'Không gắn giai đoạn' }) + '<p class="small muted" data-guide></p>';
                }
                if (name === 'activities') return '<fieldset class="field"><legend>Việc đã thực hiện</legend><div class="form-grid">'
                    + profile.care_activities.map(a => '<label class="row"><input type="checkbox" name="activities" value="' + esc(a) + '">' + esc(a) + '</label>').join('')
                    + '</div></fieldset>';
                if (typeof type === 'function') type = (await type()).map((i) => [i.id, i.name || i.code || '#' + i.id]);
                if (Array.isArray(type)) return BO.select(name, label, type, value, { attrs: req });
                if (type === 'area') return BO.field(name, label, `<textarea class="textarea" id="f-${name}" name="${name}" ${req}>${esc(value)}</textarea>`);
                if (type === 'file') return BO.field(name, label, `<input class="input" id="f-${name}" name="${name}" type="file" accept="image/*" multiple>`);
                return BO.input(name, label, { type, value, attrs: req + (type === 'number' ? ' min="0" step="any"' : '') });
            }));
            const dialog = BO.form(title, html.join(''), async (data, form) => {
                if (profile) data.activities = new FormData(form).getAll('activities');
                if (form.elements.photos) data.photos = await upload(form.elements.photos.files);
                const body = { ...data, ...extra };
                await BO.send(api(typeof path === 'function' ? path(body) : path), map ? map(body) : body, method);
                toast('Đã lưu.');
                done?.();
            });
            if (profile) {
                const stage = dialog.elements.stage_id;
                stage.onchange = () => {
                    const s = profile.stages.find(item => String(item.id) === stage.value);
                    const guides = s && [s.watering_guide, s.fertilizing_guide, s.pest_guide, s.environment_guide].filter(Boolean);
                    dialog.querySelector('[data-guide]').textContent = guides?.length ? 'Theo quy trình · ' + guides.join(' · ') : '';
                };
                stage.onchange();
            }
        } catch (e) { toast(e.message, 'error'); }
    }
    const act = (path, body, done, method = 'POST') => BO.send(api(path), body, method).then(done);

    // Bảng phân trang ở backend. path là chuỗi, hoặc bySeason: tài nguyên con của mùa vụ được chọn.
    function listPage({ path, bySeason, cols, acts, add, addPath }) {
        BO.app.innerHTML = `<div class="toolbar">${bySeason ? '<select class="select" data-season aria-label="Mùa vụ"></select>' : '<div class="search"><input class="input" type="search" aria-label="Tìm kiếm" placeholder="Tìm kiếm"></div>'}</div>
            <div class="card"><div class="table-wrap"><table class="data-table"><thead><tr>${cols.map((c) => `<th>${c[0]}</th>`).join('')}${acts ? '<th>Thao tác</th>' : ''}</tr></thead><tbody></tbody></table></div><div class="pagination"></div></div>`;
        const body = $('tbody', BO.app), season = $('[data-season]', BO.app), search = $('input[type=search]', BO.app);
        let page = 1, seq = 0, rows = {};
        const target = () => bySeason ? `mua-vu/${season.value}/${bySeason}` : path;
        const message = (m) => { body.innerHTML = `<tr><td colspan="${cols.length + 1}" class="empty-state">${esc(m)}</td></tr>`; };
        async function reload() {
            const mine = ++seq;
            if (bySeason && !season.value) return message('Chọn mùa vụ.');
            message('Đang tải...');
            try {
                const q = new URLSearchParams({ trang: page, kichThuoc: 10, tuKhoa: search?.value || '' });
                const { data, meta } = await BO.get(api(`${target()}?${q}`));
                if (mine !== seq) return;
                rows = {};
                body.innerHTML = data.map((x) => {
                    rows[x.id] = acts?.(x, reload) || [];
                    return `<tr>${cols.map((c) => `<td>${c[1](x) ?? ''}</td>`).join('')}${acts ? `<td class="cell-actions">${rows[x.id].map((a, i) => BO.button('run', a[0], `${x.id}:${i}`)).join(' ')}</td>` : ''}</tr>`;
                }).join('');
                if (!data.length) message('Không có dữ liệu.');
                renderPagination($('.pagination', BO.app), page, Math.ceil((meta?.tong || 0) / 10), (p) => { page = p; reload(); });
            } catch (e) { if (mine === seq) message(e.message); }
        }
        BO.on(BO.app, { run: (key) => { const [id, i] = key.split(':'); return rows[id][i][1](); } });
        search?.addEventListener('change', () => { page = 1; reload(); });
        if (season) {
            season.addEventListener('change', () => { page = 1; reload(); });
            get('mua-vu?kichThuoc=100').then((s) => { season.innerHTML = BO.options(s.map((i) => [i.id, `#${i.id} ${i.greenhouse_name || ''}`]), '', 'Chọn mùa vụ'); reload(); }).catch((e) => message(e.message));
        } else reload();
        if (add) {
            BO.actions.innerHTML = `<button class="btn btn-primary" type="button">${add[0]}</button>`;
            BO.actions.onclick = (e) => {
                if (!e.target.closest('button')) return;
                if (bySeason && !season.value) return toast('Chọn mùa vụ trước.', 'warning');
                if (typeof add[1] === 'function' && !bySeason) return add[1](reload);
                open(add[0], typeof add[1] === 'function' ? add[1](season?.value) : add[1], addPath || target(), { map: add[2], done: reload });
            };
        }
    }

    const cycleCols = [['Mùa vụ', (x) => '#' + esc(x.id)], ['Nhà kính', text('greenhouse_name')], ['Giống cây', text('variety_name')], ['Bắt đầu', date('start_date')], ['Thu dự kiến', date('expected_harvest_date')]];
    const health = {
        unknown: ['Chưa đủ nhật ký', 'warning'], stale: ['Cần cập nhật nhật ký', 'warning'],
        late: ['Quá hạn thu hoạch', 'danger'], early: ['Sớm hơn dự kiến', 'info'],
        behind: ['Chậm hơn dự kiến', 'warning'], ok: ['Đúng giai đoạn', 'success'], upcoming: ['Chưa đến ngày trồng', '']
    };
    const alert_ = (x) => health[x.progress_status] ? ' ' + BO.badge(...health[x.progress_status]) : '';
    const actual = (x) => x.stage_name ? esc(x.stage_name) + '<br><small>' + BO.date(x.last_record) + '</small>' : 'Chưa ghi nhận';
    const progressCols = [...cycleCols, ['Thực tế gần nhất', actual], ['Dự kiến hôm nay', (x) => esc(x.expected_stage || '—')],
        ['Tình trạng', (x) => badge(x.status_code) + alert_(x)]];
    // Chi tiết mùa vụ. records.record_type_code: log | condition | incident | incident_action (docs/DB/database.md).
    function seasonDetail(d) {
        const card = (title, html) => `<div class="card"><div class="card-header"><h3>${title}</h3></div><div class="card-body">${html}</div></div>`;
        const records = (d.records || []);
        const list = (items, line) => items.length ? `<ul class="timeline">${items.map((r) => `<li><strong>${BO.date(r.recorded_at)}</strong> ${line(r)}
            ${(r.photos || []).map((u, i) => `<a href="${esc(u)}" target="_blank" rel="noopener">Ảnh ${i + 1}</a>`).join(' ')}</li>`).join('')}</ul>` : '<p class="muted">Chưa có dữ liệu.</p>';
        const of = (...types) => records.filter((r) => types.includes(r.record_type_code));
        const join = (...parts) => parts.filter(Boolean).map(esc).join('. ');
        const info = [['Nhà kính', esc(d.greenhouse_name)], ['Giống cây', esc(d.variety_name)], ['Thời gian', `${BO.date(d.start_date)} đến ${BO.date(d.expected_harvest_date)}`],
            ['Diện tích', `${BO.num(d.area_m2)} m²`], ['Số cây dự kiến', BO.num(d.planned_plants)], ['Thực tế gần nhất', actual(d)], ['Dự kiến hôm nay', esc(d.expected_stage || '—')],
            ['Đề xuất thu hoạch', esc(d.proposal_note || 'Chưa có đề xuất')], ['Tiêu chuẩn canh tác', esc(d.standards_note)]];
        return `<div class="stack">
            ${card(`Mùa vụ #${esc(d.id)} ${badge(d.status_code)}${alert_(d)}`, `<div class="summary-list">${info.map(([l, v]) => `<div class="summary-row"><span class="muted">${l}</span><span>${v}</span></div>`).join('')}</div>`)}
            ${card('Lịch giai đoạn', '<ol class="timeline">' + d.stages.map(s => {
                const log = records.find(r => r.record_type_code === 'log' && r.stage_id === s.id);
                return `<li><strong>${esc(s.name)}</strong> · ${BO.date(s.from)} – ${BO.date(s.to)}<br>
                    <small>${log ? 'Ghi nhận gần nhất ' + BO.date(log.recorded_at) : 'Chưa có nhật ký'}</small></li>`;
            }).join('') + '</ol>')}
            ${card('Nhật ký canh tác', list(of('log'), (r) => join(r.stage_name, r.note)))}
            ${card('Tình trạng và sâu bệnh', list(records.filter((r) => r.record_type_code === 'condition' || r.pest_note), (r) => join(r.health_note, r.soil_moisture != null ? 'Độ ẩm đất ' + r.soil_moisture + '%' : '', r.pest_note, r.environment_note)))}
            ${card('Sự cố và lịch sử xử lý', list(of('incident', 'incident_action'), (r) => join(r.note) + (r.incident_status_code ? ' ' + badge(r.incident_status_code) : '')))}
            ${card('Phân bón, thuốc bảo vệ thực vật đã dùng', list(records.filter((r) => r.inputs_used), (r) => join(r.inputs_used)))}</div>`;
    }
    // Giai đoạn lấy từ hồ sơ mùa vụ (stages của quy trình đang áp dụng).
    const diary = () => [['stage_id', 'Giai đoạn thực tế', 'select', true],
        ['activities', 'Việc đã thực hiện'], ['note', 'Ghi chú nội bộ', 'area', true], ['inputs_used', 'Phân bón, thuốc đã dùng', 'text', true], ['pest_note', 'Sâu bệnh', 'text', true], ['photos', 'Hình ảnh', 'file', true]];
    const diaryMap = (b) => ({ ...b, stage_id: b.stage_id || null });
    const CHECK = [['health_note', 'Sức khỏe cây', ['Khỏe mạnh', 'Cần theo dõi', 'Có dấu hiệu bất thường'].map(v => [v, v])], ['soil_moisture', 'Độ ẩm đất (%)', 'number', true], ['pest_note', 'Sâu bệnh', 'text', true], ['environment_note', 'Môi trường', 'text', true], ['note', 'Ghi chú', 'area', true], ['photos', 'Hình ảnh', 'file', true]];
    // Database không có cột loại sự cố nên loại được ghép vào đầu note.
    const INCIDENT = [['kind', 'Loại sự cố', ['Sâu bệnh', 'Cây chết', 'Thiếu nước', 'Môi trường không phù hợp', 'Khác'].map((k) => [k, k])], ['severity', 'Mức độ', ['Nhẹ', 'Trung bình', 'Nghiêm trọng'].map(k => [k, k])], ['note', 'Mô tả bổ sung', 'area', true], ['photos', 'Hình ảnh', 'file', true]];
    const incidentMap = ({ kind, severity, crop_cycle_id, ...b }) => ({ ...b, note: `[${severity}] [${kind}] ${b.note || ''}` });

    async function lotDetail(x) {
        try {
            const lot = await get(`lo-thu-hoach/${x.id}`);
            const rows = [['Mã lô', lot.lot_code], ['Sản phẩm', lot.product_name], ['Mùa vụ', lot.crop_cycle_id && '#' + lot.crop_cycle_id], ['Ngày thu', BO.date(lot.harvested_on)],
                ['Kg thu hoạch', lot.quantity_kg], ['Kg đạt', lot.accepted_kg], ['Trạng thái', lot.status_code], ['Mã QR', lot.qr_code]];
            BO.modal('Lô ' + esc(lot.lot_code), `<div class="summary-list">${rows.map(([l, v]) => `<div class="summary-row"><span class="muted">${l}</span><span>${esc(v)}</span></div>`).join('')}</div>
                
                <ul class="timeline">${(lot.history || []).map((h) => `<li>${BO.date(h.recorded_at)} ${esc(h.note)}</li>`).join('')}</ul>`);
        } catch (e) { toast(e.message, 'error'); }
    }
    const lotCols = [['Mã lô', text('lot_code')], ['Sản phẩm', text('product_name')], ['Ngày thu', date('harvested_on')],
        ['Kg thu hoạch', text('quantity_kg')], ['Kg giao', text('handed_kg')], ['Kg đạt', text('accepted_kg')],
        ['Trạng thái', x => {
            if (x.status_code === 'locked') return BO.badge('Đã khóa', 'danger');
            if (x.status_code === 'depleted') return BO.badge('Hết hàng', '');
            if (Number(x.pending_count)) return BO.badge('Chờ nhận kho', 'warning');
            if (Number(x.accepted_kg)) return BO.badge('Đã nhận đạt', 'success');
            return Number(x.handed_kg) ? BO.badge('Chưa có kg đạt', 'danger') : BO.badge('Chờ bàn giao', 'info');
        }]];
    const PROPOSAL = [['note', 'Lý do đề xuất', ['Quả đã chín', 'Đã đến kỳ thu hoạch', 'Thu hoạch từng đợt', 'Thu hoạch đợt cuối'].map(v => [v, v])]];

    return { api, get, badge, text, date, open, act, listPage, cycleCols, progressCols, seasonDetail, diary, diaryMap, CHECK, INCIDENT, incidentMap, lotCols, lotDetail, PROPOSAL };
})();
