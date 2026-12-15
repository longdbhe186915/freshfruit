const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');

async function open(page, form, catalog) {
    let add, save, sent;
    const BO = {
        params: () => new URLSearchParams(), today: () => '2026-12-01',
        select: () => '', input: () => '', field: () => '', num: Number,
        options: items => items.map(item => item[1]).join(','),
        get: async url => {
            const data = catalog[url.split('?')[0]] || [];
            return page === 'giong-cay' ? data : { data, meta: { tong: data.length } };
        },
        form(title, html, submit) { save = submit; return form; },
        send(url, data) { sent = { url, data }; }
    };
    const CT = { listPage: config => { add = config.add[1]; }, api: x => x, text: () => '', cycleCols: [] };
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/farm-owner', page + '.js'), 'utf8');
    vm.runInNewContext(source, { BO, CT, esc: String, toast: (msg, type) => { if (type === 'error') throw Error(msg); } });
    await add(() => {});
    return async data => { await save(data); return sent; };
}

test('Soạn mô tả và giữ nguyên phần đã sửa', async () => {
    const fields = {};
    for (const key of ['taste','texture','color','light','water','low','high','traits','suitable_conditions']) {
        fields[key] = { value: '', dataset: {} };
    }
    const form = { elements: fields, addEventListener(k, fn) { this[k] = fn; }, querySelector: () => ({}) };
    const save = await open('giong-cay', form, {});
    fields.taste.value = 'Ngọt thanh';
    fields.low.value = '20';
    fields.high.value = '25';
    form.input({ target: {} });
    assert.equal(fields.traits.value, 'Vị ngọt thanh.');
    assert.equal(fields.suitable_conditions.value, 'Nhiệt độ 20–25 °C.');
    fields.traits.value = 'Mô tả riêng';
    fields.color.value = 'Vàng';
    form.input({ target: {} });
    assert.equal(fields.traits.value, 'Mô tả riêng');
    const result = await save({ traits: fields.traits.value, color: 'Vàng' });
    assert.equal(result.data.traits, 'Mô tả riêng');
    assert.equal('color' in result.data, false);
});

test('Lọc quy trình, gợi ý lịch, gửi một yêu cầu gồm hai kế hoạch độc lập', async () => {
    const fields = { variety_id: { value: '7' }, procedure_id: {}, start_date: { valueAsDate: new Date('2026-12-01') },
        expected_harvest_date: { value: '', dataset: {} } };
    const selected = [{ value: '2' }, { value: '4' }];
    const form = { elements: fields, querySelectorAll: sel => sel.includes(':checked') ? selected : [],
        querySelector: () => ({}), addEventListener() {} };
    const save = await open('mua-vu', form, {
        'nha-kinh': selected.map(h => ({ id: h.value, status_code: 'active' })),
        'giong-cay': [{ id: 7, plant_type_id: 1, is_active: true, expected_growth_days: 40 }],
        'quy-trinh-canh-tac': [1, 2].map(id => ({ id, plant_type_id: id, status_code: 'active', name: 'QT' + id, version: 1 }))
    });
    assert.equal(fields.procedure_id.innerHTML, 'QT1 · v1');
    assert.equal(fields.expected_harvest_date.value, '2027-01-10');
    fields.expected_harvest_date.value = '2027-01-12';
    fields.start_date.onchange();
    assert.equal(fields.expected_harvest_date.value, '2027-01-12');
    const result = await save({ area2: 12, area4: 14, plants2: 80, plants4: 90 });
    assert.equal(result.url, 'mua-vu/tao-nhieu');
    assert.equal(result.data.plans.length, 2);
    assert.equal(result.data.plans[1].planned_plants, 90);
    selected.length = 0;
    await assert.rejects(save({}), /Chọn ít nhất/);
});

function lotActions(actor, lot, BO) {
    let actions;
    const source = file => fs.readFileSync(path.join(__dirname, '../../main/resources/static/js', file + '.js'), 'utf8');
    const CT = { listPage: config => { actions = config.acts; }, get: async () => lot, api: s => s };
    const qr = actor === 'farm-owner' ? source('shared/qrcode') : '';
    vm.runInNewContext(qr + '\n' + source(actor + '/lo-thu-hoach'), {
        BO, CT, toast() {}, URL, esc: String, location: { origin: 'https://freshfruit.example', hostname: 'freshfruit.example' }
    });
    return Object.fromEntries(actions(lot, () => {}));
}

test('Field Staff chọn đúng lần bàn giao và xác nhận kg đạt', async () => {
    const lot = { id: 42, status_code: 'pending_qc', pending_count: 1, history: [
        { id: 5, received_kg: 0 }, { id: 6, handed_kg: 8, received_kg: null, recorded_at: '2026-12-15T10:30' }
    ] };
    let save, request;
    const kg = { validity: { valid: true } };
    const actions = lotActions('field-staff', lot, {
        select: () => '', input: () => '', kg: String,
        form(title, html, submit) {
            save = submit;
            return { elements: { handover: { value: '6' }, received_kg: kg }, querySelector: () => ({}) };
        },
        send(url, body) { request = { url, body }; }
    });
    await actions['Xác nhận kg đạt']();
    assert.equal(kg.max, 8);
    await save({ handover: '6', received_kg: '7.5' });
    assert.equal(request.url, 'ban-giao/6/nhan-kho');
    assert.equal(request.body.received_kg, '7.5');
    assert.equal(actions['Bật QR'], undefined);
});

test('Chủ vườn chỉ có tem khi đã bật QR và lô đạt', () => {
    const lot = { id: 1, lot_code: 'TH-1', status_code: 'pending_qc', qr_code: 'ab-123', accepted_kg: 0 };
    let html;
    const BO = { modal(title, body) { html = body; return { querySelector: () => ({}) }; } };
    assert.equal(lotActions('farm-owner', lot, BO)['Bật QR'], undefined);
    Object.assign(lot, { status_code: 'passed', accepted_kg: 5, is_public_trace: 1 });
    const actions = lotActions('farm-owner', lot, BO);
    assert.equal(actions['Xác nhận kg đạt'], undefined);
    actions['Xem và in QR']();
    assert.match(html, /https:\/\/freshfruit.example\/truy-xuat\/ab-123/);
    assert.match(html, /<path d="M/);
    lot.status_code = 'locked';
    assert.equal(lotActions('farm-owner', lot, BO)['Xem và in QR'], undefined);
});
