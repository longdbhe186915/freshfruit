const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

test('Màn cấu hình gửi đủ ngưỡng và hệ số của bốn hạng', async () => {
    const app = { innerHTML: '' };
    const customerHost = { innerHTML: '', addEventListener() {} };
    const form = {};
    const button = { disabled: false, parentElement: {} };
    const sent = [];
    const inputs = {
        diem_moi_vnd: '10000',
        vnd_moi_diem: '1000',
        tran_phan_tram: '20',
        diem_member: '0',
        he_so_member: '1',
        diem_silver: '500',
        he_so_silver: '1.2',
        diem_gold: '1000',
        he_so_gold: '1.5',
        diem_diamond: '2000',
        he_so_diamond: '2'
    };
    const tiers = [
        { ma: 'member', ten: 'Thành viên', diemToiThieu: 0, heSo: 1 },
        { ma: 'silver', ten: 'Bạc', diemToiThieu: 500, heSo: 1.2 },
        { ma: 'gold', ten: 'Vàng', diemToiThieu: 1000, heSo: 1.5 },
        { ma: 'diamond', ten: 'Kim Cương', diemToiThieu: 2000, heSo: 2 }
    ];
    const config = {
        diemMoiVnd: 10000, vndMoiDiem: 1000, tranPhanTram: 20, hangThanhVien: tiers
    };
    const host = (selector) => {
        if (selector === '#customerPoints') return customerHost;
        if (selector === '#ruleForm') return form;
        if (selector === 'button[type="submit"]') return button;
        if (selector === '[name="tuKhoa"]') return { value: '', addEventListener() {} };
        if (selector === '.pagination') return {};
        return {};
    };
    const BO = {
        app,
        params: () => new URLSearchParams(),
        get: async (url) => url === '/api/quan-tri/quy-tac-diem'
            ? config
            : { data: [], meta: { trang: 1, kichThuoc: 10, tong: 0 } },
        input: (name, label, options) =>
            `<label for="f-${name}">${label}</label><input id="f-${name}" name="${name}" value="${options.value}" ${options.attrs}>`,
        clearErrors() {},
        validate: () => true,
        send: async (url, body, method) => {
            sent.push({ url, body, method });
            return config;
        },
        serverError() {},
        clear: (element) => { element.boSeq = (element.boSeq || 0) + 1; return element.boSeq; },
        search: () => '<input name="tuKhoa">',
        setParam() {},
        on() {}
    };
    const context = vm.createContext({
        document: { body: { dataset: { page: 'owner-cau-hinh-diem' } } },
        BO,
        $: host,
        esc: String,
        num: String,
        toast() {},
        renderPagination() {},
        FormData: class {
            constructor() {}
            [Symbol.iterator]() { return Object.entries(inputs)[Symbol.iterator](); }
        }
    });

    vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js/shop-owner/cau-hinh-diem.js'), 'utf8'), context);
    await new Promise((resolve) => setImmediate(resolve));

    assert.match(app.innerHTML, /he_so_member/);
    assert.match(app.innerHTML, /diem_diamond/);
    assert.match(app.innerHTML, /name="diem_moi_vnd" value="10000" min="1000" step="1000" required/);
    assert.match(app.innerHTML, /name="vnd_moi_diem" value="1000" min="100" step="100" required/);
    await form.onsubmit({ preventDefault() {} });

    assert.equal(sent.length, 1);
    assert.equal(sent[0].method, 'PUT');
    assert.equal(JSON.stringify(sent[0].body.hang_thanh_vien), JSON.stringify([
        { ma: 'member', diem_toi_thieu: 0, he_so: 1 },
        { ma: 'silver', diem_toi_thieu: 500, he_so: 1.2 },
        { ma: 'gold', diem_toi_thieu: 1000, he_so: 1.5 },
        { ma: 'diamond', diem_toi_thieu: 2000, he_so: 2 }
    ]));
});
