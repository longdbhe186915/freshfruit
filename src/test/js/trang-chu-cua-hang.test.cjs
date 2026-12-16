const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync('src/main/resources/static/js/demo/cua-hang.js', 'utf8');
const escape = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function createHarness({ fetchImpl, postImpl } = {}) {
    const nodes = new Map();
    const docListeners = {};
    const makeEl = (sel) => ({
        sel,
        innerHTML: '',
        textContent: '',
        value: '',
        disabled: false,
        hidden: false,
        dataset: {},
        attrs: {},
        className: '',
        classList: {
            add() {},
            toggle() {}
        },
        listeners: {},
        addEventListener(ev, fn) { (this.listeners[ev] ||= []).push(fn); },
        setAttribute(k, v) { this.attrs[k] = String(v); },
        removeAttribute(k) { delete this.attrs[k]; },
        querySelector(sub) { return node(`${sel} ${sub}`); },
        querySelectorAll() { return []; },
        closest() { return null; },
        focus() {}
    });
    const node = (sel) => {
        if (!nodes.has(sel)) nodes.set(sel, makeEl(sel));
        return nodes.get(sel);
    };
    const document = {
        body: { dataset: { page: 'home' } },
        querySelector: node,
        querySelectorAll: () => [],
        addEventListener(ev, fn) { (docListeners[ev] ||= []).push(fn); }
    };
    const toasts = [];
    const ctx = {
        URLSearchParams, Date, Number, Math, encodeURIComponent, Promise, Array, Object, Boolean, String, CustomEvent: class {},
        setTimeout, clearTimeout,
        HTMLImageElement: class {},
        document,
        window: { addEventListener() {}, dispatchEvent() {}, scrollTo() {} },
        location: { search: '', pathname: '/' },
        $: (sel, root) => (root && root !== document && root.querySelector ? root.querySelector(sel) : node(sel)),
        $$: (sel) => (sel === '[data-footer-store-hours]' ? [node(sel)] : []),
        esc: escape,
        money: (n) => `${n} đ`,
        num: (n) => String(n),
        fmtDate: (s) => s,
        khopTuKhoa: (t, q) => String(t).toLowerCase().includes(String(q).toLowerCase()),
        toast: (msg, type = 'success') => toasts.push({ msg, type }),
        postJson: postImpl || (async () => ({ ok: true })),
        fetch: fetchImpl
    };
    vm.runInNewContext(source, ctx);
    return { ctx, node, docListeners, toasts };
}

test('Xem trước đúng quy cách và ngày Việt Nam, đến giờ mới lấy giá thật từ máy chủ', async () => {
    const sale = { san_pham_id: 8, sku_id: 82, ten: 'Nho', quy_cach: '500 g', gia: 50000,
        gia_du_kien: 40000, bat_dau: '2030-01-03T17:05:00Z' };
    const start = Date.parse(sale.bat_dau);
    let now = start - 60000;
    const { ctx, node } = createHarness({ fetchImpl: async () => ({ ok: true, json: async () =>
        now < start ? { khuyen_mai_sap_dien_ra: [sale] } : { khuyen_mai: [{ id: 8, ten: 'Nho', bien_the: [
            { sku_id: 82, quy_cach: '500 g', gia: 39000, gia_goc: 50000, ket_thuc_khuyen_mai: '2030-01-04T17:05:00Z' }
        ] }] }
    }) });
    ctx.Date = class extends Date { static now() { return now; } };
    const scheduled = [];
    ctx.setTimeout = (fn, delay) => scheduled.push({ fn, delay });
    await ctx.initHome();
    const html = node('[data-upcoming-products]').innerHTML;
    assert.match(html, /san-pham\/8\?sku=82/);
    assert.match(html, /500 g[\s\S]*50000 đ[\s\S]*40000 đ/);
    assert.match(html, /Bắt đầu lúc 00:05 ngày 04\/01\/2030/);
    assert.doesNotMatch(html, /data-add-card|<s>|Hạn dùng/);
    assert.equal(node('#home-promotions').hidden, true);
    assert.equal(scheduled[0].delay, 60000);
    now = start;
    await scheduled[0].fn();
    assert.equal(node('#home-upcoming').hidden, true);
    assert.match(node('[data-promotion-products]').innerHTML, /39000 đ/);
});

test('Trang chủ chọn đúng SKU giảm, hiện hạn cố định theo giờ Việt Nam và tự ẩn khi hết hạn', async () => {
    const end = '2030-01-03T17:05:00Z';
    const offer = { id: 8, ten: 'Nho', gia: 25000, sku_id: 81, quy_cach: '250 g', bien_the: [
        { sku_id: 81, gia: 25000, quy_cach: '250 g', ton_kha_dung: 4 },
        { sku_id: 82, gia: 40000, gia_goc: 50000, ket_thuc_khuyen_mai: end, quy_cach: '500 g', ton_kha_dung: 2 }
    ] };
    const { ctx, node } = createHarness({
        fetchImpl: async () => ({ ok: true, json: async () => ({ khuyen_mai: [offer], san_pham: [], danh_muc: [] }) })
    });
    let now = Date.parse('2030-01-02T00:00:00Z');
    ctx.Date = class extends Date { static now() { return now; } };
    const scheduled = [];
    ctx.setTimeout = (fn, delay) => scheduled.push({ fn, delay });
    await ctx.initHome();
    const html = node('[data-promotion-products]').innerHTML;
    assert.match(html, /data-selected-sku="82"/);
    assert.ok(html.includes('href="/san-pham/8?sku=82"'));
    assert.match(html, /40000 đ<\/strong><s>50000 đ<\/s>/);
    assert.ok(html.includes('Đến hết 00:05 ngày 04/01/2030'));
    assert.doesNotMatch(html, /giờ|phút|giây/);
    assert.equal(scheduled.length, 1);
    assert.equal(scheduled[0].delay, Date.parse(end) - now);
    assert.equal(node('#home-promotions').hidden, false);
    const p = ctx.mapStore(offer);
    assert.doesNotMatch(ctx.productCard(p, 81), /<s>/);
    now = Date.parse(end);
    scheduled[0].fn();
    assert.equal(scheduled.length, 1);
    assert.equal(node('#home-promotions').hidden, true);
    assert.doesNotMatch(ctx.productCard(p, 82), /<s>|40000 đ/);
    assert.match(ctx.productCard(p, 82), /50000 đ/);
});

test('Khi các ưu đãi hết hạn khác nhau, chỉ đổi giá của thẻ đã tới hạn', () => {
    const { ctx } = createHarness();
    let now = Date.parse('2030-01-02T00:00:00Z');
    ctx.Date = class extends Date { static now() { return now; } };
    const scheduled = new Map();
    ctx.setTimeout = (fn, delay) => { scheduled.set(delay, fn); return delay; };
    ctx.clearTimeout = (id) => scheduled.delete(id);
    const labels = [90000, 30000].map((delay) => {
        const until = now + delay;
        ctx.saleMarkup({ until, price: 40000, original: 50000 });
        return { dataset: { saleEnd: String(until), original: '50000' }, parentElement: { textContent: '40000 đ' } };
    });
    ctx.$$ = () => labels;
    assert.deepEqual([...scheduled.keys()], [30000]);
    now += 30000;
    scheduled.get(30000)();
    assert.equal(labels[1].parentElement.textContent, '50000 đ');
    assert.equal(labels[0].parentElement.textContent, '40000 đ');
    now += 60000;
    scheduled.get(60000)();
    assert.equal(labels[0].parentElement.textContent, '50000 đ');
});

test('Giỏ tự lấy giá mới ngay khi ưu đãi đầu tiên hết hạn', () => {
    let now = 10000, callback, delay, calls = 0;
    const ctx = vm.createContext({
        Date: class extends Date { static now() { return now; } },
        clearTimeout() {}, setTimeout(fn, wait) { callback = fn; delay = wait; }
    });
    vm.runInContext(fs.readFileSync('src/main/resources/static/js/main.js', 'utf8'), ctx);
    ctx.schedulePriceRefresh([{}, { ket_thuc_khuyen_mai: new Date(14000).toISOString() },
        { ket_thuc_khuyen_mai: new Date(12000).toISOString() }], () => calls++);
    assert.equal(delay, 2000);
    now += delay;
    callback();
    assert.equal(calls, 1);
});

test('Ảnh chi tiết bị lỗi có thông báo thay thế và tên được escape', () => {
    const { ctx, docListeners, node } = createHarness();
    const gallery = node('.detail-gallery');
    const img = new ctx.HTMLImageElement();
    img.dataset = {};
    img.alt = 'Cam & táo <đỏ>';
    img.closest = (selector) => selector.split(', ').includes('.detail-gallery') ? gallery : null;
    docListeners.error[0]({ target: img });
    assert.match(gallery.innerHTML, /Ảnh tạm thời lỗi/);
    assert.match(gallery.innerHTML, /Cam &amp; táo &lt;đỏ&gt;/);
});

test('homepage ignores old closing hours even when the API reports the shop is closed', async () => {
    const { ctx, node } = createHarness({
        fetchImpl: async () => ({ ok: true, json: async () => ({
            cua_hang: { gio_mo: '07:00', gio_dong: '21:00', dang_mo: false }, danh_muc: [], san_pham: []
        }) })
    });
    await ctx.initHome();
    assert.equal(node('[data-store-status]').textContent, '');
    assert.equal(node('[data-footer-store-hours]').textContent, '');
});

test('homepage renders single-variant stock tiers, multi-variant prompt, unknown stock and image fallback', async () => {
    const homePayload = {
        danh_muc: [{ id: 1, ten: 'Nội địa', anh: '/images/dau.jpg', so_san_pham: 4 }],
        san_pham: [
            { id: 1, ten: 'Dâu tây', mo_ta: '', danh_muc_id: 1, ten_danh_muc: 'Nội địa', anh: '/images/dau.jpg', gia: 150000, quy_cach: '500 g', sku_id: 11, mua: ['spring'], ton_kha_dung: 8, bien_the: [{ sku_id: 11, quy_cach: '500 g', gia: 150000, ton_kha_dung: 8 }] },
            { id: 2, ten: 'Cam sành', mo_ta: '', danh_muc_id: 1, ten_danh_muc: 'Nội địa', anh: null, gia: 35000, quy_cach: '1 kg', sku_id: 12, mua: [], ton_kha_dung: 3, bien_the: [{ sku_id: 12, quy_cach: '1 kg', gia: 35000, ton_kha_dung: 3 }] },
            { id: 3, ten: 'Nho Mỹ', mo_ta: '', danh_muc_id: 1, ten_danh_muc: 'Nội địa', anh: '/images/nho.jpg', gia: 119000, quy_cach: '500 g', sku_id: 13, mua: [], ton_kha_dung: 0, bien_the: [{ sku_id: 13, quy_cach: '500 g', gia: 119000, ton_kha_dung: 0 }] },
            {
                id: 4, ten: 'Xoài cát', mo_ta: '', danh_muc_id: 1, ten_danh_muc: 'Nội địa', anh: '/images/xoai.jpg', gia: 60000, quy_cach: '500 g', sku_id: 14, mua: [], ton_kha_dung: 5,
                bien_the: [
                    { sku_id: 14, quy_cach: '500 g', gia: 60000, ton_kha_dung: 5 },
                    { sku_id: 15, quy_cach: '1 kg', gia: 110000, ton_kha_dung: null }
                ]
            }
        ]
    };
    const { ctx, node } = createHarness({
        fetchImpl: async (url) => {
            assert.equal(url, '/api/trang-chu');
            return { ok: true, headers: { get: () => 'application/json' }, json: async () => homePayload };
        }
    });
    await ctx.initHome();
    const html = node('[data-featured-products]').innerHTML;
    assert.match(html, /Còn 8 gói/);
    assert.match(html, /Sắp hết · còn 3 gói/);
    assert.match(html, /thumb-fallback/);
    assert.ok(!html.includes('/images/tao.jpg'));
    assert.match(html, /Hết hàng/);
    assert.match(html, /data-add-card="3" disabled/);
    assert.match(html, /Chọn quy cách để xem tồn kho/);
    assert.match(html, /data-add-card="4" disabled/);
});

test('multi-variant selection syncs price, unit, stock and unknown stock never defaults to zero', () => {
    const { ctx, node } = createHarness({ fetchImpl: async () => ({ ok: true, json: async () => ({}) }) });
    const p = ctx.mapStore({
        id: 9, ten: 'Lê', danh_muc_id: 1, ten_danh_muc: 'Nhập khẩu', anh: '/images/le.jpg',
        gia: 50000, quy_cach: '500 g', sku_id: 91, mua: [], ton_kha_dung: 10,
        bien_the: [
            { sku_id: 91, quy_cach: '500 g', gia: 50000, ton_kha_dung: 10 },
            { sku_id: 92, quy_cach: '1 kg', gia: 95000, ton_kha_dung: null }
        ]
    });
    const card = node('card-9');
    card.dataset.selectedSku = '92';
    ctx.syncProductCard(card, p);
    assert.equal(node('card-9 [data-stock-badge]').textContent, 'Đang cập nhật tồn kho');
    assert.equal(node('card-9 [data-add-card]').disabled, false);
    assert.match(node('card-9 [data-price-row]').innerHTML, /95000 đ/);
    assert.match(node('card-9 [data-price-row]').innerHTML, /1 kg/);
});

test('homepage error renders retry button and recovers on retry', async () => {
    let attempt = 0;
    const { ctx, node } = createHarness({
        fetchImpl: async () => {
            attempt++;
            if (attempt === 1) throw new Error('network');
            return {
                ok: true,
                json: async () => ({ danh_muc: [], san_pham: [] })
            };
        }
    });
    await ctx.initHome();
    const grid = node('[data-featured-products]');
    assert.match(grid.innerHTML, /data-retry-products/);
    await grid.listeners.click[0]({ target: { closest: (s) => (s === '[data-retry-products]' ? {} : null) } });
    assert.match(grid.innerHTML, /chưa có sản phẩm/);
});

test('adding to cart handles backend 409 stock change by showing card error and refreshing stock', async () => {
    const prod = { id: 7, ten: 'Táo Fuji', danh_muc_id: 1, ten_danh_muc: 'Nhập khẩu', anh: '/images/tao.jpg', gia: 79000, quy_cach: '1 kg', sku_id: 71, mua: [], ton_kha_dung: 2, bien_the: [{ sku_id: 71, quy_cach: '1 kg', gia: 79000, ton_kha_dung: 2 }] };
    const refreshed = { ...prod, ton_kha_dung: 0, bien_the: [{ sku_id: 71, quy_cach: '1 kg', gia: 79000, ton_kha_dung: 0 }] };
    const { ctx, node } = createHarness({
        fetchImpl: async (url) => ({ ok: true, json: async () => (url === '/api/san-pham/7' ? refreshed : {}) }),
        postImpl: async () => { throw new Error('Sản phẩm tạm hết hàng.'); }
    });
    ctx.upsertProduct(ctx.mapStore(prod));
    const grid = node('#grid');
    ctx.bindProductGrid(grid);
    const card = node('card-7');
    card.dataset.productCard = '7';
    card.dataset.selectedSku = '71';
    const addBtn = { disabled: false, textContent: 'Thêm vào giỏ', closest: (s) => (s === '[data-add-card]' ? addBtn : (s === '[data-product-card]' ? card : null)) };
    await grid.listeners.click[0]({ target: { closest: (s) => (s === '[data-add-card]' ? addBtn : null) } });
    assert.equal(node('card-7 [data-card-feedback]').textContent, 'Sản phẩm tạm hết hàng.');
    assert.equal(node('card-7 [data-stock-badge]').textContent, 'Hết hàng');
    assert.equal(node('card-7 [data-add-card]').disabled, true);
});

test('homepage filter tabs fetch only filtered group and update view-all link', async () => {
    const requestedUrls = [];
    const { ctx, node } = createHarness({
        fetchImpl: async (url) => {
            requestedUrls.push(url);
            return {
                ok: true,
                json: async () => ({
                    danh_muc: [{ id: 10, ten: 'Nội địa', anh: '/images/xoai.jpg', so_san_pham: 24 }],
                    san_pham: [{
                        id: 16, ten: 'Xoài cát', mo_ta: '', danh_muc_id: 10, ten_danh_muc: 'Nội địa',
                        anh: '/images/xoai.jpg', gia: 89000, quy_cach: '1 kg', sku_id: 16, mua: ['summer'],
                        ton_kha_dung: 12, bien_the: [{ sku_id: 16, quy_cach: '1 kg', gia: 89000, ton_kha_dung: 12 }]
                    }]
                })
            };
        }
    });
    await ctx.initHome();
    const filterHost = node('[data-home-filters]');
    const catTab = { dataset: { filterKey: 'cat-10', filterCat: '10', filterSeason: '' } };
    filterHost.listeners.click[0]({ target: { closest: (s) => (s === '[data-filter-key]' ? catTab : null) } });
    await new Promise((r) => setTimeout(r, 10));
    assert.deepEqual(requestedUrls, ['/api/trang-chu', '/api/trang-chu?danhMucId=10']);
    assert.equal(node('[data-featured-view-all]').href, '/san-pham?cat=10');
});

test('homepage populates seasonal spotlight and season picker filters', async () => {
    const requestedUrls = [];
    const { ctx, node } = createHarness({
        fetchImpl: async (url) => {
            requestedUrls.push(url);
            return {
                ok: true,
                json: async () => ({
                    danh_muc: [
                        { id: 10, ten: 'Nội địa', anh: '/images/catalog/chuoi.jpg', so_san_pham: 24 },
                        { id: 11, ten: 'Nhập khẩu', anh: '/images/catalog/dau.jpg', so_san_pham: 11 }
                    ],
                    san_pham: [{
                        id: 44, ten: 'Dâu tây', mo_ta: 'Dâu tây tươi chọn lọc.', danh_muc_id: 11, ten_danh_muc: 'Nhập khẩu',
                        anh: '/images/catalog/dau.jpg', gia: 150000, quy_cach: '500 g', sku_id: 44, mua: ['spring', 'summer', 'autumn', 'winter'],
                        ton_kha_dung: 12, bien_the: [{ sku_id: 44, quy_cach: '500 g', gia: 150000, ton_kha_dung: 12 }]
                    }]
                })
            };
        }
    });
    await ctx.initHome();
    assert.equal(node('#home-season-spotlight').hidden, false);
    assert.match(node('[data-season-spotlight]').innerHTML, /Dâu tây/);

    const seasonPicker = node('[data-season-picker]');
    const summerTile = { dataset: { seasonPick: 'summer' } };
    seasonPicker.listeners.click[0]({ target: { closest: (s) => (s === '[data-season-pick]' ? summerTile : null) } });
    await new Promise((r) => setTimeout(r, 10));
    assert.deepEqual(requestedUrls, ['/api/trang-chu', '/api/trang-chu?mua=summer']);
    assert.equal(node('[data-featured-view-all]').href, '/san-pham?mua=summer');
    assert.match(node('[data-featured-subtitle]').textContent, /vụ Hạ/);
});
