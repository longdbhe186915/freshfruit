const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

function openPage(page, data) {
    const calls = [];
    let table;
    const BO = {
        app: {}, actions: {}, num: String, search() {}, filter() {}, on() {},
        badge: String, button: (action, label) => label, date: (s) => s.slice(0, 10),
        list(host, options) { table = options; },
        get(url) { calls.push(url); return data[url]; }
    };
    vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/shop-owner/' + page + '.js', 'utf8'), {
        BO, money: String, esc: String, khopTuKhoa: (text, query) => text?.includes(query),
        Date: class extends Date { static now() { return Date.parse('2026-12-18T03:00Z'); } }
    });
    return { calls, table, actions: BO.actions };
}

test('Khuyến mãi liệt kê sản phẩm, tách quy cách, tìm SKU và lọc lịch theo giờ Việt Nam', async () => {
    const schedule = { so_tien_giam: 5000, bat_dau: '2026-12-18T09:00', ket_thuc: '2026-12-18T11:00' };
    const { table, calls } = openPage('khuyen-mai', {
        '/api/quan-tri/san-pham': [{ id: 1, ten: 'Nho', anh_dai_dien: '/nho.jpg' }, { id: 2, ten: 'Cam' }],
        '/api/quan-tri/bien-the': [
            { id: 81, san_pham_id: 1, so_luong: 250, don_vi: 'g', sku: 'SKU81', gia: 30000 },
            { id: 82, san_pham_id: 1, so_luong: 500, don_vi: 'g', sku: 'SKU82', gia: 50000, khuyen_mai: schedule }
        ]
    });
    const rows = await table.load();
    assert.deepEqual(calls, ['/api/quan-tri/san-pham', '/api/quan-tri/bien-the']);
    assert.equal(rows.length, 3);
    assert.match(table.row(rows[0]), /Nho[\s\S]*250 g[\s\S]*Đặt giảm giá/);
    assert.match(table.row(rows[1]), /nho.jpg[\s\S]*500 g[\s\S]*50000[\s\S]*45000[\s\S]*Đang giảm[\s\S]*Sửa lịch/);
    assert.match(table.row(rows[2]), /Cam[\s\S]*Thêm quy cách/);
    const [search, status] = table.filters;
    assert.equal(rows.filter(v => search.test(v, 'SKU82'))[0].id, 82);
    assert.equal(rows.filter(v => status.test(v, 'active')).length, 1);
    assert.ok(status.test(rows[0], 'none'));
    schedule.bat_dau = '2026-12-18T10:30';
    assert.ok(status.test(rows[1], 'scheduled'));
    schedule.bat_dau = '2026-12-18T09:00';
    schedule.ket_thuc = '2026-12-18T10:00';
    assert.ok(status.test(rows[1], 'ended'));
});

test('Voucher chỉ tải danh sách mã và giữ thao tác tạo, bồi thường', async () => {
    const { table, calls, actions } = openPage('voucher', { '/api/quan-tri/voucher': [] });
    await table.load();
    assert.deepEqual(calls, ['/api/quan-tri/voucher']);
    assert.match(actions.innerHTML, /Cấp voucher bồi thường/);
    assert.match(actions.innerHTML, /Tạo voucher/);
});

test('Chủ shop xem trước giá, cập nhật và gỡ lịch riêng của quy cách', async () => {
    const schedule = { so_tien_giam: 10000, bat_dau: '2026-12-18T09:00', ket_thuc: '2026-12-18T11:00' };
    const variant = { id: 82, ten_san_pham: 'Nho', gia: 50000, so_luong: 500, don_vi: 'g', khuyen_mai: schedule };
    const amount = { value: '10000', addEventListener(event, fn) { this[event] = fn; } };
    const preview = {};
    let actions, save;
    const requests = [];
    const BO = {
        app: {}, actions: {}, num: String, search() {}, filter() {},
        on(root, handlers) { actions = handlers; },
        list() { return { find: (id) => id === variant.id ? variant : null, reload() {} }; },
        form(title, body, handler) { save = handler; return {}; },
        input(name, label, options) {
            if (name === 'so_tien_giam') assert.match(options.attrs, /max="50000" step="1"/);
            assert.equal(options.value, schedule[name]);
            return '';
        },
        confirm(title, message, ok, run) { return run(); },
        async send(url, body, method) { requests.push({ url, body, method }); }
    };
    vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/shop-owner/khuyen-mai.js', 'utf8'), {
        BO, money: String, toast() {}, $: (key) => key === '[name="so_tien_giam"]' ? amount : preview
    });

    actions.promotion(82);
    assert.equal(preview.textContent, 'Giá khuyến mãi 40000');
    amount.value = '50001';
    amount.input();
    assert.equal(preview.textContent, '');
    await save({ ...schedule, so_tien_giam: '12000' });
    await actions.removeSale(82);
    const url = '/api/quan-tri/bien-the/82/khuyen-mai';
    assert.deepEqual({ ...requests[0].body }, { ...schedule, so_tien_giam: 12000 });
    assert.equal(requests[0].url, url);
    assert.equal(requests[0].method, 'PUT');
    assert.deepEqual(requests[1], { url, body: undefined, method: 'DELETE' });
    assert.equal(variant.gia, 50000);
});
