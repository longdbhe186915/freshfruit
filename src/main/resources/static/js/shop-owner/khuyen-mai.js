'use strict';

(() => {
    const url = '/api/quan-tri/khuyen-mai';
    const occasions = ['Tết', '8/3', '30/4', '1/5', '2/9', 'Trung thu', '20/10', 'Giáng sinh'];
    const states = {
        active: ['Đang diễn ra', 'success'],
        scheduled: ['Sắp diễn ra', 'info'],
        ended: ['Đã kết thúc', '']
    };
    const instant = value => Date.parse(value + '+07:00');
    const validWindow = (from, until) => from < until && until > Date.now();
    const displayTime = value => esc(BO.date(value) + ' ' + value.slice(11, 16));
    const price = value => value == null ? '—' : money(value);
    const state = e => Date.now() >= instant(e.ket_thuc) ? 'ended'
        : Date.now() < instant(e.bat_dau) ? 'scheduled' : 'active';
    const byId = id => catalog.get(id);
    let catalog = new Map();

    BO.actions.innerHTML = '<button type="button" class="btn btn-primary" data-act="create" disabled>Tạo khuyến mãi</button>';
    const create = $('[data-act="create"]', BO.actions);

    async function load() {
        create.disabled = true;
        const page = await BO.get(url);
        catalog = new Map(page.bien_the.map(v => [v.id, v]));
        const events = page.su_kien;
        for (const event of events) {
            event.ten ||= 'Khuyến mãi · ' + byId(event.bien_the[0].id).sku;
        }
        const changes = events.filter(e => state(e) !== 'ended').map(e => ({
            ket_thuc_khuyen_mai: (state(e) === 'active' ? e.ket_thuc : e.bat_dau) + '+07:00'
        }));
        schedulePriceRefresh(changes, () => list.reload());
        create.disabled = false;
        const order = Object.keys(states);
        return events.sort((a, b) => order.indexOf(state(a)) - order.indexOf(state(b))
            || (state(a) === 'ended' ? instant(b.ket_thuc) - instant(a.ket_thuc) : instant(a.bat_dau) - instant(b.bat_dau)));
    }

    function row(e) {
        const status = state(e);
        const actions = status === 'active'
            ? BO.button('time', 'Sửa thời gian', e.id) + BO.button('end', 'Kết thúc sớm', e.id)
            : status === 'scheduled' ? BO.button('edit', 'Sửa', e.id) + BO.button('remove', 'Xóa', e.id, 'danger') : '';
        const items = e.bien_the.map(item => {
            const v = byId(item.id);
            return `<div class="promo-line">
                <div><strong>${esc(v.ten)}</strong><div class="muted small">${esc(v.quy_cach)} · ${esc(v.sku)}</div></div>
                <div><span>Giá gốc</span>${price(v.gia_goc)}</div>
                <div><span>Đang bán</span><strong>${price(v.gia_dang_ban)}</strong></div>
                <div><span>Giảm</span>${money(item.so_tien_giam)}</div>
            </div>`;
        });
        return `<tr><td><strong>${esc(e.ten)}</strong><div class="muted small">${items.length} biến thể</div>
                ${BO.badge(...states[status])}</td>
            <td>${displayTime(e.bat_dau)}<br>đến ${displayTime(e.ket_thuc)}
                ${e.ket_thuc_du_kien ? '<br><small class="muted">Dự kiến đến ' + displayTime(e.ket_thuc_du_kien) + '</small>' : ''}</td>
            <td>${items[0]}${items.length > 1 ? `<details><summary>Xem thêm ${items.length - 1} biến thể</summary>${items.slice(1).join('')}</details>` : ''}</td>
            <td><div class="cell-actions">${actions || '<span class="muted">Chỉ xem</span>'}</div></td></tr>`;
    }

    const list = BO.list(BO.app, {
        heads: ['Sự kiện', 'Thời gian', 'Sản phẩm và giá hiện tại', 'Thao tác'],
        load, row, empty: 'Không có sự kiện phù hợp.',
        filters: [
            { name: 'q', html: BO.search('q', 'Tìm sự kiện, sản phẩm, SKU'),
                test: (e, q) => khopTuKhoa(e.ten, q) || e.bien_the.some(({ id }) =>
                    khopTuKhoa(byId(id).ten, q) || khopTuKhoa(byId(id).sku, q)) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái',
                Object.entries(states).map(([key, [name]]) => [key, name])), test: (e, s) => state(e) === s }
        ]
    });

    function conflicts(from, until, self) {
        const blocked = new Set();
        for (const e of list.all()) {
            if (e.id === self || instant(e.bat_dau) >= until || instant(e.ket_thuc) <= from
                    || instant(e.bat_dau) >= instant(e.ket_thuc)) continue;
            e.bien_the.forEach(({ id }) => blocked.add(byId(id).san_pham_id));
        }
        return blocked;
    }

    function timeFields(event) {
        return `${BO.input('bat_dau', 'Bắt đầu', { type: 'datetime-local', value: event?.bat_dau ?? '', attrs: 'required' })}
            ${BO.input('ket_thuc', 'Kết thúc', { type: 'datetime-local', value: event?.ket_thuc ?? '', attrs: 'required' })}`;
    }

    function fail(message) {
        throw Object.assign(new Error(message), { status: 400 });
    }

    function editor(event) {
        if (event && state(event) !== 'scheduled') return list.reload();
        const chosen = new Map((event?.bien_the || []).map(item =>
            [item.id, item.so_tien_giam === event.so_tien_giam ? '' : String(item.so_tien_giam)]));
        const groups = new Set(Array.from(chosen.keys(), id => fruitGroup(byId(id).ten)));
        const preset = occasions.includes(event?.ten) ? event.ten : '';
        const form = BO.form(event ? 'Sửa khuyến mãi' : 'Tạo khuyến mãi', `
            <div class="form-grid">
                ${BO.select('dip', 'Sự kiện', occasions.map(name => [name, name]), preset, {placeholder: 'Tự đặt tên'})}
                ${BO.input('ten', 'Tên sự kiện', {value: event?.ten || '', attrs: 'required maxlength="100"'})}
                ${timeFields(event)}
                ${BO.input('so_tien_giam', 'Mức giảm chung (đ)', {type: 'number', value: event?.so_tien_giam ?? '',
                    attrs: 'required min="1" step="1"', hint: 'Có thể đặt mức riêng cho từng biến thể.'})}
                <div class="promo-count" aria-live="polite"></div>
            </div>
            <fieldset class="promo-fruits">
                <legend>Loại quả</legend>
                <label class="promo-all" hidden><input type="checkbox" data-select-all>Chọn tất cả <span data-total></span></label>
                <div class="check-row" data-fruits></div>
            </fieldset>
            <p class="small muted" data-note role="status"></p>
            <label class="promo-subset" hidden><input type="checkbox" data-select-visible> Chọn tất cả biến thể đang hiển thị</label>
            <div data-products></div>`, async values => {
            if (!validWindow(instant(values.bat_dau), instant(values.ket_thuc)))
                fail('Giờ kết thúc phải sau giờ bắt đầu và sau hiện tại.');
            if (!chosen.size) fail('Chọn ít nhất một biến thể đủ điều kiện.');
            const common = Number(values.so_tien_giam);
            const items = Array.from(chosen, ([id, amount]) => {
                const v = byId(id);
                const discount = amount === '' ? common : Number(amount);
                if (!Number.isInteger(discount) || discount < 1 || discount > v.gia_goc)
                    fail(`${v.ten} ${v.quy_cach} cần mức giảm từ 1 đ đến ${money(v.gia_goc)}.`);
                return amount === '' ? {id} : {id, so_tien_giam: discount};
            });
            await BO.send(event ? url + '/' + event.id : url, {
                ten: values.ten, bat_dau: values.bat_dau, ket_thuc: values.ket_thuc,
                so_tien_giam: common, bien_the: items, phien_ban: event?.phien_ban
            }, event ? 'PUT' : 'POST');
            toast('Đã lưu khuyến mãi.');
            list.reload();
        }, {ok: event ? 'Lưu thay đổi' : 'Tạo khuyến mãi'});

        const field = name => $(`[name="${name}"]`, form);
        const fruits = $('[data-fruits]', form);
        const products = $('[data-products]', form);
        const note = $('[data-note]', form);
        const common = field('so_tien_giam');
        const all = $('[data-select-all]', form);
        const visible = $('[data-select-visible]', form);
        let eligible = [];
        let selected = [];
        field('dip').onchange = () => {
            field('ten').value = field('dip').value;
            if (!field('dip').value) field('ten').focus();
        };
        field('ten').oninput = () => { field('dip').value = occasions.includes(field('ten').value) ? field('ten').value : ''; };

        function syncSelection() {
            $('.promo-count', form).textContent = `Đã chọn ${chosen.size} biến thể`;
            for (const [box, rows] of [[all, eligible], [visible, selected]]) {
                const count = rows.filter(v => chosen.has(v.id)).length;
                box.checked = count > 0 && count === rows.length;
                box.indeterminate = count > 0 && count < rows.length;
            }
        }

        function preview() {
            for (const output of $$('[data-preview]', products)) {
                const id = Number(output.dataset.preview);
                const amount = Number(chosen.get(id) || common.value);
                const v = byId(id);
                output.textContent = Number.isInteger(amount) && amount > 0 && amount <= v.gia_goc
                    ? money(v.gia_goc - amount) : amount ? 'Mức giảm sai' : '—';
            }
        }

        function renderProducts() {
            selected = eligible.filter(v => groups.has(fruitGroup(v.ten)));
            $('.promo-subset', form).hidden = !selected.length || selected.length === eligible.length;
            syncSelection();
            products.innerHTML = Array.from(Map.groupBy(selected, v => v.san_pham_id).values(), rows => `
                <section class="promo-product"><h4>${esc(rows[0].ten)}</h4>${rows.map(v => `
                    <div class="promo-choice">
                        <label for="sku-${v.id}"><input type="checkbox" id="sku-${v.id}" data-sku="${v.id}" ${chosen.has(v.id) ? 'checked' : ''}>
                            ${esc(v.quy_cach)} · ${esc(v.sku)}
                            <small class="muted">Hạn ${esc(BO.date(v.han_gan_nhat))} ${v.sap_het_han ? ' · Sắp hết hạn' : ''}</small></label>
                        <div><span>Giá gốc</span>${money(v.gia_goc)}</div>
                        <div><span>Đang bán</span>${money(v.gia_dang_ban)}</div>
                        <div class="field" data-field="giam_${v.id}"><label for="giam-${v.id}">Giảm riêng (đ)</label>
                            <input id="giam-${v.id}" class="input" type="number" data-amount="${v.id}" min="1" step="1"
                                max="${v.gia_goc}" placeholder="Mức chung" value="${esc(chosen.get(v.id) ?? '')}" ${chosen.has(v.id) ? '' : 'disabled'}></div>
                        <div><span>Sau giảm</span><strong data-preview="${v.id}"></strong></div>
                    </div>`).join('')}</section>`).join('');
            preview();
        }

        function filter() {
            const from = instant(field('bat_dau').value), until = instant(field('ket_thuc').value);
            const valid = validWindow(from, until);
            const blocked = conflicts(from, until, event?.id);
            eligible = valid ? [...catalog.values()].filter(v => v.han_gan_nhat && v.gia_goc > 0 && !blocked.has(v.san_pham_id))
                .sort((a,b) => Number(b.sap_het_han) - Number(a.sap_het_han) || a.han_gan_nhat.localeCompare(b.han_gan_nhat)) : [];
            const options = Map.groupBy(eligible, v => fruitGroup(v.ten));
            $('.promo-all', form).hidden = !eligible.length;
            $('[data-total]', form).textContent = `(${eligible.length} biến thể)`;
            let removed = 0;
            if (valid) {
                const allowed = new Set(eligible.map(v => v.id));
                for (const id of chosen.keys()) if (!allowed.has(id)) { chosen.delete(id); removed++; }
                for (const key of groups) if (!options.has(key)) groups.delete(key);
            }
            fruits.innerHTML = Array.from(options, ([key, rows], i) =>
                `<label for="fruit-${i}"><input type="checkbox" id="fruit-${i}" value="${esc(key)}" ${groups.has(key) ? 'checked' : ''}>
                    ${esc(fruitLabel(rows[0].ten))}</label>`).join('');
            note.textContent = !valid ? 'Chọn khoảng thời gian hợp lệ để xem các loại quả có thể giảm giá.'
                : !eligible.length ? 'Không có sản phẩm đủ hàng và không trùng lịch trong khoảng này.'
                : 'Chọn một hoặc nhiều loại quả, sau đó đánh dấu biến thể cần giảm. Sản phẩm trùng lịch được ẩn.';
            if (removed) note.textContent += ` Đã bỏ ${removed} biến thể không còn phù hợp.`;
            renderProducts();
        }
        function selectRows(rows, checked) {
            for (const {id} of rows) {
                if (!checked) chosen.delete(id);
                else if (!chosen.has(id)) chosen.set(id, '');
            }
        }
        all.onchange = () => {
            selectRows(eligible, all.checked);
            groups.clear();
            if (all.checked) for (const v of eligible) groups.add(fruitGroup(v.ten));
            filter();
        };
        visible.onchange = () => {
            selectRows(selected, visible.checked);
            renderProducts();
        };
        fruits.onchange = ({target}) => {
            if (target.checked) groups.add(target.value);
            else {
                groups.delete(target.value);
                for (const id of chosen.keys()) if (fruitGroup(byId(id).ten) === target.value) chosen.delete(id);
            }
            renderProducts();
        };
        products.onchange = ({target}) => {
            if (!target.dataset.sku) return;
            const id = Number(target.dataset.sku);
            const input = $('#giam-' + id, products);
            input.disabled = !target.checked;
            input.value = '';
            if (target.checked) chosen.set(id, '');
            else chosen.delete(id);
            syncSelection();
            preview();
        };
        products.oninput = ({target}) => {
            if (!target.dataset.amount) return;
            chosen.set(Number(target.dataset.amount), target.value);
            preview();
        };
        common.oninput = preview;
        field('bat_dau').onchange = field('ket_thuc').onchange = filter;
        filter();
    }

    function changeTime(e) {
        if (state(e) !== 'active') return list.reload();
        BO.form('Sửa thời gian · ' + e.ten, `<div class="form-grid">${timeFields(e)}</div>
            <p class="muted small">Thời gian mới phải bao gồm hiện tại. Giữ nguyên sản phẩm và mức giảm.</p>`, async values => {
            const from = instant(values.bat_dau), until = instant(values.ket_thuc);
            if (!(from <= Date.now() && Date.now() < until)) fail('Sự kiện phải vẫn đang diễn ra.');
            const blocked = conflicts(from, until, e.id);
            if (e.bien_the.some(({id}) => blocked.has(byId(id).san_pham_id))) fail('Thời gian mới trùng sự kiện khác của sản phẩm.');
            await BO.send(url + '/' + e.id + '/thoi-gian', {...values, phien_ban: e.phien_ban}, 'PATCH');
            toast('Đã cập nhật thời gian.');
            list.reload();
        });
    }

    function confirm(e, finish) {
        if (state(e) !== (finish ? 'active' : 'scheduled')) return list.reload();
        const label = finish ? 'Kết thúc sớm' : 'Xóa sự kiện';
        const endpoint = url + '/' + e.id;
        return BO.confirm(label, `${label} “${e.ten}” cho ${e.bien_the.length} biến thể? Đơn đã đặt giữ nguyên giá.`, label, async () => {
            if (finish) await BO.send(endpoint + '/ket-thuc', {phien_ban: e.phien_ban}, 'POST');
            else await BO.send(endpoint + '?phien_ban=' + encodeURIComponent(e.phien_ban), undefined, 'DELETE');
            toast(finish ? 'Đã kết thúc sự kiện.' : 'Đã xóa sự kiện.');
            list.reload();
        });
    }

    BO.on(BO.actions, { create: () => editor(null) });
    BO.on(BO.app, {
        edit: id => editor(list.find(id)), time: id => changeTime(list.find(id)),
        end: id => confirm(list.find(id), true), remove: id => confirm(list.find(id), false)
    });
})();
