const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

async function profile(page = 'ho-so', vouchers, pointSummary) {
    const controls = {};
    const requests = [];
    const $ = (id) => controls[id] ??= {
        value: '', addEventListener(event, handler) { this[event] = handler; },
        setCustomValidity(message) { this.validationMessage = message; },
        reportValidity() {}, reset() {}, replaceChildren() {}
    };
    const data = {
        '/api/ho-so': {},
        '/api/gio-hang': { dong: [{ ten: 'Cam', gia_hien_tai: 50000, so_luong: 1 }] },
        '/api/ho-so/tuy-chon-giao-hang': { vung: [] },
        '/api/ho-so/voucher': vouchers ?? [{ id: 21, code: 'CAM', name: 'Cam', status_code: 'active', da_dung: 0,
            total_quantity: 5, min_order_value: 50000, discount_type_code: 'amount', discount_value: 3000 },
        { id: 22, code: 'PAUSED', name: 'Tạm dừng', status_code: 'paused', da_dung: 0,
            total_quantity: 5, min_order_value: 0, discount_type_code: 'amount', discount_value: 3000 }],
        '/api/ho-so/diem': pointSummary ?? { soDu: 247, vndMoiDiem: 1000, tranPhanTram: 20 },
        '/api/dat-hang/ngay-giao?dia_chi_id=7': [],
        '/api/dat-hang/ngay-giao?dia_chi_id=8': [{ ngay: '2027-01-02', chon_duoc: true }],
        '/api/ho-so/danh-muc-dia-chi': {
            tinh: [{ code: '1', name: 'Hà Nội' }], xa_giao: [{ code: '4', name: 'Phường Ba Đình' }]
        },
        '/api/ho-so/dia-chi': [{ id: 7, ten_nguoi_nhan: 'Lan', sdt: '0912345678', dia_chi: '12 Phố Huế, Phường Ba Đình, Hà Nội' }]
    };
    const context = vm.createContext({
        crypto: { randomUUID: () => 'test' }, document: { addEventListener() {} },
        sessionStorage: { getItem: () => null, removeItem() {} },
        money: String, num: String, esc: String,
        schedulePriceRefresh(items, refresh) { controls.refreshPrices = refresh; },
        $, Option: class {}, openModal() {}, closeModalFrom() {}, toast() {},
        boDau: (text) => text.toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replaceAll('đ', 'd'),
        fetch: async (url) => ({ ok: true, json: async () => data[url] }),
        postJson: async (url, body, method) => {
            requests.push({ url, body, method });
            if (url === '/api/dat-hang/tinh-tam') {
                return { phi_co_ban: 0, phu_phi_lo: 0, con_thieu_de_mien_phi: 0,
                    giamVoucher: 0, giamDiem: 0, tongTien: 50000,
                    diemKhaDung: Math.max(0, data['/api/ho-so/diem'].soDu), diemToiDa: 7, tranPhanTram: 20 };
            }
            if (url === '/api/ho-so/dia-chi' && method === 'POST') {
                data[url].push({ id: 8, ...body, dia_chi: body.dia_chi + ', Phường Ba Đình, Hà Nội' });
            }
            return { id: 8 };
        },
        openConfirm: (message, confirm) => { controls.confirm = confirm; }
    });
    for (const script of ['dia-chi', page]) {
        vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js/customer', script + '.js'), 'utf8'), context);
    }
    await new Promise((resolve) => setImmediate(resolve));
    const edit = () => $('#addrList').click({ target: { closest: () => ({ dataset: { addrEdit: '7' } }) } });
    return { $, controls, requests, edit, data };
}

test('Chỉ nhập số nhà và đường sau khi chọn thành phố và phường được giao', async () => {
    const { $, requests } = await profile();
    $('#addAddress').click();
    assert.equal($('#addrWard').disabled, true);
    assert.equal($('#addrLine').disabled, true);
    $('#addrProvince').value = '1';
    $('#addrProvince').change();
    assert.equal($('#addrWard').disabled, false);
    assert.equal($('#addrLine').disabled, true);
    assert.equal($('#addrSubmit').disabled, true);
    $('#addrWard').value = '4';
    $('#addrWard').change();
    assert.equal($('#addrLine').disabled, false);
    $('#addrProvince').value = '79';
    $('#addrProvince').change();
    assert.equal($('#addrWard').value, '');
    assert.equal($('#addrLine').disabled, true);
    await $('#addrForm').submit({ preventDefault() {} });
    assert.equal(requests.length, 0);
});

test('Thanh toán chọn địa chỉ vừa thêm và tính lại phí với voucher đã chọn', async () => {
    const { $, requests } = await profile('thanh-toan');
    requests.length = 0;
    $('#ckVoucher').value = '21';
    $('#addAddress').click();
    assert.equal($('#addrDelete').hidden, true);
    $('#addrProvince').value = '79';
    $('#addrProvince').change();
    assert.equal($('#addrSubmit').disabled, true);
    $('#addrProvince').value = '1';
    $('#addrProvince').change();
    $('#addrWard').value = '4';
    $('#addrWard').change();
    assert.equal($('#addrSubmit').disabled, false);
    $('#addrName').value = 'Lan';
    $('#addrPhone').value = '0912345678';
    $('#addrLine').value = '12';
    await $('#addrForm').submit({ preventDefault() {} });
    assert.equal(requests.length, 0);
    $('#addrLine').value = '12 Phố Huế';
    $('#addrLine').input();
    await $('#addrForm').submit({ preventDefault() {} });
    assert.equal(requests[0].body.tinh_ma, '1');
    assert.equal(requests[0].body.xa_ma, '4');
    assert.match($('#addrList').innerHTML, /value="8" checked/);
    assert.equal(requests[1].url, '/api/dat-hang/tinh-tam');
    assert.equal(requests[1].body.dia_chi_id, 8);
    assert.equal(requests[1].body.voucher_id, 21);
});

test('Khi hết khuyến mãi, thanh toán cập nhật giá và tính lại với voucher đang chọn', async () => {
    const { $, controls, requests, data } = await profile('thanh-toan');
    $('#ckVoucher').value = '21';
    data['/api/gio-hang'].dong[0].gia_hien_tai = 65000;
    await controls.refreshPrices();
    assert.match($('#ckVoucher').innerHTML, /value="21"/);
    assert.equal($('#ckSubtotal').textContent, '65000');
    assert.equal(requests.at(-1).body.voucher_id, 21);
    assert.equal(requests.at(-1).body.dia_chi_id, 7);
});

test('Thanh toán nhập điểm trực tiếp và không vượt trần server', async () => {
    const { $, controls, requests } = await profile('thanh-toan');
    assert.equal(controls.ckUsePoints, undefined);
    assert.equal($('#ckPoints').disabled, false);
    assert.equal(Number($('#ckPoints').max), 7);
    $('#ckPoints').value = '10';
    $('#ckPoints').input();
    assert.equal(Number($('#ckPoints').value), 7);
    assert.equal(requests.at(-1).body.diem_su_dung, 7);
});

test('Số dư âm sau thu hồi điểm không cho khách dùng điểm ở checkout', async () => {
    const { $ } = await profile('thanh-toan', undefined, { soDu: -15, vndMoiDiem: 1000, tranPhanTram: 20 });
    assert.equal($('#ckPoints').disabled, true);
    assert.equal(Number($('#ckPoints').max), 0);
    assert.match($('#ckPointHint').textContent, /âm 15 điểm do thu hồi điểm từ đơn hoàn/);
});

test('Dropdown voucher chỉ giữ mã khả dụng và không thêm lựa chọn mã hết hiệu lực', async () => {
    const { $ } = await profile('thanh-toan');
    assert.match($('#ckVoucher').innerHTML, /value="21"/);
    assert.doesNotMatch($('#ckVoucher').innerHTML, /PAUSED/);
});

test('Chỉ cho xóa khi sửa và đã xác nhận đúng địa chỉ', async () => {
    const { $, controls, requests, edit } = await profile();
    assert.doesNotMatch($('#addrList').innerHTML, /data-addr-delete/);
    $('#addAddress').click();
    assert.equal($('#addrDelete').hidden, true);
    await edit();
    assert.equal($('#addrDelete').hidden, false);
    $('#addrDelete').click();
    assert.equal(requests.length, 0);
    await controls.confirm();
    assert.deepEqual(requests, [{ method: 'DELETE', url: '/api/ho-so/dia-chi/7', body: undefined }]);
});

test('Chặn số nhà thiếu tên đường trước khi gửi và cho lưu sau khi sửa', async () => {
    const { $, requests, edit } = await profile();
    await edit();
    const line = $('#addrLine');
    assert.equal(line.value, '12 Phố Huế');
    assert.equal($('#addrSubmit').disabled, false);
    for (const value of ['12', '12A', 'Số nhà 12', '12 đường', 'Phố Huế']) {
        line.value = value;
        line.input();
        await $('#addrForm').submit({ preventDefault() {} });
        assert.match(line.validationMessage, /tên đường/);
    }
    assert.equal(requests.length, 0);
    line.value = '12A Phố Huế';
    line.input();
    assert.equal(line.validationMessage, '');
    await $('#addrForm').submit({ preventDefault() {} });
    assert.equal(requests[0].method, 'PATCH');
    assert.equal(requests[0].body.dia_chi, line.value);
});

test('Thêm địa chỉ cần tên đường kể cả khi đã chọn phường', async () => {
    const { $, requests } = await profile();
    $('#addAddress').click();
    $('#addrName').value = 'Lan';
    $('#addrPhone').value = '0912345678';
    $('#addrProvince').value = '1';
    $('#addrProvince').change();
    $('#addrWard').value = '4';
    $('#addrWard').change();
    $('#addrLine').value = '12';
    await $('#addrForm').submit({ preventDefault() {} });
    assert.equal(requests.length, 0);
    $('#addrLine').value = '12/3 đường Láng';
    $('#addrLine').input();
    await $('#addrForm').submit({ preventDefault() {} });
    assert.equal(requests[0].method, 'POST');
    assert.equal(requests[0].body.dia_chi, '12/3 đường Láng');
    assert.equal(requests[0].body.xa_ma, '4');
});
