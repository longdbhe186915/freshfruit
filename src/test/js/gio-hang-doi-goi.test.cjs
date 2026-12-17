// Trang giỏ (customer/gio-hang.js): hỏi khách khi có gói cùng loại nặng hơn mà không đắt hơn: Mua thêm, Đổi, Từ chối.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

async function trang(dong) {
    const controls = {};
    const $ = (id) => controls[id] ??= { innerHTML: '', textContent: '', addEventListener() {} };
    const handlers = {};
    const requests = [];
    const store = {};
    const context = vm.createContext({
        $, document: { addEventListener(event, handler) { handlers[event] = handler; } },
        sessionStorage: { getItem: (k) => store[k] ?? null, setItem: (k, v) => { store[k] = v; } },
        money: (n) => `${n} đ`, num: String, esc: String, toast() {}, schedulePriceRefresh() {}, updateCartBadge() {},
        openModal() {}, openConfirm() {}, closeModalFrom() {}, DH: { thumb: () => '', baoMuaLai() {} },
        fetch: async () => ({ ok: true, json: async () => ({ dong }) }),
        postJson: async (url, body, method) => { requests.push({ url, body, method }); }
    });
    vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js/customer/gio-hang.js'), 'utf8'), context);
    await new Promise((resolve) => setImmediate(resolve));
    const bam = async (attr, id) => {
        const el = { dataset: { swap: { swap: id }, 'swap-add': { swapAdd: id }, 'swap-skip': { swapSkip: id } }[attr] };
        handlers.click({ target: { closest: (sel) => (sel === `[data-${attr}]` ? el : null) } });
        await new Promise((resolve) => setImmediate(resolve));
    };
    return { body: () => $('#cartBody').innerHTML, requests, bam };
}

const tao = { id: 5, ten: 'Táo', sku_id: 1, so_luong_quy_cach: 10, don_vi: 'kg', so_luong: 2, gia_hien_tai: 210000, gia_luc_them: 210000,
    con_ban: true, ton_kha_dung: 9, goi_y_doi: { sku_id: 2, so_luong_quy_cach: 12, don_vi: 'kg', gia: 200000, gia_goc: 230000, tiet_kiem: 20000, them_kg: 4 } };

test('Dòng có gói lợi hơn thì hỏi khách, bấm Đổi gửi PATCH với sku mới và số lượng hiện tại', async () => {
    const { body, requests, bam } = await trang([tao]);
    assert.match(body(), /Có sản phẩm cùng loại gói 12 kg đang giảm còn 200000 đ\. Quý khách có muốn mua thêm hay đổi sang gói 12 kg không\?/);
    await bam('swap', '5');
    assert.deepEqual(JSON.parse(JSON.stringify(requests)), [{ url: '/api/gio-hang/dong/5', body: { sku_id: 2, so_luong: 2 }, method: 'PATCH' }]);
});

test('Bấm Mua thêm thì thêm 1 gói mới vào giỏ, giữ dòng cũ', async () => {
    const { requests, bam } = await trang([tao]);
    await bam('swap-add', '5');
    assert.deepEqual(JSON.parse(JSON.stringify(requests)), [{ url: '/api/gio-hang/dong', body: { sku_id: 2, so_luong: 1 } }]);
});

test('Gói mới không khuyến mãi thì ghi chỉ kèm giá', async () => {
    const { body } = await trang([{ ...tao, goi_y_doi: { ...tao.goi_y_doi, gia_goc: null } }]);
    assert.match(body(), /gói 12 kg chỉ 200000 đ/);
});

test('Bấm Từ chối thì giữ nguyên giỏ, ẩn câu hỏi của dòng đó', async () => {
    const { body, bam } = await trang([tao]);
    await bam('swap-skip', '5');
    assert.doesNotMatch(body(), /cart-swap/);
});

test('Dòng không có gợi ý thì không hiện gì', async () => {
    const { body } = await trang([{ ...tao, goi_y_doi: undefined }]);
    assert.doesNotMatch(body(), /cart-swap/);
});
