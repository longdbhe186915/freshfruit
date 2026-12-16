const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

const JS_DIR = join(__dirname, '../../main/resources/static/js');

async function createSuggestionContext(page = 'home') {
    const products = [
        { id: 1, ten: 'Cam sành', danh_muc_id: 1, ten_danh_muc: 'Nội địa', gia: 35000, sku_id: 1, quy_cach: '1 kg', bien_the: [] },
        { id: 2, ten: 'Nho đỏ', danh_muc_id: 2, ten_danh_muc: 'Nhập khẩu', gia: 95000, sku_id: 2, quy_cach: '500 g', bien_the: [] },
        { id: 3, ten: 'Dâu tây Đà Lạt', danh_muc_id: 1, ten_danh_muc: 'Nội địa', gia: 65000, sku_id: 3, quy_cach: '500 g', bien_the: [] },
        { id: 4, ten: 'Đu đủ ruột vàng', danh_muc_id: 1, ten_danh_muc: 'Nội địa', gia: 28000, sku_id: 4, quy_cach: '1 kg', bien_the: [] },
        { id: 5, ten: 'Dưa hấu', danh_muc_id: 1, ten_danh_muc: 'Nội địa', gia: 22000, sku_id: 5, quy_cach: '1 kg', ton_kha_dung: 0, bien_the: [] },
        { id: 6, ten: 'Táo', danh_muc_id: 2, ten_danh_muc: 'Nhập khẩu', gia: 42000, sku_id: 6, quy_cach: '1 kg' }
    ];

    const host = {
        hidden: true,
        innerHTML: '',
        listeners: {},
        addEventListener(type, fn) { this.listeners[type] = fn; }
    };
    const input = {
        value: '',
        focus() { this.listeners.focus(); },
        listeners: {},
        addEventListener(type, fn) { this.listeners[type] = fn; }
    };
    const clear = { listeners: {}, addEventListener(type, fn) { this.listeners[type] = fn; } };
    const wrap = {
        listeners: {},
        contains: (el) => [input, host, clear].includes(el),
        addEventListener(type, fn) { this.listeners[type] = fn; }
    };
    const layout = readFileSync(join(JS_DIR, '../../templates/layout/customer.html'), 'utf8');
    const panelId = layout.match(/class="header-search-results" id="([^"]+)"/)[1];

    const docListeners = {};
    const document = {
        activeElement: input,
        body: { dataset: { page }, classList: { contains: () => false } },
        addEventListener(type, fn) { (docListeners[type] ||= []).push(fn); },
        getElementById(id) { return this.querySelector('#' + id); },
        querySelector(sel) {
            if (sel === '#headerSearchInput') return input;
            if (sel === '#' + panelId) return host;
            if (sel === '.header-search-wrap') return wrap;
            if (sel === '[data-search-clear]') return clear;
            return null;
        },
        querySelectorAll() { return []; }
    };

    const context = vm.createContext({
        document,
        window: { addEventListener() {}, dispatchEvent() {} },
        location: new URL('https://shop.test/'),
        URLSearchParams,
        MutationObserver: class { observe() {} },
        fetch: async (url) => {
            if (url === '/api/san-pham') return { ok: true, json: async () => products };
            return { ok: true, headers: { get: () => 'application/json' }, json: async () => ({ dong: [] }) };
        }
    });

    vm.runInContext(readFileSync(join(JS_DIR, 'shared/ui.js'), 'utf8'), context);
    vm.runInContext(readFileSync(join(JS_DIR, 'demo/cua-hang.js'), 'utf8'), context);
    await Promise.all(docListeners.DOMContentLoaded.map((fn) => fn()));
    return { context, docListeners, input, host, wrap, clear };
}

test('Mở ô trống gợi ý 5 sản phẩm ngẫu nhiên, Escape đóng và bấm lại mở được', async () => {
    const { context, input, host, wrap } = await createSuggestionContext();
    assert.equal(host.hidden, true);
    vm.runInContext('Math.random = () => 0.99', context);
    await input.listeners.focus();
    assert.equal(host.hidden, false);
    assert.match(host.innerHTML, /Gợi ý cho bạn/);
    const links = [...host.innerHTML.matchAll(/href="\/san-pham\/(\d+)"/g)].map(m => m[1]);
    assert.equal(links.length, 5);
    assert.equal(new Set(links).size, 5);
    assert.equal(links[0], '6');
    assert.equal(vm.runInContext('PRODUCTS[0].id', context), 1);
    wrap.listeners.keydown({ key: 'Escape', preventDefault() {} });
    assert.equal(host.hidden, true);
    await input.listeners.click();
    assert.equal(host.hidden, false);
    wrap.listeners.focusout({ relatedTarget: host });
    assert.equal(host.hidden, false);
    wrap.listeners.focusout({ relatedTarget: {} });
    assert.equal(host.hidden, true);
});

test('Gõ chữ d trên tìm kiếm chính ở trang chủ hoặc trang sản phẩm đều hiện dropdown gợi ý đúng', async () => {
    for (const page of ['home', 'shop', 'voucher-wallet']) {
        const { input, host, clear } = await createSuggestionContext(page);

        input.value = 'd';
        await input.listeners.input();

        assert.equal(host.hidden, false);
        assert.match(host.innerHTML, /href="\/san-pham\/3">[^]*?<strong>Dâu tây Đà Lạt<\/strong>/);
        assert.match(host.innerHTML, /Đu đủ ruột vàng/);
        assert.match(host.innerHTML, /Dưa hấu/);
        assert.match(host.innerHTML, /Hết hàng/);
        assert.match(host.innerHTML, /Nho đỏ/);
        assert.doesNotMatch(host.innerHTML, /Cam sành/);
        // Sản phẩm bắt đầu bằng d/đ xếp trước sản phẩm chỉ chứa chữ d ở giữa
        assert.ok(host.innerHTML.indexOf('Dâu tây Đà Lạt') < host.innerHTML.indexOf('Nho đỏ'));

        for (const q of ['da', 'dâu', 'DAU']) {
            input.value = q;
            await input.listeners.input();
            assert.match(host.innerHTML, /Dâu tây Đà Lạt/);
            assert.doesNotMatch(host.innerHTML, /Dưa hấu|Nho đỏ/);
        }
        input.value = 'zzz';
        await input.listeners.input();
        assert.match(host.innerHTML, /Không tìm thấy/);
        await clear.listeners.click();
        assert.equal(input.value, '');
        assert.match(host.innerHTML, /Gợi ý cho bạn/);
    }
});

test('Gõ khi đang tải chỉ gửi một yêu cầu, giữ từ khóa mới nhất và không tự mở sau khi đóng', async () => {
    const { context, input, host, docListeners } = await createSuggestionContext();
    const fetchProducts = context.fetch;
    let count = 0;
    context.fetch = (url) => { count++; return fetchProducts(url); };
    const pending = input.listeners.focus();
    input.value = 'd';
    const first = input.listeners.input();
    input.value = 'da';
    await Promise.all([pending, first, input.listeners.input()]);
    assert.equal(count, 1);
    assert.match(host.innerHTML, /Dâu tây/);
    assert.doesNotMatch(host.innerHTML, /Dưa hấu/);
    const last = input.listeners.input();
    const outside = { closest: () => null, classList: { contains: () => false } };
    docListeners.click.forEach(fn => fn({ composedPath: () => [outside], target: outside }));
    await last;
    assert.equal(host.hidden, true);
});

test('Tải sản phẩm lỗi thì có thể thử lại ngay trong dropdown', async () => {
    const { context, input, host } = await createSuggestionContext();
    const fetchProducts = context.fetch;
    context.fetch = async () => ({ ok: false, status: 503 });
    await input.listeners.focus();
    assert.match(host.innerHTML, /Thử lại/);
    context.fetch = fetchProducts;
    await host.listeners.click({ target: { closest: sel => sel === '[data-search-retry]' } });
    assert.match(host.innerHTML, /Gợi ý cho bạn/);
});

test('Khối voucher trang chủ tải và hiển thị voucher công khai cho cả khách chưa đăng nhập và đã đăng nhập', async () => {
    const voucherRows = [
        {
            id: 11,
            code: 'FRESH10',
            name: 'Giảm 10% cuối tuần',
            discount_type_code: 'percent',
            discount_value: 10,
            max_discount: 30000,
            min_order_value: 100000,
            total_quantity: 50,
            da_dung: 3,
            ends_at: '2026-12-30T17:00:00',
            da_luu: 1
        },
        {
            id: 12,
            code: 'FRESH20K',
            name: 'Giảm 20k đơn từ 150k',
            discount_type_code: 'fixed',
            discount_value: 20000,
            max_discount: null,
            min_order_value: 150000,
            total_quantity: 20,
            da_dung: 0,
            ends_at: '2026-12-31T17:00:00',
            da_luu: 0
        }
    ];

    for (const signedIn of [false, true]) {
        const requests = [];
        const posted = [];
        const host = {
            innerHTML: '',
            listeners: {},
            closest() { return null; },
            addEventListener(type, fn) { this.listeners[type] = fn; }
        };
        const document = {
            body: { classList: { contains: () => false } },
            addEventListener() {},
            getElementById: (id) => (!signedIn && id === 'loginModal' ? {} : null),
            querySelector: (sel) => {
                if (sel === '[data-voucher-strip]') return host;
                if (sel === '#loginModal' && !signedIn) return {};
                return null;
            },
            querySelectorAll: () => []
        };
        const context = vm.createContext({
            document,
            location: new URL('https://shop.test/'),
            URLSearchParams,
            MutationObserver: class { observe() {} },
            toast: () => {},
            postJson: async (url) => { posted.push(url); voucherRows[1].da_luu = 1; },
            fetch: async (url) => {
                requests.push(url);
                return { ok: true, json: async () => voucherRows };
            }
        });
        vm.runInContext(readFileSync(join(JS_DIR, 'shared/ui.js'), 'utf8'), context);
        context.toast = () => {};
        vm.runInContext(readFileSync(join(JS_DIR, 'customer/voucher-cong-khai.js'), 'utf8'), context);
        await new Promise((resolve) => setTimeout(resolve, 10));

        assert.equal(requests[0], signedIn ? '/api/voucher' : '/api/voucher/cong-khai');
        assert.match(host.innerHTML, /FRESH10/);
        assert.match(host.innerHTML, /FRESH20K/);
        assert.match(host.innerHTML, /31\/12\/2026/);
        if (signedIn) {
            assert.match(host.innerHTML, /Đã lưu/);
            assert.match(host.innerHTML, /data-save-voucher="12"/);
            const btn = { dataset: { saveVoucher: '12' }, disabled: false };
            await host.listeners.click({ target: { closest: (s) => (s === '[data-save-voucher]' ? btn : null) } });
            assert.deepEqual(posted, ['/api/voucher/12/luu']);
            assert.equal(requests.length, 2);
        } else {
            assert.match(host.innerHTML, /href="\/kho-voucher"/);
        }
    }
});
