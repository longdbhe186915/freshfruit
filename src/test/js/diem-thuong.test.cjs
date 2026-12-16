const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

test('Trang điểm thưởng hiển thị hạng và điểm xét hạng từ API', async () => {
    const controls = {
        '#pointStats': {},
        '#pointRule': {},
        '#pointHistory': {}
    };
    const summary = {
        soDu: 100, daTich: 120, daDung: 40, diemMoiVnd: 10000, vndMoiDiem: 1000,
        tranPhanTram: 20, diemXetHang: 120,
        hangThanhVien: { ma: 'silver', ten: 'Bạc', heSo: 1.2 }
    };
    const context = vm.createContext({
        document: { addEventListener() {} },
        $: (selector) => controls[selector],
        num: String,
        money: String,
        esc: String,
        toast() {},
        fetch: async (url) => ({
            json: async () => url === '/api/ho-so/diem'
                ? summary
                : { lichSu: [] }
        })
    });

    vm.runInContext(readFileSync(join(__dirname, '../../main/resources/static/js/customer/diem-thuong.js'), 'utf8'), context);
    await new Promise((resolve) => setImmediate(resolve));

    assert.match(controls['#pointStats'].innerHTML, /Hạng thành viên/);
    assert.match(controls['#pointStats'].innerHTML, /Bạc/);
    assert.match(controls['#pointStats'].innerHTML, /x1,2/);
    assert.match(controls['#pointStats'].innerHTML, /Điểm xét hạng: 120/);
});
