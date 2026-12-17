const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const url = '/api/quan-tri/khuyen-mai';
const at = hour => '2026-12-18T' + String(hour).padStart(2, '0') + ':00';

function openPage(page, data) {
    const calls = [], requests = [], handlers = {}, nodes = {};
    const node = key => nodes[key] ??= { ...root, value: '' };
    const field = name => node('[name="' + name + '"]');
    const root = { querySelector: node, querySelectorAll: () => [] };
    const BO = {
        app: {}, actions: root, num: String, search() {}, filter() {},
        on(host, actions) { Object.assign(handlers, actions); },
        badge: String, button: (action, label) => label, date: s => s.slice(0, 10),
        list(host, options) {
            BO.table = options;
            return { all: () => data[url].su_kien, find: id => data[url].su_kien.find(e => e.id === id), reload() {} };
        },
        get(path) { calls.push(path); return data[path]; },
        input(name, label, options) { field(name).value = options.value; return label; },
        select(name, label, options, value) { field(name).value = value; return options.join(); },
        form(title, body, submit) { BO.body = body; BO.save = submit; return root; },
        confirm(title, message, ok, run) { return run(); },
        send(path, body, method) { requests.push(JSON.parse(JSON.stringify({path, body, method}))); }
    };
    const context = vm.createContext({
        BO, document: { ...root, getElementById() {}, addEventListener() {}, body: { dataset: {}, classList: { contains: () => false } } },
        MutationObserver: class { observe() {} },
        schedulePriceRefresh(changes) { BO.actions.changes = changes; },
        Date: class extends Date { static now() { return Date.parse('2026-12-18T03:00Z'); } }
    });
    const run = path => vm.runInContext(fs.readFileSync('src/main/resources/static/js/' + path + '.js', 'utf8'), context);
    run('shared/ui');
    context.toast = () => {};
    run('shop-owner/' + page);
    return { BO, calls, table: BO.table, actions: BO.actions, handlers, node, field, requests };
}

async function promotions() {
    const variant = (id, product, ten) => ({
        id, san_pham_id: product, ten, sku: 'SKU' + id, quy_cach: id === 1 ? '500 g' : '1 kg',
        gia_goc: 50000, gia_dang_ban: id === 1 ? 45000 : 50000, han_gan_nhat: id === 5 ? null : '2026-12-19',
        sap_het_han: id === 3
    });
    const event = (id, start, end, sku) => ({
        id, ten: 'Tết <img>', phien_ban: 'v1', bat_dau: at(start), ket_thuc: at(end),
        so_tien_giam: 5000, bien_the: [{ id: sku, so_tien_giam: 5000 }]
    });
    const page = openPage('khuyen-mai', { [url]: {
        bien_the: [variant(1, 10, 'Táo Fuji'), variant(2, 10, 'Táo Fuji'), variant(3, 20, 'Táo ta'),
            variant(4, 30, 'Cam sành'), variant(5, 40, 'Nho')],
        su_kien: [event('past', 8, 10, 3), event('next', 12, 13, 2), event('live', 9, 11, 1)]
    }});
    page.rows = await page.table.load();
    return page;
}

test('Danh sách sự kiện theo giờ Việt Nam, hai giá, bộ lọc và quyền thao tác theo trạng thái', async () => {
    const { rows, calls, table, actions } = await promotions();
    assert.deepEqual(calls, [url]);
    assert.deepEqual(rows.map(e => e.id), ['live', 'next', 'past']);
    assert.match(table.row(rows[0]), /Tết &lt;img&gt;.*[\s\S]*Đang diễn ra[\s\S]*50\.000 đ[\s\S]*45\.000 đ[\s\S]*Sửa thời gianKết thúc sớm/);
    assert.match(table.row(rows[1]), /Sắp diễn ra[\s\S]*SửaXóa/);
    assert.match(table.row(rows[2]), /Đã kết thúc[\s\S]*Chỉ xem/);
    assert.doesNotMatch(table.row(rows[2]), /Sửa|Xóa|Kết thúc sớm/);
    assert.ok(table.filters[0].test(rows[0], 'sku1'));
    assert.ok(table.filters[1].test(rows[2], 'ended'));
    assert.ok(actions.changes.some(v => v.ket_thuc_khuyen_mai === at(11) + '+07:00'));
});

test('Tạo chung nhiều loại quả, ẩn hàng hết và mọi quy cách trùng lịch, chỉnh giảm riêng', async () => {
    const { handlers, node, field, BO, requests } = await promotions();
    handlers.create();
    assert.match(BO.body, /Tết.*8\/3.*30\/4/);
    field('dip').value = 'Tết';
    field('dip').onchange();
    assert.equal(field('ten').value, 'Tết');
    const fruits = node('[data-fruits]'), products = node('[data-products]');
    field('bat_dau').value = at(10);
    field('ket_thuc').value = at(11);
    field('ket_thuc').onchange();
    assert.doesNotMatch(fruits.innerHTML, /Nho/);
    for (const value of ['tao', 'cam']) fruits.onchange({target: {value, checked: true}});
    assert.doesNotMatch(products.innerHTML, /Fuji|SKU1|SKU2/);
    assert.match(products.innerHTML, /Táo ta[\s\S]*Sắp hết hạn[\s\S]*Cam sành/);
    const values = { ten: 'Mùa trái cây', so_tien_giam: '5000', bat_dau: at(10), ket_thuc: at(11) };
    await assert.rejects(BO.save(values), /ít nhất/);
    for (const sku of ['3', '4']) products.onchange({target: {dataset: {sku}, checked: true}});
    const override = value => products.oninput({target: {dataset: {amount: '4'}, value}});
    override('50001');
    await assert.rejects(BO.save(values), /Cam sành/);
    override('8000');
    await BO.save(values);
    assert.deepEqual(requests, [{path: url, method: 'POST', body: {...values, so_tien_giam: 5000,
        bien_the: [{id: 3}, {id: 4, so_tien_giam: 8000}]}}]);
    field('bat_dau').value = at(11);
    field('ket_thuc').value = at(12);
    field('ket_thuc').onchange();
    assert.match(products.innerHTML, /Táo Fuji[\s\S]*SKU1[\s\S]*SKU2/);
    products.onchange({target: {dataset: {sku: '2'}, checked: true}});
    field('ket_thuc').value = at(13);
    field('ket_thuc').onchange();
    assert.match(node('[data-note]').textContent, /Đã bỏ 1/);
    assert.equal(node('.promo-count').textContent, 'Đã chọn 2 biến thể');
});

test('Chọn tất cả tôn trọng tồn, lịch và mức giảm riêng, cho bỏ từng biến thể hoặc cả nhóm', async () => {
    const { handlers, node, field, BO, requests } = await promotions();
    handlers.create();
    const all = node('[data-select-all]'), visible = node('[data-select-visible]');
    const products = node('[data-products]');
    assert.equal(node('.promo-all').hidden, true);
    field('bat_dau').value = at(11);
    field('ket_thuc').value = at(12);
    field('ket_thuc').onchange();
    assert.equal(node('.promo-all').hidden, false);
    node('[data-fruits]').onchange({target: {value: 'tao', checked: true}});
    assert.equal(node('.promo-subset').hidden, false);
    visible.checked = true;
    visible.onchange();
    assert.equal(node('.promo-count').textContent, 'Đã chọn 3 biến thể');
    assert.equal(all.indeterminate, true);
    products.oninput({target: {dataset: {amount: '3'}, value: '7500'}});
    all.checked = true;
    all.onchange();
    assert.equal(node('.promo-count').textContent, 'Đã chọn 4 biến thể');
    assert.equal(all.indeterminate, false);
    assert.match(products.innerHTML, /Cam sành/);
    assert.doesNotMatch(products.innerHTML, /Nho/);
    products.onchange({target: {dataset: {sku: '1'}, checked: false}});
    assert.equal(all.indeterminate, true);
    field('bat_dau').value = at(10);
    field('bat_dau').onchange();
    assert.equal(all.checked, true);
    await BO.save({ten: '8/3', bat_dau: at(10), ket_thuc: at(12), so_tien_giam: '5000'});
    assert.deepEqual(requests[0].body.bien_the, [{id: 3, so_tien_giam: 7500}, {id: 4}]);
    all.checked = false;
    all.onchange();
    assert.equal(node('.promo-count').textContent, 'Đã chọn 0 biến thể');
    assert.equal(products.innerHTML, '');
});

test('Khi sửa lịch sắp tới, giữ lựa chọn của chính sự kiện và gửi phiên bản đã đọc', async () => {
    const { handlers, node, BO, requests } = await promotions();
    handlers.edit('next');
    assert.match(node('[data-products]').innerHTML, /data-sku="2" checked/);
    const values = {ten: 'Tết', bat_dau: at(12), ket_thuc: at(14), so_tien_giam: '7000'};
    await assert.rejects(BO.save({...values, ket_thuc: at(12)}), /Giờ kết thúc/);
    await BO.save(values);
    assert.deepEqual(requests, [{path: url + '/next', method: 'PUT', body: {
        ...values, so_tien_giam: 7000, bien_the: [{id: 2}], phien_ban: 'v1'
    }}]);
});

test('Đổi cả hai mốc đang chạy, chặn trùng lịch và giữ lịch đã kết thúc', async () => {
    const { handlers, BO, requests } = await promotions();
    handlers.time('live');
    await assert.rejects(BO.save({bat_dau: at(11), ket_thuc: at(12)}), /vẫn đang/);
    await assert.rejects(BO.save({bat_dau: at(8), ket_thuc: at(13)}), /trùng/);
    await BO.save({bat_dau: at(8), ket_thuc: at(12)});
    await handlers.end('live');
    await handlers.remove('next');
    await handlers.end('past');
    await handlers.remove('past');
    assert.deepEqual(requests, [
        {path: url + '/live/thoi-gian', method: 'PATCH', body: {bat_dau: at(8), ket_thuc: at(12), phien_ban: 'v1'}},
        {path: url + '/live/ket-thuc', method: 'POST', body: {phien_ban: 'v1'}},
        {path: url + '/next?phien_ban=v1', method: 'DELETE'}
    ]);
});

test('Voucher chỉ tải danh sách mã và giữ thao tác tạo, bồi thường', async () => {
    const { table, calls, actions } = openPage('voucher', { '/api/quan-tri/voucher': [] });
    await table.load();
    assert.deepEqual(calls, ['/api/quan-tri/voucher']);
    assert.match(actions.innerHTML, /Cấp voucher bồi thường/);
    assert.match(actions.innerHTML, /Tạo voucher/);
});
