const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const orderSource = fs.readFileSync('src/main/resources/static/js/shared/don-hang-ui.js', 'utf8');

test('order timeline converts UTC to Vietnam time including next-day rollover', () => {
    const ctx = vm.createContext({ Date });
    vm.runInContext(orderSource + ';globalThis.formatOrderTime = DH.when;', ctx);
    assert.match(ctx.formatOrderTime('2026-12-15T07:34:23.729000Z'), /14:34:23/);
    const midnight = ctx.formatOrderTime('2026-12-15T18:05:00.000000Z');
    assert.match(midnight, /01:05:00/);
    assert.match(midnight, /16\/12\/2026/);
});


test('placed-order guidance follows actual order and payment state after warehouse return', () => {
    const ctx = vm.createContext({ Date });
    vm.runInContext(orderSource + ';globalThis.next = DH.nextStep;', ctx);
    const unpaidReturn = ctx.next({ trang_thai: 'delivery_failed', phuong_thuc: 'cod', thanh_toan: 'unpaid' });
    assert.match(unpaidReturn, /kho đã nhận hàng hoàn/);
    assert.match(unpaidReturn, /không phát sinh hoàn tiền/);
    assert.doesNotMatch(unpaidReturn, /xác nhận đơn sớm|trả tiền khi nhận hàng/);
    assert.match(ctx.next({ trang_thai: 'delivery_failed', thanh_toan: 'paid' }), /xử lý hoàn tiền/);
    assert.match(ctx.next({ trang_thai: 'delivery_failed', thanh_toan: 'refunded_outside' }), /đã xác nhận hoàn tiền/);
    assert.match(ctx.next({ trang_thai: 'pending_confirm', phuong_thuc: 'cod' }), /xác nhận đơn sớm/);
    assert.match(ctx.next({ trang_thai: 'pending_confirm', phuong_thuc: 'online', thanh_toan: 'paid' }), /Đã thanh toán online/);
    assert.match(ctx.next({ trang_thai: 'pending_payment' }), /chờ thanh toán online/);
    assert.doesNotMatch(ctx.next({ trang_thai: 'completed', thanh_toan: 'paid' }), /chờ thanh toán|xác nhận đơn sớm/);
});

test('payment deadline and line thumbnail helpers keep the old output', () => {
    const esc = (s) => String(s).replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`);
    const ctx = vm.createContext({ Date, Intl, esc });
    vm.runInContext(orderSource + ';globalThis.D = DH;', ctx);
    assert.equal(ctx.D.hanVn('2026-12-15T16:21:00Z'), '23:21 ngày 15/12/2026');
    assert.equal(ctx.D.hanVn('2026-12-15T17:05:00Z'), '00:05 ngày 16/12/2026');
    assert.equal(ctx.D.hanVn(null), '');
    assert.equal(ctx.D.thoiDiemVn('2026-12-16T06:10:21.000000Z'), '13:10:21 16/12/2026');
    assert.equal(ctx.D.thoiDiemVn('2026-12-16T18:05:09.000000Z'), '01:05:09 17/12/2026');
    assert.equal(ctx.D.thoiDiemVn('2026-12-16T17:00:00.000000Z'), '00:00:00 17/12/2026');
    assert.equal(ctx.D.thoiDiemVn(null), '');
    assert.equal(ctx.D.thumb({ ten: ' cam', anh: '/a.jpg' }, 'cart-thumb'),
        '<span class="ord-thumb cart-thumb" aria-hidden="true">C<img src="/a.jpg" alt=""></span>');
    assert.equal(ctx.D.thumb({}), '<span class="ord-thumb" aria-hidden="true">?</span>');
});
