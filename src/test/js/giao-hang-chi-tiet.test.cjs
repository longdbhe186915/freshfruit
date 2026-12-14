const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync('src/main/resources/static/js/shared/giao-hang-chi-tiet.js', 'utf8');
const escape = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&':'&amp;', '<':'&lt;', '>':'&gt;', '"':'&quot;', "'":'&#39;' })[c]);
const fixture = () => ({
    van_don: { ma_van_don:'VD-1', ma_don:'DH-1', trang_thai:'delivered', nguoi_nhan:'Khách', sdt:'0900000000',
        dia_chi:'Hà Nội', ten_vung:'Cầu Giấy', ngay_giao:'2026-12-14', phuong_thuc:'cod', thanh_toan:'paid', tong_tien:120000,
        phan_cong_luc:'2026-12-14T00:00:00.000000Z', trang_thai_don:'delivered' },
    dong_hang: [{ ten:'Táo', la_combo:0, sku:'SKU-1', quy_cach:1, don_vi:'kg', so_luong:2, don_gia:50000, thuc_tra:100000 }],
    lich_su: [{ lan_giao:1, ket_qua:'success', cod_thu:120000, bat_dau:'2026-12-14T00:00:00Z', ket_thuc:'2026-12-14T01:00:00Z',
        nhan_vien:'Shipper', ghi_chu:'Đã nhận đủ', anh:['/uploads/proof.webp'] }]
});
async function page({ shop=false, query='?id=1', data=fixture(), status=200 } = {}) {
    const nodes = new Map();
    const node = selector => {
        if (!nodes.has(selector)) nodes.set(selector, { innerHTML:'', textContent:'', hidden:false,
            addEventListener(event, handler) { this[event] = handler; } });
        return nodes.get(selector);
    };
    const requests=[];
    vm.runInNewContext(source, {
        URL, URLSearchParams, Date, Number, encodeURIComponent,
        document: { body:{dataset:{admin:String(shop)}}, querySelector:node },
        location:{ search:query, pathname:shop?'/staff/giao-hang':'/field-staff/giao-hang', origin:'http://localhost:8080' },
        $:node, esc:escape, money:n=>`${n} đ`, fmtDate:s=>s, num:n=>String(n),
        fetch:async url=> { requests.push(url);return { ok:status===200, status, redirected:false, json:async()=>data }; }
    });
    await new Promise(setImmediate);
    return { node, requests, html:()=>node('#ngocContent').innerHTML };
}
test('both roles use the right endpoint, display history, UTC times and back link', async () => {
    for (const shop of [true,false]) {
        const p=await page({shop});
        assert.equal(p.requests[0],shop?'/api/quan-tri/van-don/1':'/api/giao-hang/1');
        assert.match(p.html(),/Lần giao 1/);
        assert.match(p.html(),/07:00:00/);
        assert.match(p.html(),/120000 đ/);
        assert.match(p.node('#ngocActions').innerHTML,/Quay lại danh sách/);
        assert.equal(p.node('#ngocToolbar').hidden,true);
    }
});
test('escapes notes, recipient and item names; blocks script URLs for images', async () => {
    const data=fixture();
    data.van_don.nguoi_nhan='<script>alert(1)</script>';
    data.dong_hang[0].ten='<img onerror=alert(1)>';
    data.lich_su[0].ghi_chu='<script>alert(2)</script>';
    data.lich_su[0].anh=['javascript:alert(1)','data:text/html,evil','/uploads/proof.webp'];
    const p=await page({data});
    assert.ok(!p.html().includes('<script>'));
    assert.ok(!p.html().includes('<img onerror'));
    assert.match(p.html(),/&lt;script&gt;/);
    assert.ok(!p.html().includes('href="javascript:'));
    assert.ok(!p.html().includes('href="data:'));
    assert.match(p.html(),/http:\/\/localhost:8080\/uploads\/proof.webp/);
});
test('reschedule history renders appointment and escapes the persisted reason', async () => {
    const data = fixture();
    data.van_don.trang_thai = 'rescheduled';
    data.lich_hen = [{ hen_lai_luc: '2099-01-01T01:30:00Z', ly_do: '<script>bad</script>', nguoi_hen: 'staff@test', lan_giao: 1 }];
    const p = await page({ data });
    assert.match(p.html(), /Lịch sử hẹn giao lại/);
    assert.match(p.html(), /08:30:00/);
    assert.match(p.html(), /&lt;script&gt;bad/);
    assert.ok(!p.html().includes('<script>'));
});

test('empty history, unassigned shipment and combo row render without errors', async () => {
    const data=fixture(); data.lich_su=[]; data.van_don.nhan_vien=null;
    data.dong_hang=[{ ten:'Combo',la_combo:1,so_luong:1,don_gia:20000,thuc_tra:20000 }];
    const p=await page({data});
    assert.match(p.html(),/Chưa có lần giao nào/);
    assert.match(p.html(),/Chưa phân công/);
    assert.ok(!p.html().includes('undefined'));
});
test('not found shows recovery and keeps the back link; invalid IDs do not fetch', async () => {
    const p=await page({status:404});
    assert.match(p.html(),/Không tìm thấy vận đơn/);
    assert.match(p.html(),/Thử lại/);
    assert.match(p.node('#ngocActions').innerHTML,/Quay lại danh sách/);
    await p.node('[data-retry-shipment]').click();
    assert.equal(p.requests.length,2);
    const invalid=await page({query:'?id=abc'});
    assert.equal(invalid.requests.length,0);
    assert.match(invalid.html(),/không hợp lệ/);
});
test('displays handed_over state and handover time in Asia/Ho_Chi_Minh', async () => {
    const data=fixture();
    data.van_don.trang_thai='handed_over';
    data.van_don.ban_giao_luc='2026-12-14T02:30:00.000000Z';
    data.lich_su=[];
    const p=await page({shop:true,data});
    assert.match(p.html(),/Đã bàn giao/);
    assert.match(p.html(),/09:30:00/);
    assert.match(p.node('#ngocActions').innerHTML,/Quay lại danh sách/);
});
test('displays returning metadata escaped while keeping delivery history and COD', async () => {
    const data=fixture();
    data.van_don.trang_thai='returning';
    data.van_don.yeu_cau_hoan_luc='2026-12-15T02:15:00.000000Z';
    data.van_don.yeu_cau_hoan_boi='staff@freshfruit.test';
    data.van_don.yeu_cau_hoan_ly_do='<img onerror=alert(1)> Khách từ chối';
    data.lich_su=[{ lan_giao:1, ket_qua:'failed', ly_do_that_bai:'refused', cod_thu:null, bat_dau:'2026-12-14T00:00:00Z', ket_thuc:'2026-12-14T01:00:00Z',
        nhan_vien:'Shipper', ghi_chu:'Ghi chú cũ giữ nguyên', anh:[] }];
    const p=await page({shop:false,data});
    assert.match(p.html(),/Chờ hoàn kho/);
    assert.match(p.html(),/Yêu cầu hoàn kho/);
    assert.match(p.html(),/09:15:00/);
    assert.match(p.html(),/staff@freshfruit\.test/);
    assert.match(p.html(),/&lt;img onerror=alert\(1\)&gt; Khách từ chối/);
    assert.ok(!p.html().includes('<img onerror'));
    assert.match(p.html(),/Ghi chú cũ giữ nguyên/);
    assert.match(p.html(),/Lần giao 1/);
});
