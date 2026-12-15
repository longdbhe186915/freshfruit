const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

async function profile() {
    const controls = {};
    const requests = [];
    const $ = (id) => controls[id] ??= {
        value: '', addEventListener(event, handler) { this[event] = handler; },
        setCustomValidity(message) { this.validationMessage = message; },
        reportValidity() {}, reset() {}, replaceChildren() {}
    };
    const data = {
        '/api/ho-so': {},
        '/api/ho-so/danh-muc-dia-chi': {
            tinh: [{ code: '1', name: 'Hà Nội' }], xa_giao: [{ code: '4', name: 'Phường Ba Đình' }]
        },
        '/api/ho-so/dia-chi': [{ id: 7, ten_nguoi_nhan: 'Lan', sdt: '0912345678', dia_chi: '12 Phố Huế, Phường Ba Đình, Hà Nội' }]
    };
    const context = vm.createContext({
        $, Option: class {}, openModal() {}, closeModalFrom() {}, toast() {},
        boDau: (text) => text.toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replaceAll('đ', 'd'),
        fetch: async (url) => ({ ok: true, json: async () => data[url] }),
        postJson: async (url, body, method) => { requests.push({ url, body, method }); return { id: 8 }; },
        openConfirm: (message, confirm) => { controls.confirm = confirm; }
    });
    vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js/customer/ho-so.js'), 'utf8'), context);
    await new Promise((resolve) => setImmediate(resolve));
    const edit = () => $('#addrList').click({ target: { closest: () => ({ dataset: { addrEdit: '7' } }) } });
    return { $, controls, requests, edit };
}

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
