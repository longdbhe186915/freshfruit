const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync('src/main/resources/static/js/demo/khieu-nai-danh-gia.js', 'utf8');
const escape = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

test('review demo renders customer and shop-owner views without legacy productsReady global', async () => {
    for (const admin of [false, true]) {
        const nodes = new Map();
        const node = (sel) => {
            if (!nodes.has(sel)) {
                nodes.set(sel, { value: '', innerHTML: '', textContent: '', hidden: false, disabled: false, checked: false, addEventListener() {} });
            }
            return nodes.get(sel);
        };
        const storage = new Map([['ff_ngoc_demo_v2', JSON.stringify({
            orders: [], deliveries: [], complaints: [],
            reviews: [{ id: 'DG-1', order: 'DH-1', product: 44, author: 'Khách hàng', rating: 5, note: 'Tươi ngon', photo: '', created: '2026-12-15T01:00:00Z', reply: '', hidden: false }]
        })]]);
        vm.runInNewContext(source, {
            $: node, esc: escape, money: (n) => `${n} đ`, fmtDate: (s) => s,
            khopTuKhoa: (t, q) => !q || String(t).toLowerCase().includes(String(q).toLowerCase()),
            toast() {}, openModal() {},
            CURRENT_CUSTOMER: 'Khách hàng',
            productById: (id) => (id === 44 ? { name: 'Dâu tây' } : null),
            loadProducts: async () => [],
            localStorage: { getItem: (k) => storage.get(k) || null, setItem: (k, v) => storage.set(k, v) },
            document: { body: { dataset: { page: 'ngoc-review', admin: String(admin) } }, getElementById: (id) => node('#' + id), addEventListener() {} },
            Date, Number, Math, Array, Object, String, JSON, Promise, Set
        });
        await new Promise(setImmediate);
        assert.match(node('#ngocStats').innerHTML, /Đánh giá công khai/);
        assert.match(node('#ngocToolbar').innerHTML, /ngoc-filter-group/);
        assert.match(node('#ngocContent').innerHTML, /Dâu tây/);
        assert.match(node('#ngocContent').innerHTML, /Tươi ngon/);
    }
});
