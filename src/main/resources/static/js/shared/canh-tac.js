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
    const seasonBadge = x => x.care_harvest_id && x.status_code === 'growing' ? BO.badge('Đang chăm sóc sau thu hoạch', 'success')
        : Number(x.lost) && x.status_code === 'cancelled' ? BO.badge('Mất mùa', 'danger') : badge(x.status_code);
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
    function expiry(day, days) {
        const date = new Date(day + 'T00:00:00Z');
        if (!Number.isInteger(+days) || +days < 1) return '';
        date.setUTCDate(date.getUTCDate() + Number(days));
        return Number.isFinite(+date) && date.getUTCFullYear() <= 9999 ? date.toISOString().slice(0,10) : '';
    }

    async function open(title, fields, path, { values = {}, method = 'POST', extra = {}, map, done, batch, confirmMessage } = {}) {
        try {
            const html = await Promise.all(fields.map(async ([name, label, type = 'text', optional]) => {
                const value = values[name] ?? '', req = optional ? '' : 'required';
                if (typeof type === 'function') type = (await type()).map((i) => [i.id, i.name || i.code || '#' + i.id]);
                if (Array.isArray(type)) return BO.select(name, label, type, value, { attrs: req });
                if (type === 'area') return BO.field(name, label, `<textarea class="textarea" id="f-${name}" name="${name}" ${req}>${esc(value)}</textarea>`);
                if (type === 'file') return BO.field(name, label, `<input class="input" id="f-${name}" name="${name}" type="file" accept="image/*" multiple>`);
                if (name === 'shelf_days') return BO.input(name, label, {type, attrs:'required min="1" step="1"'}) + '<output data-expiry></output>';
                return BO.input(name, label, { type, value, attrs: req + (type === 'number' ? ' min="0" step="any"' : '') });
            }));
            const dialog = BO.form(title, html.join(''), async (data, form) => {
                if (form.elements.shelf_days) {
                    data.expires_on = expiry(data.harvested_on, data.shelf_days);
                    if (data.expires_on < BO.today()) throw new Error('Kiểm tra số ngày sử dụng và ngày thu hoạch.');
                    delete data.shelf_days;
                }
                if (form.elements.photos) data.photos = await upload(form.elements.photos.files);
                if (batch) {
                    const entries = [];
                    for (const row of batch) {
                        const photos = await upload(form.elements['photo_' + row.id].files);
                        entries.push({ cycle_id: row.id, diary: { cycle_stage_id: row.stage, note: data.note, photos } });
                    }
                    await BO.send(api('mua-vu/nhat-ky-nhieu'), { entries });
                    return done();
                }
                const body = { ...data, ...extra };
                await BO.send(api(typeof path === 'function' ? path(body) : path), map ? map(body) : body, method);
                toast('Đã lưu.');
                done?.();
            }, {confirmMessage});
            if (extra.cycle_stage_id || batch) dialog.elements.note.maxLength = 1900;
            if (dialog.elements.harvested_on) {
                const day = dialog.elements.harvested_on;
                day.readOnly = true;
                const days = dialog.elements.shelf_days;
                day.onchange = days.oninput = () => {
                    const until = expiry(day.value, days.value);
                    dialog.querySelector('[data-expiry]').textContent = until ? 'Dùng đến ' + BO.date(until) : 'Nhập số ngày nguyên dương kể từ ngày thu hoạch.';
                };
                day.onchange();
            }
        } catch (e) { toast(e.message, 'error'); }
    }
    const act = (path, body, done, method = 'POST') => BO.send(api(path), body, method).then(done);

    function lotStatus(x) {
        if (x.expires_on && x.expires_on < BO.today()) return ['Hết hạn', 'danger'];
        if (x.status_code === 'locked') return ['Đã khóa', 'danger'];
        if (x.status_code === 'depleted') return ['Hết hàng', ''];
        if (x.status_code==='pending_qc' && x.gia_nhap_kg==null && !Number(x.handed_kg)) return ['Chờ chốt giá', 'warning'];
        if (Number(x.pending_count)) return ['Chờ nhận kho', 'warning'];
        if (Number(x.accepted_kg)) return ['Đã nhận đạt', 'success'];
        return Number(x.handed_kg) ? ['Loại toàn bộ', 'danger'] : ['Chờ xác nhận kg đạt', 'info'];
    }

    function filterSpec(path, journal) {
        const cycle = x => x.status_code === 'cancelled' && Number(x.lost) ? 'Mất mùa' : STATUS[x.status_code]?.[0];
        const season = {
            hint: 'Mã vụ, nhà kính, giống, quy trình',
            fields: ['greenhouse_name', 'variety_name', 'procedure_name', 'stage_name', 'expected_stage'],
            date: journal ? 'last_record' : 'start_date', dateLabel: journal ? 'Nhật ký gần nhất' : 'Ngày bắt đầu',
            facets: [['Trạng thái', cycle], ['Nhà kính', x => x.greenhouse_name], ['Giống cây', x => x.variety_name],
                journal ? ['Nhật ký', x => !x.last_record ? 'Chưa ghi' : x.progress_status === 'stale' ? 'Cần cập nhật' : 'Đã ghi']
                    : ['Theo dõi', x => Number(x.overlaps_plan) && x.status_code === 'planned' ? 'Trùng kế hoạch' : health[x.progress_status]?.[0]]],
            harvest: true
        };
        const specs = {
            'nha-kinh': {
                hint: 'Mã, tên nhà kính, cây đang trồng', fields: ['code', 'name', 'description', 'variety_name', 'procedure_name', 'cycle_id'],
                facets: [['Trạng thái', x => x.status_code === 'active' ? Number(x.occupied) ? 'Đang trồng' : 'Còn trống' : STATUS[x.status_code]?.[0]],
                    ['Giống cây', x => x.variety_name]], name: true
            },
            'giong-cay': {
                hint: 'Tên giống, mô tả, quy trình', fields: ['name','product_id','traits','procedure_name','care_name'],
                facets: [['Trạng thái', x => !x.harvest_type?'Chờ bổ sung':Number(x.is_active) ? 'Đang dùng' : 'Đã ngừng'],
                    ['Quy trình', x => x.procedure_name || 'Chưa chọn'], ['Hình thức thu', x => x.harvest_type==='multiple'?'Nhiều lần':x.harvest_type==='single'?'Một lần':'Chờ bổ sung']], name: true
            },
            'quy-trinh-canh-tac': {
                hint: 'Tên quy trình, tiêu chuẩn', fields: ['name', 'standards_note'],
                facets: [['Sử dụng', x => Number(x.cycles) ? 'Đã áp dụng' : Number(x.used) ? 'Đã gắn giống' : 'Chưa áp dụng']], name: true
            },
            'su-co': {
                hint: 'Nhà kính, giống, mã vụ, sự cố', fields: ['greenhouse_code', 'greenhouse_name', 'variety_name', 'crop_cycle_id', 'note'], date: 'recorded_at', dateLabel: 'Ngày báo',
                facets: [['Trạng thái', x => x.cycle_status === 'cancelled' ? 'Đã kết thúc vụ' : STATUS[x.incident_status_code]?.[0]],
                    ['Mức độ', x => /^\[(Nhẹ|Trung bình|Nghiêm trọng)\]/.exec(x.note)?.[1]],
                    ['Theo dõi', x => Number(x.overdue) ? '7 ngày chưa cập nhật' : 'Không quá hạn']]
            },
            'de-xuat-thu-hoach': {
                hint: 'Mã mùa vụ, ghi chú, lý do từ chối', fields: ['crop_cycle_id', 'note', 'decision_reason'], date: 'proposed_at', dateLabel: 'Ngày đề xuất',
                facets: [['Quyết định', x => x.harvest_id ? 'Đã thu hoạch' : x.cycle_status === 'cancelled' ? 'Đã kết thúc vụ'
                    : STATUS[x.decision_code]?.[0] || 'Chờ quyết định'], ['Sự cố', x => Number(x.unresolved) ? 'Chưa xử lý' : 'Không còn sự cố mở']]
            },
            'lo-thu-hoach': {
                hint: 'Mã lô, sản phẩm, mã mùa vụ', fields: ['lot_code', 'product_name', 'crop_cycle_id'], date: 'harvested_on', dateLabel: 'Ngày thu',
                facets: [['Trạng thái', x => lotStatus(x)[0]], ['Sản phẩm', x => x.product_name], ['QR', x => Number(x.is_public_trace) ? 'Đã bật' : 'Chưa bật']]
            }
        };
        return specs[path] || season;
    }

    function filterIndex(spec, data) {
        return data.map(x => {
            const values = spec.facets.map(([, read]) => read(x) || '');
            const terms = [x.id, ...spec.fields.map(k => x[k]), ...values];
            return { x, values, day: String(x[spec.date] || '').slice(0, 10), text: boDau(terms.join(' ')) };
        });
    }

    function filterRows(index, state) {
        const words = boDau(state.q || '').trim().split(/\s+/);
        const rows = index.filter(({ x, values, day, text }) =>
            (!state.from || day >= state.from) && (!state.to || (day && day <= state.to))
            && values.every((v, i) => !state['f' + i] || state['f' + i] === v)
            && words.every(w => /^#\d+$/.test(w) ? String(x.crop_cycle_id ?? x.cycle_id ?? x.id) === w.slice(1) : text.includes(w)));
        const compare = (a, b) => a && b ? a.localeCompare(b) : a ? -1 : b ? 1 : 0;
        if (state.sort === 'az') rows.sort((a, b) => a.x.name.localeCompare(b.x.name, 'vi', { numeric: true }));
        if (state.sort === 'new' || state.sort === 'old') rows.sort((a, b) =>
            a.day && b.day && state.sort === 'new' ? compare(b.day, a.day) : compare(a.day, b.day));
        if (state.sort === 'harvest') rows.sort((a, b) => compare(a.x.expected_harvest_date, b.x.expected_harvest_date));
        if (state.sort === 'id') rows.sort((a, b) => b.x.id - a.x.id);
        return rows.map(row => row.x);
    }

    function excelDialog(path, reload) {
        const help = path === 'quy-trinh-canh-tac' ? 'Tên quy trình viết theo mẫu “Dưa lưới · Trồng vụ hè”. Phần trước dấu · phải là cụm từ đầu tên giống. Điền hai sheet với cùng mã tham chiếu. Đánh số giai đoạn liên tục từ 1.'
            : path === 'mua-vu' ? 'Chọn nhà kính, giống và ngày trồng. Để trống quy trình nếu dùng mặc định của giống.'
            : path === 'giong-cay' ? 'Mẫu có sẵn tối đa 300 giống chờ bổ sung. Giữ nguyên mã và tên sản phẩm, chọn hình thức thu, quy trình ban đầu cùng nhóm cây và thêm quy trình chăm sóc nếu thu nhiều lần. Để trống hình thức thu ở dòng chưa muốn nhập.' : 'Mã nhà kính sẽ được tạo tự động.';
        const m = BO.modal('Nhập từ Excel',
            '<p>' + help + '</p><p>Tệp .xlsx tối đa 2 MB, 300 dòng mỗi sheet. Cột có dấu * là bắt buộc. Không dùng công thức.</p>'
            + '<input class="input" aria-label="Chọn file Excel" type="file" accept=".xlsx"><p role="status"></p>'
            + '<div class="table-wrap" style="max-height:38vh;overflow:auto"></div>',
            '<div class="modal-footer"><button type="button" data-errors hidden class="btn btn-outline">Tải lỗi</button>'
            + '<button type="button" data-submit class="btn btn-primary" disabled>Xem trước</button></div>');
        const input = m.querySelector('input'), status = m.querySelector('[role=status]'), table = m.querySelector('.table-wrap');
        const button = m.querySelector('[data-submit]'), download = m.querySelector('[data-errors]');
        let ready = false;
        input.onchange = () => {
            ready = false;
            table.replaceChildren();
            status.textContent = '';
            download.hidden = true;
            button.textContent = 'Xem trước';
            button.disabled = !input.files.length;
        };
        button.onclick = async () => {
            if (!input.files.length || button.disabled) return;
            const data = new FormData();
            data.append('file', input.files[0]);
            data.append('confirm', String(ready));
            input.disabled = button.disabled = true;
            status.textContent = ready ? 'Đang lưu…' : 'Đang kiểm tra…';
            try {
                const result = (await BO.upload(api('excel-canh-tac/' + path), data)).data;
                const unit = ' bản ghi';
                if (result.saved) {
                    toast('Đã nhập ' + result.count + unit + '.');
                    m.classList.remove('open');
                    reload();
                    return;
                }
                const errors = result.lines.filter(l => l.error);
                ready = !errors.length && result.count > 0;
                button.textContent = ready ? 'Xác nhận lưu ' + result.count + unit : 'Xem trước';
                status.textContent = ready ? 'Kiểm tra danh sách trước khi lưu.' : errors.length + ' lỗi. Chưa lưu dữ liệu, hãy sửa và chọn lại tệp.';
                table.innerHTML = '<table class="table"><thead><tr><th>Sheet và dòng</th><th>Dữ liệu</th><th>Kết quả</th></tr></thead><tbody>'
                    + result.lines.map(l => '<tr><td>' + esc(l.sheet) + ' #' + l.row + '</td><td>' + esc(l.values.join(' · '))
                        + '</td><td class="' + (l.error ? 'text-danger' : '') + '">' + esc(l.error || l.warning || 'Hợp lệ') + '</td></tr>').join('') + '</tbody></table>';
                download.hidden = !errors.length;
                download.onclick = () => {
                    const a = document.createElement('a');
                    a.href = URL.createObjectURL(new Blob(['\uFEFF' + errors.map(l => l.sheet + ' #' + l.row + ' – ' + l.error).join('\n')], { type: 'text/plain;charset=utf-8' }));
                    a.download = 'loi-' + path + '.txt';
                    a.click();
                    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
                };
            } catch (err) {
                ready = false;
                button.textContent = 'Xem trước';
                status.textContent = err.message;
            } finally { input.disabled = button.disabled = false; }
        };
    }

    function listPage({ path, all = false, journal = false, cols, acts, add }) {
        const spec = filterSpec(path, journal);
        const order = [['', 'Mặc định'], ['id', 'Mã mới nhất']];
        if (spec.name) order.push(['az', 'Tên A – Z']);
        if (spec.date) order.push(['new', 'Ngày mới nhất'], ['old', 'Ngày cũ nhất']);
        if (spec.harvest) order.push(['harvest', 'Thu dự kiến sớm nhất']);
        const select = (key, label, options) => `<label>${label}<select class="select" name="${key}">${BO.options(options)}</select></label>`;
        BO.app.innerHTML = `<form class="toolbar farm-search" role="search">
            <label class="search">Tìm kiếm<input class="input" name="q" type="search" autocomplete="off" placeholder="${spec.hint}"></label>
            ${spec.facets.map(([label], i) => select('f' + i, label, [['', 'Tất cả']])).join('')}
            ${spec.date ? '<label>' + spec.dateLabel + ' từ<input class="input" type="date" name="from"></label><label>Đến ngày<input class="input" type="date" name="to"></label>' : ''}
            ${select('sort', 'Sắp xếp', order)}
            <div class="farm-summary"><span data-count role="status" aria-live="polite"></span>
                ${spec.date ? '<div class="farm-period"><button type="button" data-days="1">Hôm nay</button><button type="button" data-days="7">7 ngày qua</button><button type="button" data-days="30">30 ngày qua</button></div>' : ''}
                <button type="button" class="btn btn-ghost btn-sm" data-clear>Xóa bộ lọc</button></div>
            </form><div class="card"><div class="table-wrap"><table class="data-table"><thead><tr>${cols.map(c => '<th>' + c[0] + '</th>').join('')}${acts ? '<th>Thao tác</th>' : ''}</tr></thead><tbody></tbody></table></div><div class="pagination"></div></div>`;
        const form = $('.farm-search', BO.app), body = $('tbody', BO.app), pager = $('.pagination', BO.app);
        const count = $('[data-count]', form), reset = $('[data-clear]', form);
        const keys = ['q', ...spec.facets.map((_, i) => 'f' + i), ...(spec.date ? ['from', 'to'] : []), 'sort'];
        const params = BO.params();
        let page = Math.max(1, parseInt(params.get('trang'), 10) || 1), seq = 0, rows = {}, index = [], ready = false;
        for (const key of keys) form.elements[key].value = params.get(key) || '';
        const message = m => {
            body.innerHTML = `<tr><td colspan="${cols.length + Number(!!acts)}" class="empty-state">${esc(m)}</td></tr>`;
            pager.innerHTML = '';
        };
        function draw() {
            if (!ready) return;
            const state = Object.fromEntries(keys.map(k => [k, form.elements[k].value]));
            if (spec.date) {
                form.elements.from.max = state.to;
                form.elements.to.min = state.from;
            }
            const invalid = state.from && state.to && state.from > state.to;
            const matches = invalid ? [] : filterRows(index, state);
            const pages = all ? 1 : Math.max(1, Math.ceil(matches.length / 10));
            page = Math.min(page, pages);
            const url = new URL(location.href);
            for (const [key, value] of Object.entries({ ...state, trang: page > 1 ? page : '' })) {
                if (value) url.searchParams.set(key, value);
                else url.searchParams.delete(key);
            }
            if (url.href !== location.href) history.replaceState(history.state, '', url);
            reset.disabled = !Object.values(state).some(Boolean);
            count.textContent = invalid ? 'Ngày bắt đầu phải trước hoặc trùng ngày kết thúc.' : matches.length + ' / ' + index.length + ' kết quả';
            count.classList.toggle('text-danger', !!invalid);
            rows = {};
            if (!matches.length) return message(invalid ? 'Kiểm tra khoảng ngày.' : index.length ? 'Không có kết quả. Hãy đổi từ khóa hoặc xóa bộ lọc.' : 'Chưa có dữ liệu.');
            const visible = all ? matches : matches.slice((page - 1) * 10, page * 10);
            body.innerHTML = visible.map(x => {
                rows[x.id] = acts?.(x, reload) || [];
                return `<tr>${cols.map(c => '<td>' + (c[1](x) ?? '') + '</td>').join('')}${acts ? '<td class="cell-actions">' + rows[x.id].map((a, i) => BO.button('run', a[0], x.id + ':' + i)).join(' ') + '</td>' : ''}</tr>`;
            }).join('');
            renderPagination(pager, page, pages, p => { page = p; draw(); });
        }
        async function reload() {
            const mine = ++seq;
            ready = false;
            message('Đang tải...');
            count.textContent = '';
            try {
                const data = await catalog(path);
                if (mine !== seq) return;
                index = filterIndex(spec, data);
                spec.facets.forEach((_, i) => {
                    const key = 'f' + i, el = form.elements[key];
                    const value = params.has(key) ? params.get(key) : el.value;
                    params.delete(key);
                    const values = [...new Set(index.map(r => r.values[i]).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'vi', { numeric: true }));
                    el.innerHTML = BO.options(values.map(v => [v, v]), value, 'Tất cả');
                });
                ready = true;
                draw();
            } catch (e) {
                if (mine !== seq) return;
                message(e.message);
                body.querySelector('td').insertAdjacentHTML('beforeend', ' <button class="btn btn-outline btn-sm" data-retry>Thử lại</button>');
            }
        }
        form.onsubmit = e => e.preventDefault();
        form.onclick = e => {
            const days = Number(e.target.dataset.days);
            if (!days) return;
            const end = BO.today();
            const start = new Date(end + 'T00:00:00Z');
            start.setUTCDate(start.getUTCDate() - days + 1);
            form.elements.from.value = start.toISOString().slice(0, 10);
            form.elements.to.value = end;
            page = 1;
            draw();
        };
        form.oninput = e => { if (e.target.type === 'search' && !e.isComposing) { page = 1; draw(); } };
        form.onchange = e => { if (e.target.type !== 'search') { page = 1; draw(); } };
        reset.onclick = () => {
            for (const key of keys) {
                params.delete(key);
                form.elements[key].value = '';
            }
            page = 1;
            draw();
            form.elements.q.focus();
        };
        BO.on(BO.app, { run: key => { const [id, i] = key.split(':'); return rows[id][i][1](); } });
        body.onclick = e => { if (e.target.closest('[data-retry]')) reload(); };
        reload();
        if (add || path === 'giong-cay') {
            if (add) BO.actions.innerHTML = `<button class="btn btn-primary" type="button">${add[0]}</button>`;
            const kind = path;
            if (document.body?.dataset.page?.startsWith('farm-') && ['nha-kinh','giong-cay','quy-trinh-canh-tac','mua-vu'].includes(kind)) {
                BO.actions.insertAdjacentHTML('beforeend', ' <a class="btn btn-outline" href="' + api('excel-canh-tac/' + kind)
                    + '">Tải mẫu Excel</a> <button type="button" class="btn btn-outline" data-excel>Nhập Excel</button>');
            }
            BO.actions.onclick = (e) => {
                if (e.target.closest('[data-excel]')) return excelDialog(kind, reload);
                if (!add || !e.target.closest('button')) return;
                if (typeof add[1] === 'function') return add[1](reload);
                open(add[0], add[1], path, { map: add[2], done: reload });
            };
        }
    }

    const cycleCols = [['Mùa vụ', (x) => '#' + esc(x.id)], ['Nhà kính', text('greenhouse_name')], ['Giống cây', text('variety_name')], ['Bắt đầu', date('start_date')], ['Thu dự kiến', date('expected_harvest_date')]];
    const health = {
        unknown: ['Chưa đủ nhật ký', 'warning'], stale: ['Cần cập nhật nhật ký', 'warning'],
        late: ['Quá hạn thu hoạch', 'danger'], early: ['Sớm hơn dự kiến', 'info'],
        behind: ['Chậm hơn dự kiến', 'warning'], ok: ['Đúng giai đoạn', 'success'], upcoming: ['Chưa đến ngày trồng', '']
    };
    const alert_ = (x) => x.progress_status === 'unknown' && x.stage_name ? ' ' + BO.badge('Chưa đối chiếu được với lịch', 'info') : health[x.progress_status] ? ' ' + BO.badge(...health[x.progress_status]) : '';
    const actual = (x) => x.stage_name ? esc(x.stage_name) + '<br><small>' + BO.date(x.last_record) + '</small>' : 'Chưa ghi nhận';
    const progressCols = [...cycleCols, ['Thực tế gần nhất', actual], ['Dự kiến hôm nay', (x) => esc(x.expected_stage || '—')],
        ['Tình trạng', (x) => badge(x.status_code) + alert_(x)]];
    function closeSeason(id, reload, future) {
        if (future) return BO.confirm('Hủy kế hoạch #' + id, 'Hủy kế hoạch này và giải phóng nhà kính?', 'Hủy kế hoạch',
            () => act('mua-vu/' + id + '/ket-thuc', {}, reload));
        open('Hủy kế hoạch #' + id,
            [['note', 'Lý do · giải phóng nhà kính và dừng ghi nhận vụ này', 'area'], ['photos', 'Ảnh minh chứng', 'file', true]],
            'mua-vu/' + id + '/ket-thuc', { done: reload });
    }

    function parseGuide(text) {
        const m = /^Mỗi (\d+) ngày · ([^·]+) · (.*)$/u.exec(text);
        return m ? { interval: Number(m[1]), action: m[2], detail: m[3] } : { detail: text || '' };
    }

    function checks(stage, logs, today) {
        return ['watering_guide', 'fertilizing_guide', 'pest_guide', 'environment_guide'].filter(k => stage[k]).map(key => {
            const task = parseGuide(stage[key]);
            let state = '';
            if (logs.some(log => log.stage_id === null && log.stage_name)) {
                state = 'Xem mô tả nhật ký để đối chiếu công việc';
            } else if (task.interval && stage.from && stage.to) {
                const offset = day => Math.floor((Date.parse(String(day).slice(0, 10)) - Date.parse(stage.from)) / 86400000);
                const elapsed = offset(today), last = offset(stage.to);
                const period = Math.floor(Math.min(elapsed, last) / task.interval);
                const done = new Set();
                for (const log of logs) {
                    const line = String(log.note || '').split('\n')[0], day = offset(log.recorded_at);
                    if (day >= 0 && day <= last && line.startsWith('[Chăm sóc] ')
                        && line.slice('[Chăm sóc] '.length).split(', ').includes(task.action)) done.add(Math.floor(day / task.interval));
                }
                const closed = elapsed > last ? period + 1 : period;
                const missing = closed - [...done].filter(p => p < closed).length;
                state = elapsed < 0 ? 'Chưa đến kỳ' : elapsed > last ? 'Đã hết kỳ dự kiến'
                    : 'Kỳ ' + (period + 1) + (done.has(period) ? ' · Đã ghi' : ' · Chưa ghi');
                if (missing > 0) state += ' · Thiếu ' + missing + ' kỳ trước';
            }
            return '<p>' + esc(stage[key]) + (state ? ' <strong>' + esc(state) + '</strong>' : '') + '</p>';
        }).join('');
    }

    async function batchDiary() {
        const selected = Array.from(BO.app.querySelectorAll('[data-diary]:checked'));
        if (!selected.length) return toast('Chọn mùa vụ để ghi chung.', 'warning');
        if (new Set(selected.map(el => el.dataset.group)).size > 1) return toast('Chọn các vụ cùng quy trình và giai đoạn thực tế.', 'warning');
        const rows = selected.map(el => ({ id: el.value, label: el.dataset.label, stage: el.dataset.stage }));
        const fields = diary().filter(([key]) => key !== 'photos');
        for (const row of rows) fields.push(['photo_' + row.id, 'Ảnh trên QR · ' + row.label, 'file', true]);
        await open('Ghi chung ' + rows.length + ' vụ', fields, 'mua-vu/' + rows[0].id + '/nhat-ky',
            { batch: rows, done: () => location.reload() });
    }

    function seasonUrl(id, journal = false) {
        const url = new URL(location.href);
        url.searchParams.delete('nha');
        if (id) {
            url.pathname = url.pathname.replace(/nhat-ky$/, 'mua-vu');
            url.searchParams.set('id', id);
            if (journal) url.searchParams.set('tu', 'nhat-ky');
        } else {
            if (url.searchParams.get('tu') === 'nhat-ky') url.pathname = url.pathname.replace(/mua-vu$/, 'nhat-ky');
            url.searchParams.delete('tu');
            url.searchParams.delete('id');
        }
        return url.pathname + url.search;
    }

    function staffSeasons(journal = false) {
        const writable = x => ['approved', 'growing', 'harvesting'].includes(x.status_code) && x.progress_status !== 'upcoming';
        listPage({ path: 'mua-vu', all: true, journal, add: journal ? ['Ghi chung các vụ đã chọn', batchDiary] : null,
            cols: [...(journal ? [['Chọn', x => writable(x) && x.active_stage_id ? '<input type="checkbox" data-diary data-stage="' + x.active_stage_id + '" data-group="' + x.procedure_id + '-' + esc(x.active_stage_name || '')
                + '" data-label="' + esc(x.greenhouse_name) + ' · #' + x.id + '" aria-label="Chọn vụ ' + x.id + '" value="' + x.id + '">' : '']] : []),
                ...cycleCols, ['Giai đoạn', x => esc(x.active_stage_name || 'Chưa có giai đoạn đang thực hiện')], ['Trạng thái', x => seasonBadge(x) + alert_(x)], ['Nhật ký gần nhất', x => x.last_record ? BO.date(x.last_record) : 'Chưa ghi']],
            acts: (x, reload) => {
                const actions = [['Chi tiết', () => { location.href = seasonUrl(x.id, journal); }]];
                if (journal) actions.unshift(['Xem nhật ký', async () => {
                    const d = await get('mua-vu/' + x.id + '/ho-so-canh-tac');
                    const logs = d.records.filter(r => r.record_type_code === 'log');
                    BO.modal('Nhật ký #' + x.id + ' · ' + x.variety_name, logs.length
                        ? '<ul class="timeline">' + logs.map(r => '<li><strong>' + BO.date(r.recorded_at) + '</strong> '
                            + [r.stage_name, r.note, r.inputs_used, r.pest_note].filter(Boolean).map(esc).join(' · ')
                            + gallery(r.photos) + '</li>').join('') + '</ul>'
                        : '<p>Chưa ghi nhật ký cho vụ này.</p>');
                }]);
                if (writable(x)) {
                    const base = 'mua-vu/' + x.id + '/';
                    const label = ' · ' + x.greenhouse_name + ' · ' + x.variety_name + ' (#' + x.id + ')';
                    if (x.active_stage_id) actions.push(['Ghi nhật ký', () => open('Ghi nhật ký · ' + x.active_stage_name + label, diary(), base + 'nhat-ky', { extra: { cycle_stage_id: x.active_stage_id }, done: reload })]);
                    else actions.push(['Xem giai đoạn', () => { location.href = seasonUrl(x.id, journal); }]);
                    if (Number(x.has_open_stage)) actions.push(
                        ['Báo sự cố', () => open('Báo sự cố' + label, INCIDENT, base + 'su-co', { map: incidentMap, done: reload })]);
                }
                return actions;
            }
        });
    }

    async function catalog(path) {
        const rows = [];
        for (let page = 1; ; page++) {
            const { data, meta } = await BO.get(CT.api(path + '?kichThuoc=100&trang=' + page));
            rows.push(...data);
            if (!data.length || rows.length >= meta.tong) return rows;
        }
    }

    async function showProcedure(id) {
        const p = await get('quy-trinh-canh-tac/' + id);
        const guides = [['watering_guide', 'Hướng dẫn'], ['fertilizing_guide', 'Dinh dưỡng'], ['pest_guide', 'Sâu bệnh'], ['environment_guide', 'Môi trường']];
        const applied = (p.applied || []).map(x => '<a href="/farm-owner/mua-vu?id=' + x.id + '">#' + x.id + ' · ' + esc(x.greenhouse_name) + ' · ' + esc(x.variety_name) + '</a>').join('<br>');
        BO.modal(p.name, (applied ? '<h4>Mùa vụ áp dụng</h4>' + applied : '') + '<p>' + esc(p.standards_note || '') + '</p><ol class="timeline">' + p.stages.map(stage =>
            '<li><strong>' + esc(stage.name) + ' · ' + BO.num(stage.expected_days) + ' ngày</strong>'
            + guides.filter(([key]) => stage[key]).map(([key, label]) => '<p>' + label + ' · ' + esc(stage[key]) + '</p>').join('')
            + '</li>').join('') + '</ol>');
    }

    function gallery(photos) {
        return '<div class="farm-photos">' + (photos || []).filter(url => /^\/uploads\/[\w.-]+$/i.test(url)).map((url, i) =>
            '<button type="button" data-photo><img loading="lazy" src="' + esc(url) + '" alt="Ảnh minh chứng ' + (i + 1) + '"></button>'
        ).join('') + '</div>';
    }

    document.addEventListener('click', event => {
        const photo = event.target.closest('[data-photo]');
        if (!photo) return;
        const dialog = document.createElement('dialog');
        dialog.className = 'farm-photo-view';
        dialog.innerHTML = '<button type="button" class="btn btn-outline">← Quay lại</button>';
        dialog.append(photo.querySelector('img').cloneNode());
        dialog.querySelector('button').onclick = () => dialog.close();
        dialog.onclose = () => { dialog.remove(); photo.focus({ preventScroll: true }); };
        document.body.append(dialog);
        dialog.showModal();
    });

    // Chi tiết mùa vụ. records.record_type_code: log | condition | incident | incident_action (docs/DB/database.md).
    function seasonDetail(d, staff = false) {
        const card = (title, html) => `<div class="card"><div class="card-header"><h3>${title}</h3></div><div class="card-body">${html}</div></div>`;
        const records = (d.records || []);
        const list = (items, line) => items.length ? `<ul class="timeline">${items.map((r) => `<li><strong>${BO.date(r.recorded_at)}</strong> ${line(r)}
            ${gallery(r.photos)}</li>`).join('')}</ul>` : '<p class="muted">Chưa có dữ liệu.</p>';
        const of = (...types) => records.filter((r) => types.includes(r.record_type_code));
        const join = (...parts) => parts.filter(Boolean).map(esc).join('. ');
        const first = d.cycle_stages?.find(s => ['pending','in_progress'].includes(s.status_code));
        const states = { pending: 'Chưa bắt đầu', in_progress: 'Đang thực hiện', completed: 'Đã hoàn thành', skipped: 'Đã bỏ qua', cancelled: 'Đã hủy' };
        function stageHtml(s) {
            const logs = of('log').filter(r => r.cycle_stage_id === s.id);
            const button = (action, label) => '<button type="button" class="btn btn-outline" data-step="' + action + '" data-id="' + s.id + '">' + label + '</button>';
            const controls = staff && s === first && s.status_code === 'in_progress' ? '<div class="toolbar">' + button('log','Ghi nhật ký')
                    + (Number(s.log_count) || logs.length ? button('complete',s.harvest_id ? 'Hoàn thành chăm sóc' : 'Hoàn thành')
                        : '<span class="muted small">Ghi ít nhất một nhật ký cho giai đoạn này để hoàn thành.</span>') + '</div>' : '';
            const dates = s.actual_start_date ? '<p>Thực tế từ ' + BO.date(s.actual_start_date) + (s.actual_end_date ? ' đến ' + BO.date(s.actual_end_date) : '') + '</p>' : '';
            const plan = '<p>Dự kiến ' + BO.date(s.planned_start_date) + ' – ' + BO.date(s.planned_end_date) + '</p>';
            return '<li><strong>' + s.seq + '. ' + esc(s.name) + ' · ' + states[s.status_code] + '</strong>' + plan + dates
                + (s.note ? '<p>' + esc(s.note) + '</p>' : '') + checks(s, logs, BO.today()) + controls
                + '<details' + (s === first ? ' open' : '') + '><summary>Nhật ký (' + logs.length + ')</summary>'
                + list(logs, r => esc(r.note)) + '</details></li>';
        }
        const info = [['Nhà kính', esc(d.greenhouse_name)], ['Giống cây', esc(d.variety_name)], ['Sản phẩm', esc(d.product_name || 'Chưa liên kết')], ['Thời gian', `${BO.date(d.start_date)} đến ${BO.date(d.expected_harvest_date)}`],
            ['Diện tích', `${BO.num(d.area_m2)} m²`], ['Thực tế gần nhất', actual(d)], ['Dự kiến hôm nay', esc(d.expected_stage || '—')],
            ['Quy trình', esc(d.procedure_name)], ['Đề xuất thu hoạch', esc(d.proposal_note || 'Chưa có đề xuất')], ['Tiêu chuẩn canh tác', esc(d.standards_note)]];
        return `<div class="stack">
            ${card(`Mùa vụ #${esc(d.id)} ${seasonBadge(d)}${alert_(d)}`, `<div class="summary-list">${info.map(([l, v]) => `<div class="summary-row"><span class="muted">${l}</span><span>${v}</span></div>`).join('')}</div>`)}
            ${d.cycle_stages?.length ? card('Giai đoạn mùa vụ', '<ol class="timeline">' + d.cycle_stages.map(stageHtml).join('') + '</ol>') : card('Lịch giai đoạn', '<ol class="timeline">' + d.stages.map(s => {
                const logs = of('log').filter(r => r.stage_id === s.id || (!r.stage_id && r.stage_name === s.name));
                const log = logs[0];
                return `<li><strong>${esc(s.name)}</strong> · ${BO.date(s.from)} – ${BO.date(s.to)}<br>
                    <small>${log ? 'Ghi nhận gần nhất ' + BO.date(log.recorded_at) : 'Chưa có nhật ký'}</small>${checks(s, logs, BO.today())}${logs.some(r => r.photos?.length) ? '' : '<small>Chưa có ảnh giai đoạn này</small>'}</li>`;
            }).join('') + '</ol>')}
            ${d.cycle_stages?.length && !of('log').some(r => !r.cycle_stage_id) ? '' : card('Nhật ký canh tác', list(of('log').filter(r => !r.cycle_stage_id), (r) => join(r.stage_name, r.note, r.created_at && r.created_at !== r.recorded_at ? 'Ghi vào hệ thống lúc ' + r.created_at.replace('T', ' ') : '')))}
            ${card('Thu hoạch và nhập kho', list(d.harvests || [], r => join(r.lot_code, 'Thu hoạch ' + BO.kg(r.quantity_kg), 'Kho nhận đạt ' + BO.kg(r.accepted_kg))))}
            ${card('Sự cố và lịch sử xử lý', list(of('incident', 'incident_action'), (r) => join(r.note) + (r.incident_status_code ? ' ' + badge(r.incident_status_code) : '')))}
</div>`;
    }
    const diary = () => [
        ['note', 'Công việc trong ngày, vật tư và liều lượng nếu có · hiển thị trên QR', 'area'],
        ['photos', 'Ảnh công khai trên QR', 'file', true]];
    // Database không có cột loại sự cố nên loại được ghép vào đầu note.
    function incidentLocation(x) {
        const role = location.pathname.startsWith('/field-staff/') ? 'field-staff' : 'farm-owner';
        const house = x.greenhouse_name + (x.greenhouse_code ? ' (' + x.greenhouse_code + ')' : '');
        return '<a href="/' + role + '/mua-vu?id=' + encodeURIComponent(x.crop_cycle_id) + '">'
            + esc(house) + ' · Vụ #' + esc(x.crop_cycle_id) + '</a><div class="muted small">' + esc(x.variety_name) + '</div>';
    }

    async function incidentHistory(id, reload) {
        const incident = await get('su-co/' + id);
        const modal = BO.modal('Lịch sử xử lý', incidentLocation(incident) + '<ul class="timeline">' + incident.history.map((h,i) =>
            '<li><strong>' + (i ? 'Cập nhật' : 'Báo sự cố') + ' · ' + BO.date(h.recorded_at)
            + '</strong><p>' + esc(h.note) + '</p>' + gallery(h.photos) + '</li>').join('') + '</ul>');
        if (!reload || incident.incident_status_code === 'resolved' || incident.cycle_status === 'cancelled') return;
        const body = modal.querySelector('.modal-body');
        if (incident.pending_harvest) {
            body.insertAdjacentHTML('beforeend','<p>Vụ còn <a href="/farm-owner/de-xuat">đề xuất đang chờ hoặc đã duyệt chưa thu</a>. Chỉ có thể từ chối đề xuất đang chờ.</p>');
            return;
        }
        if (!incident.loss_candidate) {
            body.insertAdjacentHTML('beforeend','<p>Cần ảnh minh chứng và sự cố nghiêm trọng hoặc báo cáo không thể khắc phục để xác nhận mất mùa.</p>');
            return;
        }
        body.insertAdjacentHTML('beforeend','<button type="button" class="btn btn-danger" data-loss>Xác nhận mất mùa</button>');
        body.querySelector('[data-loss]').onclick = () => open('Mất mùa · Sự cố #' + id, [['note','Lý do kết thúc vụ','area']],
            'mua-vu/' + incident.crop_cycle_id + '/mat-mua/' + id, {done:reload,
                confirmMessage: () => 'Kết thúc vụ #' + incident.crop_cycle_id + ' và trả nhà kính? Không thể hoàn tác.'});
    }
    const INCIDENT = [['kind', 'Loại sự cố', ['Sâu bệnh', 'Cây chết', 'Thiếu nước', 'Môi trường không phù hợp', 'Khác'].map((k) => [k, k])], ['severity', 'Mức độ', ['Nhẹ', 'Trung bình', 'Nghiêm trọng'].map(k => [k, k])], ['note', 'Mô tả sự cố', 'area', true], ['photos', 'Hình ảnh', 'file', true]];
    const incidentMap = ({ kind, severity, crop_cycle_id, ...b }) => ({ ...b, note: `[${severity}] [${kind}] ${b.note || ''}` });

    async function lotDetail(x) {
        try {
            const lot = await get(`lo-thu-hoach/${x.id}`);
            const rows = [['Mã lô', lot.lot_code], ['Sản phẩm', lot.product_name], ['Mùa vụ', lot.crop_cycle_id && '#' + lot.crop_cycle_id], ['Ngày thu', BO.date(lot.harvested_on)],
                ['Hạn dùng', BO.date(lot.expires_on)], ['Kg thu hoạch', lot.quantity_kg], ['Kg đạt', Number(lot.pending_count) || !Number(lot.handed_kg) ? 'Chưa xác nhận' : lot.accepted_kg], ['Kg loại', Number(lot.pending_count) || !Number(lot.handed_kg) ? 'Chưa xác nhận' : BO.kg(Number(lot.handed_kg) - Number(lot.accepted_kg))], ['Trạng thái', lot.status_code], ['Mã QR', lot.qr_code]];
            BO.modal('Lô ' + esc(lot.lot_code), `<div class="summary-list">${rows.map(([l, v]) => `<div class="summary-row"><span class="muted">${l}</span><span>${esc(v)}</span></div>`).join('')}</div>
                
                <ul class="timeline">${(lot.history || []).map((h) => `<li>${BO.date(h.recorded_at)} ${esc(h.note)}</li>`).join('')}</ul>`);
        } catch (e) { toast(e.message, 'error'); }
    }
    const lotCols = [['Mã lô', text('lot_code')], ['Sản phẩm', text('product_name')], ['Ngày thu', date('harvested_on')],
        ['Kg thu hoạch', text('quantity_kg')], ['Kg đạt', x => Number(x.pending_count) || !Number(x.handed_kg) ? '—' : BO.kg(x.accepted_kg)],
        ['Trạng thái', x => BO.badge(...lotStatus(x))]];
    return { expiry, upload, seasonUrl, filterSpec, filterIndex, filterRows, seasonBadge, checks, parseGuide, closeSeason, staffSeasons, catalog, showProcedure, gallery, api, get, badge, text, date, open, act, listPage, cycleCols, progressCols, seasonDetail, diary, INCIDENT, incidentLocation, incidentHistory, incidentMap, lotCols, lotDetail };
})();
