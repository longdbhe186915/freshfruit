// Trang thanh toán (customer/thanh-toan.js): khóa khi vượt tồn, tắt COD khi đơn vượt trần, chế độ ?don= đổi phương thức.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

async function trang({ dong = [], quote = {}, search = '', don = null } = {}) {
    const controls = {};
    const $ = (id) => controls[id] ??= { value: '', checked: id.includes('online') ? false : id.includes('cod'),
        addEventListener(event, handler) { this[event] = handler; } };
    const requests = [];
    const location = { search, replaced: null, replace(url) { this.replaced = url; } };
    const data = {
        '/api/gio-hang': { dong }, '/api/ho-so/dia-chi': [{ id: 7, vung_id: 1, mac_dinh: true }],
        '/api/ho-so/tuy-chon-giao-hang': { vung: [{ id: 1, phi_ship: 0 }] }, '/api/ho-so/voucher': [], '/api/ho-so/diem': { soDu: 0 },
        '/api/don-hang/5': don
    };
    const context = vm.createContext({
        location, crypto: { randomUUID: () => 'k' }, document: { addEventListener() {} },
        sessionStorage: { getItem: () => null, removeItem() {} }, money: String, num: String, esc: String,
        schedulePriceRefresh() {}, initAddressForm() {}, toast() {}, $, setInterval: () => 1, clearInterval() {}, setTimeout() {},
        fetch: async (url) => ({ ok: true, json: async () => data[url] }),
        postJson: async (url, body) => { requests.push({ url, body }); return url === '/api/dat-hang/tinh-tam' ? quote : { url: '/thanh-toan/vnpay?ma=T' }; }
    });
    vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js/customer/thanh-toan.js'), 'utf8'), context);
    await new Promise((resolve) => setImmediate(resolve));
    await new Promise((resolve) => setImmediate(resolve));
    return { $, requests, location };
}

const cam = { ten: 'Cam', gia_hien_tai: 50000, so_luong: 3, ton_kha_dung: 3, con_ban: true };

test('Món vượt tồn thì báo và khóa nút Đặt hàng', async () => {
    const { $ } = await trang({ dong: [{ ...cam, ton_kha_dung: 2 }] });
    assert.match($('#ckWarnings').innerHTML, /Cam chỉ còn 2 trong kho/);
    assert.equal($('#placeOrder').disabled, true);
});

test('Đơn trên trần COD thì tắt COD và chọn sẵn VNPay', async () => {
    const { $ } = await trang({ dong: [cam], quote: { tongTien: 5000001, cod_toi_da: 5000000 } });
    assert.equal($('#placeOrder').disabled, false);
    assert.equal($('input[name="pay"][value="cod"]').disabled, true);
    assert.equal($('input[name="pay"][value="online"]').checked, true);
    assert.equal($('#ckCodHint').hidden, false);
});

test('Đổi phương thức: đơn đã trả thì về chi tiết đơn, đơn chờ trả chọn COD thì đổi sang COD', async () => {
    const daTra = await trang({ search: '?don=5', don: { trang_thai: 'pending_confirm', phuong_thuc: 'online' } });
    assert.equal(daTra.location.replaced, '/don-hang-cua-toi/5');

    const don = { trang_thai: 'pending_payment', phuong_thuc: 'online', ma: 'DH1', dong: [], tong_tien: 90000,
        cod_toi_da: 5000000, han_thanh_toan: new Date(Date.now() + 60000).toISOString() };
    const { $, requests, location } = await trang({ search: '?don=5', don });
    assert.equal($('#ckAddrCard').hidden, true);
    assert.match($('#ckWarnings').innerHTML, /Đơn DH1 đang chờ thanh toán/);
    $('input[name="pay"]:checked').value = 'cod';
    await $('#checkoutForm').submit({ preventDefault() {} });
    assert.deepEqual(JSON.parse(JSON.stringify(requests.at(-1))), { url: '/api/thanh-toan/doi-sang-cod', body: { don_hang_id: 5 } });
    assert.equal(location.replaced, '/dat-hang/thanh-cong?id=5');
});
