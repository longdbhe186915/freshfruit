const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

const JS_DIR = join(__dirname, '../../main/resources/static/js');
const CHECKOUT_TEMPLATE = join(__dirname, '../../main/resources/templates/customer/checkout/thanh-toan.html');

const voucher = (id, daDung, daDungCuaToi, gioiHan) => ({
    id,
    code: `VOUCHER${id}`,
    name: `Voucher ${id}`,
    discount_type_code: 'fixed',
    discount_value: 10000,
    min_order_value: 0,
    total_quantity: 5,
    da_dung: daDung,
    da_dung_cua_toi: daDungCuaToi,
    so_lan_toi_da_moi_khach: gioiHan,
    status_code: 'active',
    ends_at: '2026-12-30',
    voucher_rieng: false
});

test('Checkout luôn cho nhập điểm và tự áp dụng khi chưa có checkbox; ẩn voucher vượt giới hạn cá nhân', async () => {
    const ids = [
        'ckVoucher', 'ckPoints', 'ckPointHint', 'ckPointNote',
        'addrList', 'ckDates', 'ckDateNotice', 'ckClosed', 'ckItems', 'ckSubtotal',
        'ckShipping', 'ckLotRow', 'ckLotFee', 'ckShipNote', 'ckFreeHint', 'ckTotal',
        'placeOrder', 'ckVoucherRow', 'ckVoucherDiscount', 'ckPointsRow',
        'ckPointsDiscount', 'checkoutForm'
    ];
    const elements = Object.fromEntries(ids.map((id) => [id, {
        id, value: id === 'ckPoints' ? '0' : '', checked: false, disabled: false,
        hidden: false, innerHTML: '', textContent: '', addEventListener() {}
    }]));
    const listeners = {};
    const document = {
        querySelector: (selector) => selector === 'input[name="ngay"]:checked'
            ? { value: '2026-12-17' }
            : elements[selector.slice(1)] || null,
        addEventListener: (type, fn) => { listeners[type] = fn; }
    };
    const wallets = [
        voucher(1, 0, 1, 1),
        voucher(2, 5, 0, 1),
        voucher(3, 0, 0, 1)
    ];
    const responses = {
        '/api/gio-hang': { dong: [{ gia_hien_tai: 100000, so_luong: 1 }] },
        '/api/ho-so/dia-chi': [{ id: 9, mac_dinh: true, vung_id: 1 }],
        '/api/ho-so/tuy-chon-giao-hang': { vung: [{ id: 1, phi_ship: 10000, mien_phi_tu: 300000 }] },
        '/api/ho-so/voucher': wallets,
        '/api/ho-so/diem': { soDu: 100, vndMoiDiem: 1000, tranPhanTram: 20 }
    };
    const context = vm.createContext({
        document,
        crypto: { randomUUID: () => 'test-key' },
        location: {},
        fetch: async (url) => ({
            ok: true,
            json: async () => url.startsWith('/api/dat-hang/ngay-giao')
                ? [{ ngay: '2026-12-17', chon_duoc: true }]
                : responses[url]
        }),
        initAddressForm() {},
        $: (selector) => elements[selector.slice(1)],
        esc: (value) => String(value ?? ''),
        money: (value) => String(value ?? 0),
        num: (value) => String(value ?? 0),
        postJson: async (url, body) => {
            if (url !== '/api/dat-hang/tinh-tam') return {};
            (context.quoteRequests ||= []).push(body);
            return {
                tamTinh: 100000, phi_co_ban: 10000, phu_phi_lo: 0,
                con_thieu_de_mien_phi: 200000, giai_thich: '',
                giamVoucher: 0, giamDiem: 0, tongTien: 110000,
                diemToiDa: 17, diemKhaDung: 100
            };
        }
    });

    vm.runInContext(readFileSync(join(JS_DIR, 'customer/thanh-toan.js'), 'utf8'), context);
    await new Promise((resolve) => setTimeout(resolve, 0));

    const html = readFileSync(CHECKOUT_TEMPLATE, 'utf8');
    assert.doesNotMatch(html, /id="ckUsePoints"/);
    assert.doesNotMatch(html, /id="ckPoints"[^>]*disabled/);
    assert.equal(elements.ckPoints.disabled, false);
    assert.match(elements.ckVoucher.innerHTML, /value="3"/);
    assert.doesNotMatch(elements.ckVoucher.innerHTML, /value="1"|value="2"/);

    elements.ckPoints.value = '12321';
    listeners.input({ target: elements.ckPoints });
    assert.equal(elements.ckPoints.value, 17);
    listeners.change({ target: elements.ckPoints });
    await new Promise((resolve) => setTimeout(resolve, 0));
    assert.equal(context.quoteRequests.at(-1).diem_su_dung, 17);
});

test('Kho voucher làm mờ và bỏ nút dùng cho voucher hết lượt theo khách', async () => {
    const elements = { offerList: { innerHTML: '', addEventListener() {} }, walletList: { innerHTML: '' } };
    const context = vm.createContext({
        document: { querySelector: (selector) => elements[selector.slice(1)] || null },
        fetch: async (url) => ({
            json: async () => url === '/api/voucher'
                ? []
                : [voucher(1, 0, 1, 1), voucher(2, 0, 0, 1)]
        }),
        $: (selector) => elements[selector.slice(1)],
        money: (value) => String(value ?? 0),
        num: (value) => String(value ?? 0),
        fmtDate: (value) => value,
        esc: (value) => String(value ?? ''),
        postJson: async () => ({}),
        toast() {}
    });

    vm.runInContext(readFileSync(join(JS_DIR, 'customer/kho-voucher.js'), 'utf8'), context);
    await new Promise((resolve) => setImmediate(resolve));

    const html = elements.walletList.innerHTML;
    const cards = html.match(/<article class="voucher-card[\s\S]*?<\/article>/g);
    assert.equal(cards.length, 2);
    assert.match(cards[0], /voucher-card is-muted/);
    assert.match(cards[0], /Bạn đã sử dụng đủ số lần/);
    assert.doesNotMatch(cards[0], /href="\/thanh-toan"/);
    assert.match(cards[1], /href="\/thanh-toan"/);
});
