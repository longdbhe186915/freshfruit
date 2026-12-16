const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

const SCRIPT = join(__dirname, '../../main/resources/static/js/shop-owner/voucher.js');

function createContext(voucher = null) {
    let form;
    let handlers;
    let sent;
    const config = {};
    const context = vm.createContext({
        BO: {
            app: { addEventListener() {} },
            actions: {},
            badge: (text, kind) => `<span class="badge ${kind}">${text}</span>`,
            button: () => '',
            date: () => '',
            field: (name, label, html) => html,
            filter: () => '',
            form: (title, body, submit) => { form = { title, body, submit }; return { addEventListener() {} }; },
            get: async () => {},
            input: (name) => name,
            list: (host, options) => {
                config.list = options;
                return { reload() {}, find: () => voucher };
            },
            num: (value) => String(value),
            on: (_, value) => { handlers = value; },
            search: () => '',
            select: (name) => name,
            today: () => '2026-12-16',
            send: async (url, body, method) => { sent = { url, body, method }; },
            confirm() {},
            modal() {}
        },
        BO_MOCK: config,
        $: () => null,
        esc: (value) => String(value ?? ''),
        money: (value) => String(value),
        toast() {},
        khopTuKhoa: () => true
    });
    vm.runInContext(readFileSync(SCRIPT, 'utf8'), context);
    return {
        config,
        get form() { return form; },
        get handlers() { return handlers; },
        get sent() { return sent; },
        get actions() { return context.BO.actions; },
        context
    };
}

const values = {
    ten: 'Ưu đãi',
    so_luong: '10',
    don_toi_thieu: '',
    tran_giam: '',
    ket_thuc: '2026-12-31T23:59',
    ma: 'FRESH',
    loai: 'fixed',
    gia_tri: '10000',
    so_lan_toi_da_moi_khach: '1',
    bat_dau: '2026-12-16T00:00'
};

test('Tạo voucher cho phép chọn nhiều hạng và gửi danh sách đã chọn', async () => {
    const app = createContext();
    app.actions.onclick({ target: { closest: (selector) => selector === '[data-new-voucher]' } });

    assert.match(app.form.body, /name="hang_duoc_dung" value="member"/);
    assert.match(app.form.body, /name="hang_duoc_dung" value="diamond"/);
    assert.match(app.form.body, /Không chọn hoặc chọn đủ các hạng/);
    await app.form.submit(values, {
        querySelectorAll: () => [{ value: 'silver' }, { value: 'gold' }]
    });

    assert.deepEqual(Array.from(app.sent.body.hang_duoc_dung), ['silver', 'gold']);
});

test('Sửa voucher hiển thị hạng đã chọn và có thể đặt lại dùng chung', async () => {
    const app = createContext({
        id: 8,
        ma: 'FRESH',
        voucher_boi_thuong: false,
        hang_duoc_dung: ['silver', 'gold']
    });
    await app.handlers.edit(8);

    assert.match(app.form.body, /value="silver" checked/);
    assert.match(app.form.body, /value="gold" checked/);
    assert.doesNotMatch(app.form.body, /value="member" checked/);
    await app.form.submit(values, { querySelectorAll: () => [] });

    assert.deepEqual(Array.from(app.sent.body.hang_duoc_dung), []);
    assert.equal(app.sent.method, 'PATCH');
});

test('Voucher bồi thường hiện rõ và không gửi cấu hình hạng', async () => {
    const app = createContext({
        id: 9,
        ma: 'COMP',
        voucher_boi_thuong: true,
        hang_duoc_dung: []
    });
    await app.handlers.edit(9);

    assert.match(app.form.body, /không giới hạn theo hạng/);
    assert.doesNotMatch(app.form.body, /name="hang_duoc_dung"/);
    await app.form.submit(values, { querySelectorAll: () => [] });

    assert.equal(Object.hasOwn(app.sent.body, 'hang_duoc_dung'), false);
});

test('Bảng voucher hiển thị rõ phạm vi hạng và voucher bồi thường', () => {
    const app = createContext();
    const row = app.config.list.row({
        ma: 'GOLD',
        ten: 'Ưu đãi',
        loai: 'fixed',
        gia_tri: 10000,
        so_luong: 10,
        da_dung: 0,
        hang_duoc_dung: ['gold'],
        voucher_boi_thuong: false,
        trang_thai: 'active'
    });
    assert.match(row, /Vàng/);
    const compensationRow = app.config.list.row({
        ma: 'COMP',
        ten: 'Bồi thường',
        loai: 'fixed',
        gia_tri: 10000,
        so_luong: 1,
        da_dung: 0,
        hang_duoc_dung: [],
        voucher_boi_thuong: true,
        trang_thai: 'active'
    });
    assert.match(compensationRow, /Bồi thường/);
});

test('Ô tiền hiện dòng "= x đ"; ô Giá trị giảm chỉ hiện khi giảm số tiền', () => {
    const app = createContext();
    const o = (value) => { const parent = {}; return { value, parentElement: parent, after: (el) => { parent.tien = el; } }; };
    const inputs = { loai: { value: 'percent' }, gia_tri: o('20'), tran_giam: o('50000'), don_toi_thieu: o('') };
    const listeners = [];
    app.context.$ = (sel, root) => sel === '[data-tien]' ? root.tien ?? null : inputs[/name="(\w+)"/.exec(sel)[1]];
    app.context.document = { createElement: () => ({ dataset: {} }) };
    app.context.money = (n) => `${n.toLocaleString('vi-VN')} đ`;
    app.context.BO.form = () => ({ addEventListener: (_, fn) => listeners.push(fn) });
    app.actions.onclick({ target: { closest: (selector) => selector === '[data-new-voucher]' } });

    const dong = (ten) => inputs[ten].parentElement.tien;
    assert.equal(dong('tran_giam').textContent, '= 50.000 đ');
    assert.equal(dong('don_toi_thieu').hidden, true);
    assert.equal(dong('gia_tri').hidden, true, '20 là phần trăm, không hiện thành tiền');

    inputs.loai.value = 'fixed';
    inputs.don_toi_thieu.value = '500000';
    listeners.forEach((fn) => fn());
    assert.equal(dong('gia_tri').textContent, '= 20 đ');
    assert.equal(dong('don_toi_thieu').textContent, '= 500.000 đ');
});
