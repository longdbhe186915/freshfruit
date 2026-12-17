const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');

test('Kho xem QR không cần SKU và kiểm tra lại khi Farm Owner tắt mã', async () => {
    const lot = { id: 7, nguon: 'thu_hoach', qr_code: 'abc-7', ma_lo: 'TH-7', ten_san_pham: 'Cam' };
    let html;
    const ctx = vm.createContext({ URL, location: new URL('https://shop.example'), esc: String, BO: {
        get: async url => { assert.equal(url, '/api/quan-tri/lo/7'); return lot; },
        modal: (_, body) => { html = body; return { querySelector: () => ({}) }; }
    } });
    for (const file of ['qrcode', 'tem-qr']) {
        vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared', file + '.js'), 'utf8'), ctx);
    }
    assert.equal(ctx.stockTrace({ nguon: 'mua_ngoai' }), '');
    assert.match(ctx.stockTrace(lot), /Xem và in QR/);
    await ctx.stockQr(7);
    assert.match(html, /<svg/);
    assert.ok(html.includes('https://shop.example/truy-xuat/abc-7'));
    lot.qr_code = '';
    assert.doesNotMatch(ctx.stockTrace(lot), /button/);
    await assert.rejects(ctx.stockQr(7), /không còn khả dụng/);
});
