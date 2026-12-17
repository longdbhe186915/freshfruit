const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = ['shared/don-hang-ui.js', 'customer/don-hang.js']
    .map(p => fs.readFileSync('src/main/resources/static/js/' + p, 'utf8')).join('\n');
const order = { id: 901, ma: 'DH-COD-901', trang_thai: 'pending_confirm', phuong_thuc: 'cod', ngay_dat: '2026-12-16T15:00:00Z', tong_tien: 175000, mon: 'Dau tay' };
async function render(orders, ok = true) {
    const nodes = new Map();
    for (const id of ['myOrdersEmpty', 'myOrdersEmptyText', 'myOrdersList', 'orderSearch', 'orderStatusChips', 'placedRoot']) {
        nodes.set('#' + id, { innerHTML: '', textContent: '', value: '', hidden: true, addEventListener(e, fn) { this[e] = fn; } });
    }
    const ctx = {
        document: { body: { dataset: { page: 'ord-my-orders' } }, addEventListener() {}, querySelectorAll: () => [] },
        $: s => nodes.get(s) || null,
        STATUS: { pending_confirm: { label: 'Cho xac nhan' }, completed: { label: 'Hoan tat' } },
        esc: x => String(x ?? ''), money: x => String(x), statusBadge: x => x,
        khopTuKhoa: (text, q) => text.includes(q),
        fetch: async () => ({ ok, json: async () => orders }),
        setInterval() {}, setTimeout, URLSearchParams, location: { search: '' }
    };
    vm.runInNewContext(source, ctx);
    await new Promise(setImmediate);
    return nodes;
}
test('new COD order renders its card, details link and total without review modal', async () => {
    const n = await render([order]);
    assert.match(n.get('#myOrdersList').innerHTML, /DH-COD-901/);
    assert.match(n.get('#myOrdersList').innerHTML, /\/don-hang-cua-toi\/901/);
    assert.match(n.get('#myOrdersList').innerHTML, /175000/);
    assert.equal(n.get('#myOrdersEmpty').hidden, true);
});
test('status chips and search redraw cards without review handlers', async () => {
    const n = await render([order, { ...order, id: 902, ma: 'DH-DONE-902', trang_thai: 'completed' }]);
    n.get('#orderStatusChips').click({ target: { closest: () => ({ dataset: { status: 'pending_confirm' } }) } });
    assert.match(n.get('#myOrdersList').innerHTML, /DH-COD-901/);
    assert.doesNotMatch(n.get('#myOrdersList').innerHTML, /DH-DONE-902/);
    n.get('#orderSearch').value = 'missing';
    n.get('#orderSearch').input();
    assert.equal(n.get('#myOrdersList').innerHTML, '');
    assert.equal(n.get('#myOrdersEmpty').hidden, false);
});
test('empty list and API failure display a message', async () => {
    const empty = await render([]);
    assert.equal(empty.get('#myOrdersEmpty').hidden, false);
    const failed = await render([], false);
    assert.equal(failed.get('#myOrdersEmpty').hidden, false);
    assert.match(failed.get('#myOrdersEmptyText').textContent, /Kh\u00f4ng t\u1ea3i \u0111\u01b0\u1ee3c/);
});
