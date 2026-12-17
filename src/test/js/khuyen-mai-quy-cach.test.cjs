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
        BO, money: String, esc: (s) => String(s).replaceAll('<', '&lt;'), khopTuKhoa: (text, query) => text?.includes(query),
        schedulePriceRefresh(changes) { BO.actions.changes = changes; },
        Date: class extends Date { static now() { return Date.parse('2026-12-18T03:00Z'); } }
    });
    return { calls, table, actions: BO.actions };
}

test('Khuyến mãi liệt kê sản phẩm, tách quy cách, tìm SKU và lọc lịch theo giờ Việt Nam', async () => {
    const schedule = { so_tien_giam: 5000, bat_dau: '2026-12-18T09:00', ket_thuc: '2026-12-18T11:00' };
    const { table, calls, actions } = openPage('khuyen-mai', {
        '/api/quan-tri/san-pham': [{ id: 1, ten: 'Nho', anh_dai_dien: '/nho.jpg' }, { id: 2, ten: 'Cam' }],
        '/api/quan-tri/bien-the': [
            { id: 81, san_pham_id: 1, so_luong: 250, don_vi: 'g', sku: 'SKU81', gia: 30000, han_gan_nhat: '2026-12-20' },
            { id: 82, san_pham_id: 1, so_luong: 500, don_vi: 'g', sku: 'SKU82', gia: 50000, han_gan_nhat: '2026-12-20', khuyen_mai: schedule }
        ]
    });
    const rows = await table.load();
    assert.deepEqual(calls, ['/api/quan-tri/san-pham', '/api/quan-tri/bien-the']);
    assert.equal(rows.length, 3);
    assert.match(table.row(rows[0]), /Nho[\s\S]*250 g[\s\S]*Đặt giảm giá/);
    assert.match(table.row(rows[1]), /nho.jpg[\s\S]*500 g[\s\S]*50000[\s\S]*Khuyến mãi · SKU82[\s\S]*45000[\s\S]*Đang giảm[\s\S]*Kết thúc sớm/);
    assert.doesNotMatch(table.row(rows[1]), /Sửa lịch|Xóa lịch/);
    assert.equal(actions.changes[0].ket_thuc_khuyen_mai, '2026-12-18T11:00+07:00');
    assert.match(table.row(rows[2]), /Cam[\s\S]*Thêm quy cách/);
    const [search, status] = table.filters;
    assert.equal(rows.filter(v => search.test(v, 'SKU82'))[0].id, 82);
    assert.equal(rows.filter(v => status.test(v, 'active')).length, 1);
    assert.ok(status.test(rows[0], 'none'));
    schedule.bat_dau = '2026-12-18T10:30';
    schedule.ten = 'Tết <img>';
    assert.ok(search.test(rows[1], 'Tết'));
    assert.match(table.row(rows[1]), /Tết &lt;img>[\s\S]*Sửa lịchXóa lịch/);
    assert.ok(status.test(rows[1], 'scheduled'));
    schedule.bat_dau = '2026-12-18T09:00';
    schedule.ket_thuc = '2026-12-18T10:00';
    schedule.ket_thuc_du_kien = '2026-12-18T11:00';
    assert.ok(status.test(rows[1], 'ended'));
    assert.match(table.row(rows[1]), /Dự kiến đến 2026-12-18 11:00[\s\S]*Tạo lịch mới/);
    assert.doesNotMatch(table.row(rows[1]), /Sửa lịch|Xóa lịch|Kết thúc sớm/);
});

test('Hết hàng chỉ cho xóa lịch tương lai hoặc kết thúc sớm, không cho đặt hay sửa', () => {
    const { table } = openPage('khuyen-mai', {});
    const v = { id: 31, gia: 99000, han_gan_nhat: null, ten_san_pham: 'Cherry Mỹ', so_luong: 1, don_vi: 'kg' };
    assert.match(table.row(v), /Không đủ hàng/);
    assert.doesNotMatch(table.row(v), /Đặt giảm giá/);
    v.khuyen_mai = { so_tien_giam: 1000, bat_dau: '2026-12-18T10:30', ket_thuc: '2026-12-18T11:00' };
    assert.match(table.row(v), /Xóa lịch/);
    assert.doesNotMatch(table.row(v), /Sửa lịch/);
    v.khuyen_mai.bat_dau = '2026-12-18T09:00';
    assert.match(table.row(v), /Kết thúc sớm/);
    v.khuyen_mai.ket_thuc = '2026-12-18T10:00';
    assert.doesNotMatch(table.row(v), /Tạo lịch mới/);
});

test('Voucher chỉ tải danh sách mã và giữ thao tác tạo, bồi thường', async () => {
    const { table, calls, actions } = openPage('voucher', { '/api/quan-tri/voucher': [] });
    await table.load();
    assert.deepEqual(calls, ['/api/quan-tri/voucher']);
    assert.match(actions.innerHTML, /Cấp voucher bồi thường/);
    assert.match(actions.innerHTML, /Tạo voucher/);
});

test('Ưu tiên hạn gần nhất trước phân trang, giữ thứ tự khi cùng hạn và lọc hàng cận hạn', async () => {
    const { table } = openPage('khuyen-mai', {
        '/api/quan-tri/san-pham': [{ id: 1, ten: 'Nho' }],
        '/api/quan-tri/bien-the': Array.from({ length: 12 }, (_, id) => ({
            id, san_pham_id: 1, gia: 40000, sap_het_han: id >= 9,
            han_gan_nhat: id < 9 ? null : id === 9 ? '2026-12-20' : '2026-12-19'
        }))
    });
    const rows = await table.load();
    assert.deepEqual(Array.from(rows, v => v.id), [10, 11, 9, 0, 1, 2, 3, 4, 5, 6, 7, 8]);
    assert.match(table.row(rows[0]), /2026-12-19[\s\S]*Sắp hết hạn/);
    assert.match(table.row(rows[3]), /Chưa có hàng đủ điều kiện/);
    assert.equal(rows.filter(table.filters.find(f => f.name === 'han_dung').test).length, 3);
});

test('Chủ shop xem trước giá, cập nhật và gỡ lịch riêng của quy cách', async () => {
    const schedule = { ten: 'Tết', phien_ban: 'v1', so_tien_giam: 10000, bat_dau: '2026-12-18T09:00', ket_thuc: '2026-12-18T11:00' };
    let now = Date.parse('2026-12-18T01:00Z');
    const variant = { id: 82, ten_san_pham: 'Nho', gia: 50000, so_luong: 500, don_vi: 'g', han_gan_nhat: '2026-12-20', khuyen_mai: schedule };
    const amount = { value: '10000', addEventListener(event, fn) { this[event] = fn; } };
    const preview = {};
    let actions, save;
    const requests = [];
    const BO = {
        app: {}, actions: {}, num: String, search() {}, filter() {},
        on(root, handlers) { actions = handlers; },
        list() { return { find: (id) => id === variant.id ? variant : null, reload() {} }; },
        form(title, body, handler) {
            assert.match(body, /Giá giảm áp dụng cho cả quy cách/);
            assert.doesNotMatch(body, /sự kiện|chien_dich|chiến dịch/i);
            save = handler;
            return {};
        },
        date: String,
        input(name, label, options) {
            if (name === 'so_tien_giam') assert.match(options.attrs, /max="50000" step="1"/);
            if (name === 'ten') assert.match(options.attrs, /required maxlength="100"/);
            assert.equal(options.value, now >= Date.parse('2026-12-18T04:00Z') ? '' : schedule[name]);
            return '';
        },
        confirm(title, message, ok, run) { return run(); },
        async send(url, body, method) { requests.push({ url, body, method }); }
    };
    vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/shop-owner/khuyen-mai.js', 'utf8'), {
        BO, money: String, esc: String, toast() {}, Date: class extends Date { static now() { return now; } },
        $: (key) => key === '[name="so_tien_giam"]' ? amount : preview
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
    assert.deepEqual(requests[1], { url: url + '?phien_ban=v1', body: undefined, method: 'DELETE' });
    now = Date.parse('2026-12-18T02:00Z');
    await actions.removeSale(82);
    assert.equal(requests.length, 2);
    await actions.endSale(82);
    assert.equal(requests[2].url, url + '/ket-thuc');
    assert.equal(requests[2].method, 'POST');
    assert.deepEqual({ ...requests[2].body }, { phien_ban: 'v1' });
    now = Date.parse('2026-12-18T04:00Z');
    actions.promotion(82);
    await save({ ...schedule, ten: 'Sau Tết' });
    assert.equal(requests[3].body.ten, 'Sau Tết');
    assert.equal(requests[3].body.phien_ban, 'v1');
    assert.equal(variant.gia, 50000);
});
