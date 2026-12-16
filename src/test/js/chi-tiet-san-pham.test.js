const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

test('Khách mở chi tiết combo từ trang chủ và vẫn cần đăng nhập khi thanh toán', () => {
    const clicks = [];
    const document = {
        body: { classList: { contains: () => false } },
        getElementById: (id) => id === 'loginModal' ? {} : null,
        querySelectorAll: () => [],
        addEventListener(type, listener) {
            if (type === 'click') clicks.push(listener);
        }
    };
    const context = vm.createContext({
        document, URLSearchParams, location: new URL('https://shop.test/'),
        MutationObserver: class { observe() {} }
    });
    vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js/shared/ui.js'), 'utf8'), context);
    const opened = [];
    context.openModal = (id) => opened.push(id);
    function clickLink(path) {
        const link = new URL(path, context.location);
        const target = {
            closest: (selector) => selector === 'a[href]' ? link : null,
            classList: { contains: () => false }
        };
        const event = { target, preventDefault() { this.prevented = true; } };
        clicks.forEach((handler) => handler(event));
        return Boolean(event.prevented);
    }
    assert.equal(clickLink('/combo/19'), false);
    assert.equal(clickLink('/thanh-toan'), true);
    assert.deepEqual(opened, ['loginModal']);
});

async function openCombo(anh, detail) {
    const combo = { id: 19, ten: 'Cam & táo', anh, gia: 75000, so_luong_con_ban: 3,
        han_gan_nhat: '2027-04-18', so_thanh_phan: 1,
        thanh_phan: [{ ten_san_pham: 'Cam', so_luong_trong_combo: 2, so_luong: 500, don_vi: 'g' }] };
    const host = { dataset: { comboDetail: '19' }, addEventListener() {} };
    const target = detail ? '[data-combo-detail]' : '[data-combo-list]';
    const document = {
        body: { dataset: {} }, addEventListener() {}, getElementById: () => null, querySelectorAll: () => [],
        querySelector: (sel) => sel === target || sel === '[data-combo-strip]' ? host : null
    };
    const context = vm.createContext({
        document, MutationObserver: class { observe() {} },
        fetch: async (url) => ({ ok: true, json: async () => url === '/api/combo/19' ? combo : [combo] })
    });
    for (const script of ['shared/ui.js', 'demo/cua-hang.js', 'customer/combo-cong-khai.js']) {
        vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js', script), 'utf8'), context);
    }
    await new Promise(setImmediate);
    return host.innerHTML;
}

test('Danh sách và chi tiết combo hiện ảnh riêng hoặc ô Chưa có ảnh', async () => {
    for (const detail of [true, false]) {
        const html = await openCombo('/uploads/combo.jpg', detail);
        assert.match(html, /<img src="\/uploads\/combo.jpg" alt="Cam &amp; táo"/);
        assert.doesNotMatch(html, /Hạn gần nhất|2027|Chưa có ảnh/);
        assert.match(html, /data-combo-add="19"/);
        if (detail) assert.match(html, /Hàng tồn kho: 3 combo/);
        const missing = await openCombo(null, detail);
        assert.match(missing, /Chưa có ảnh/);
        assert.doesNotMatch(missing, /<img/);
    }
});

async function openProduct(description, selectedId = 1, detail = {}, search = '') {
    const scripts = join(__dirname, '../../main/resources/static/js');
    const elements = new Map();
    const products = [
        { id: 1, ten: 'Dâu tây', danh_muc_id: 10, ten_danh_muc: 'Nhập khẩu', gia: 50000 },
        { id: 2, ten: 'Táo', danh_muc_id: 10, gia: 45000 },
        { id: 3, ten: 'Dâu tây Đà Lạt', danh_muc_id: 20, gia: 55000 },
        { id: 4, ten: 'Dâu tằm', danh_muc_id: 20, gia: 60000 },
        { id: 5, ten: 'Cam sành', danh_muc_id: 20, gia: 35000 },
        { id: 6, ten: 'Cam vàng', danh_muc_id: 10, gia: 72000 },
        { id: 7, ten: 'Cam đỏ', danh_muc_id: 10, gia: 69000 },
        { id: 8, ten: 'Táo Fuji', danh_muc_id: 10, gia: 79000 },
        { id: 9, ten: 'Táo ta', danh_muc_id: 20, gia: 38000 },
        { id: 10, ten: 'Dưa hấu', danh_muc_id: 20, gia: 18000 },
        { id: 11, ten: 'Dưa lưới', danh_muc_id: 20, gia: 65000 },
        { id: 12, ten: 'Dưa hấu ruột vàng', danh_muc_id: 10, gia: 28000 },
        { id: 13, ten: 'Dâu', danh_muc_id: 20, gia: 62000 }
    ];
    const document = {
        body: { dataset: { productId: String(selectedId) } },
        addEventListener() {},
        getElementById() { return null; },
        querySelectorAll() { return []; },
        querySelector(key) {
            if (!elements.has(key)) elements.set(key, {
                hidden: false, value: 1, dataset: {}, querySelectorAll: () => [],
                querySelector: (key) => document.querySelector(key),
                classList: { add() {}, remove() {}, toggle() {} },
                setAttribute() {},
                addEventListener(event, handler) { this[event] = handler; },
                removeAttribute() {}
            });
            return elements.get(key);
        }
    };
    const context = vm.createContext({
        document,
        setTimeout() {}, clearTimeout() {}, location: new URL("https://shop.test/san-pham/" + selectedId + search), URLSearchParams,
        MutationObserver: class { observe() {} },
        postJson: async (url, data) => { elements.set('cartRequest', { url, ...data }); },
        fetch: async (url) => ({
            ok: true,
            json: async () => url === '/api/san-pham/' + selectedId ? {
                ...products.find((p) => p.id === selectedId), mo_ta: description, mua: ['winter'],
                sku_id: 42, quy_cach: '1 kg', bien_the: [], ...detail
            } : products
        })
    });
    for (const name of ['shared/ui.js', 'demo/cua-hang.js']) {
        vm.runInContext(readFileSync(join(scripts, name), 'utf8'), context);
    }
    await vm.runInContext('toast = () => {}; initProductDetail()', context);
    return elements;
}

test('Ảnh sản phẩm hiện ngay trong chi tiết, thiếu ảnh thì hiện ô thay thế', async () => {
    const withPhoto = await openProduct('', 1, { anh: '/images/catalog/dau.jpg' });
    const html = withPhoto.get('.detail-gallery').innerHTML;
    assert.match(html, /<img src="\/images\/catalog\/dau.jpg" alt="Dâu tây"/);
    assert.doesNotMatch(html, /hidden|loading="lazy"/);
    const missing = await openProduct('');
    assert.match(missing.get('.detail-gallery').innerHTML, /Chưa có ảnh/);
});

test('Liên kết khuyến mãi mở và thêm đúng quy cách, kể cả khi có quy cách rẻ hơn', async () => {
    const elements = await openProduct('Dâu chín', 1, {
        bien_the: [
            { sku_id: 42, quy_cach: '1 kg', gia: 50000, ton_kha_dung: 8 },
            { sku_id: 43, quy_cach: '2 kg', gia: 80000, gia_goc: 95000, ton_kha_dung: 3,
                ket_thuc_khuyen_mai: new Date(Date.now() + 60000).toISOString() }
        ]
    }, '?sku=43');
    assert.match(elements.get('#detailPrice').innerHTML, /80.000 đ<\/strong><s>95.000 đ<\/s>/);
    assert.match(elements.get('#detailPrice').innerHTML, /Đến hết \d{2}:\d{2} ngày \d{2}\/\d{2}\/\d{4}/);
    assert.equal(elements.get('#detailStock').textContent, 'Hàng tồn kho: 3');
    await elements.get('#detailAdd').click();
    assert.equal(elements.get('cartRequest').sku_id, 43);
});

test('Đổi quy cách cập nhật tồn và giới hạn mua, không hiện hạn dùng', async () => {
    const elements = await openProduct('', 1, {
        bien_the: [
            { sku_id: 42, quy_cach: '1 kg', gia: 50000, ton_kha_dung: 8 },
            { sku_id: 43, quy_cach: '2 kg', gia: 95000, ton_kha_dung: 3, han_gan_nhat: '2027-04-18' }
        ]
    });
    const variants = elements.get('#detailVariants');
    assert.equal(variants.hidden, false);
    variants.click({ target: { closest: () => ({ dataset: { detailSku: '43' } }) } });
    assert.equal(elements.get('#detailStock').textContent, 'Hàng tồn kho: 3');
    assert.equal(elements.get('#detailQty').max, '3');
    assert.equal(elements.get('#detailPrice').textContent, '95.000 đ /2 kg');
    assert.doesNotMatch(variants.innerHTML, /Hạn|2027|tồn kho/);
});

test('Hiện mô tả DB và ưu tiên dâu tây cùng loại dù khác danh mục', async () => {
    const elements = await openProduct('Dâu tây tươi\nĐóng hộp 500 g');
    assert.equal(elements.get('#detailDesc').textContent, 'Dâu tây tươi\nĐóng hộp 500 g');
    assert.equal(elements.get('#detailSeasons').textContent, 'Mùa vụ: Đông');
    const related = elements.get('#relatedGrid').innerHTML;
    assert.match(related, /Dâu tây Đà Lạt/);
    assert.doesNotMatch(related, /Táo|Cam|Dâu tằm/);
    assert.doesNotMatch(related, /href="\/san-pham\/1"/);
});

for (const [fruit, group] of Object.entries({
    'Dâu tây': [1, 3, 13], 'Cam': [5, 6, 7], 'Táo': [2, 8, 9], 'Dưa hấu': [10, 12]
})) {
    test(fruit + ' chỉ gợi ý các sản phẩm cùng loại theo cả hai chiều', async () => {
        for (const id of group) {
            const elements = await openProduct('', id);
            const html = elements.get('#relatedGrid').innerHTML;
            const ids = Array.from(html.matchAll(/data-product-card="(\d+)"/g), (match) => Number(match[1]));
            assert.deepEqual(ids, group.filter((other) => other !== id));
            assert.equal(elements.get('#relatedProducts').hidden, false);
        }
    });
}

test('Ẩn gợi ý nếu không có sản phẩm cùng loại', async () => {
    const elements = await openProduct('', 11);
    assert.equal(elements.get('#relatedProducts').hidden, true);
    assert.equal(elements.get('#relatedGrid').innerHTML, '');
});

test('Hiện thông báo khi DB chưa có mô tả', async () => {
    const elements = await openProduct('   ');
    assert.equal(elements.get('#detailDesc').textContent, 'Sản phẩm chưa có mô tả.');
});

test('Dùng giá, tồn và mã thêm giỏ của cùng SKU, ẩn hạn dùng và bỏ tồn lặp', async () => {
    const elements = await openProduct('Dâu tươi', 1, {
        sku_id: 82, gia: 87300, quy_cach: '350 g', het_hang: false,
        bien_the: [
            { sku_id: 81, so_luong_con_ban: 4, han_gan_nhat: '2027-04-03' },
            { sku_id: 82, so_luong_con_ban: 64, han_gan_nhat: '2027-04-18' }
        ]
    });
    assert.equal(elements.get('#detailPrice').textContent, '87.300 đ /350 g');
    assert.equal(elements.get('#detailStock').textContent, 'Hàng tồn kho: 64');
    assert.doesNotMatch(elements.get('#detailVariants').innerHTML, /Hạn|2027|gói|tồn kho|stock-badge/);
    assert.equal(elements.get('#detailAdd').disabled, false);
    elements.get('#detailQty').value = 80;
    await elements.get('#detailAdd').click();
    assert.deepEqual(elements.get('cartRequest'), { url: '/api/gio-hang/dong', sku_id: 82, so_luong: 64 });
});

test('Tồn bằng 0 khóa mua và không hiện hạn của lô hết hàng', async () => {
    const elements = await openProduct('', 1, {
        het_hang: true, bien_the: [{ sku_id: 42, so_luong_con_ban: 0, han_gan_nhat: null }]
    });
    assert.equal(elements.get('#detailStock').textContent, 'Hết hàng');
    assert.equal(elements.get('#detailVariants').hidden, true);
    assert.equal(elements.get('#detailAdd').disabled, true);
    assert.equal(elements.get('#detailQty').disabled, true);
});

test('Không lấy tồn từ mã khác khi thiếu dữ liệu mã đang bán', async () => {
    const elements = await openProduct('', 1, {
        het_hang: false, bien_the: [{ sku_id: 99, so_luong_con_ban: 10 }]
    });
    assert.equal(elements.get('#detailStock').textContent, 'Chưa tải được số lượng còn bán.');
    assert.equal(elements.get('#detailAdd').disabled, true);
});
