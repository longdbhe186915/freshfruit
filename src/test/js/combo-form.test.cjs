const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync('src/main/resources/static/js/shop-owner/combo.js', 'utf8');
const context = {
    BO: {
        actions: {},
        app: {},
        list: () => ({}),
        badge: () => '',
        search: () => '',
        filter: () => '',
        on: () => {},
        modal: () => ({})
    },
    document: { querySelector: () => null },
    $: () => null,
    $$: () => [],
    Number,
    String,
    Array,
    Object,
    console
};

vm.runInNewContext(`${source}\nglobalThis.__tinhTongThanhPhan = tinhTongThanhPhan;`, context);

test('tổng giá thành phần nhân giá biến thể với số lượng', () => {
    const items = [
        { id: 1, gia: 45000 },
        { id: 2, gia: 30000 }
    ];
    const rows = [
        { variantId: '1', quantity: '2' },
        { variantId: '2', quantity: '3' },
        { variantId: '', quantity: '1' }
    ];

    assert.equal(context.__tinhTongThanhPhan(items, rows), 180000);
});
