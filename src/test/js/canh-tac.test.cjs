const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');

async function open(page, form, catalog, search = '') {
    let add, save, sent;
    const BO = {
        app: { insertAdjacentHTML() {} }, actions: { append() {} }, params: () => new URLSearchParams(search), today: () => '2026-12-01',
        select: () => '', input: (name, label, options) => options.value || '', field: () => '', num: Number,
        options: items => items.map(item => item[1]).join(','),
        get: async url => {
            const data = catalog[url.split('?')[0]] || [];
            return page === 'giong-cay' && !url.includes('san-pham') ? data : { data, meta: { tong: data.length } };
        },
        form(title, html, submit) { save = submit; return form; },
        async send(url, data) { sent = { url, data }; }
    };
    const shared = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared/canh-tac.js'), 'utf8');
    const CT = { ...vm.runInNewContext(shared + '\nCT', { document: { addEventListener() {} }, BO, esc: String }), catalog: async key => catalog[key] || [], listPage: config => { add = config.add[1]; }, api: x => x, text: () => '', cycleCols: [] };
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/farm-owner', page + '.js'), 'utf8');
    vm.runInNewContext(source, { document: { createElement: () => ({}) }, BO, CT, esc: String, toast: (msg, type) => { if (type === 'error') throw Error(msg); } });
    await add(() => {});
    return async data => { await save(data); return sent; };
}

test('Giống sinh từ sản phẩm và chờ Farm Owner bổ sung, không có nút tạo hay xóa', () => {
    const source=fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/farm-owner/giong-cay.js'),'utf8');
    let config;
    vm.runInNewContext(source,{CT:{text(){},listPage(c){config=c;}}});
    assert.equal(config.add,undefined);
    assert.deepEqual(Array.from(config.acts({id:5}),a=>a[0]),['Bổ sung']);
    assert.deepEqual(Array.from(config.acts({id:5,is_active:1,in_use:1,harvest_type:'single'}),a=>a[0]),['Chi tiết và sửa']);
});

test('Lọc quy trình, gợi ý lịch, gửi một yêu cầu gồm hai kế hoạch độc lập', async () => {
    const fields = { variety_id: { value: '7' }, procedure_id: {}, start_date: { valueAsDate: new Date('2026-12-01') },
        expected_harvest_date: { value: '', dataset: {} } };
    const selected = [{ value: '2' }, { value: '4' }];
    const form = { elements: fields, querySelectorAll: sel => sel.includes(':checked') ? selected : [],
        querySelector: () => ({}), addEventListener() {} };
    const save = await open('mua-vu', form, {
        'nha-kinh': selected.map(h => ({ id: h.value, status_code: 'active' })),
        'giong-cay': [{ id: 7, procedure_id:1, harvest_type:"multiple", aftercare_procedure_id:2, is_active: true, density: '1.5', expected_growth_days: 40, seed_source: { supplier: 'Vườn A', origin: 'Đà Lạt', lot_code: 'L11' } }],
        'quy-trinh-canh-tac': [1, 2].map(id => ({ id, procedure_type: id===1?'initial':'aftercare', status_code: 'active', name: 'QT' + id, version: 1 }))
    });
    assert.equal(fields.procedure_id.innerHTML, 'Trồng mới · QT1,Cây đang khai thác · QT2');
    assert.equal(fields.expected_harvest_date.value, '2027-01-10');
    fields.expected_harvest_date.value = '2027-01-12';
    fields.start_date.onchange();
    assert.equal(fields.expected_harvest_date.value, '2027-01-12');
    const result = await save({ variety_id: 7, procedure_id: 1 });
    assert.equal(result.url, 'mua-vu/tao-nhieu');
    assert.equal(result.data.plans.length, 2);
    assert.ok(result.data.plans.every(plan => !('seed_source' in plan)));
    assert.equal(result.data.plans[1].greenhouse_id, '4');
    assert.equal('planned_plants' in result.data.plans[1], false);
    assert.equal('area_m2' in result.data.plans[1], false);
    selected.length = 0;
    await assert.rejects(save({}), /Chọn ít nhất/);
});

function lotActions(actor, lot, BO) {
    let actions;
    const source = file => fs.readFileSync(path.join(__dirname, '../../main/resources/static/js', file + '.js'), 'utf8');
    const CT = { lotCols:[], listPage: config => { actions = config.acts; }, get: async () => lot, api: s => s };
    const qr = actor === 'farm-owner' ? source('shared/qrcode') + '\n' + source('shared/tem-qr') : '';
    vm.runInNewContext(qr + '\n' + source(actor + '/lo-thu-hoach'), {
        BO, CT, toast() {}, URL, esc: String, location: { origin: 'https://freshfruit.example', hostname: 'freshfruit.example' }
    });
    return Object.fromEntries(actions(lot, () => {}));
}

test('Field Staff chọn đúng lần bàn giao và xác nhận kg đạt', async () => {
    const lot = { id: 42, status_code: 'pending_qc', pending_count: 1, history: [
        { id: 5, received_kg: 0 }, { id: 6, handed_kg: 8, received_kg: null, recorded_at: '2026-12-15T10:30' }
    ] };
    let save, request;
    const kg = { validity: { valid: true } }, loss = {}, reason = {};
    const actions = lotActions('field-staff', lot, {
        select: () => '', input: () => '', kg: String,
        form(title, html, submit) {
            save = submit;
            return { elements: { handover: { value: '6' }, received_kg: kg, loss, rejection_reason: reason }, querySelector: () => ({}) };
        },
        send(url, body) { request = { url, body }; }
    });
    await actions['Xác nhận kg đạt']();
    assert.equal(kg.max, 8);
    assert.equal(reason.disabled, true);
    kg.value = '7.5';
    kg.oninput();
    assert.equal(loss.value, '0.5');
    assert.equal(reason.required, true);
    await assert.rejects(save({ handover: '6', received_kg: '7.5' }), /lý do/);
    assert.equal(request, undefined);
    await save({ handover: '6', received_kg: '7.5', rejection_reason: 'Dập' });
    assert.equal(request.body.rejection_reason, 'Dập');
    assert.equal(request.url, 'ban-giao/6/nhan-kho');
    assert.equal(request.body.received_kg, '7.5');
    assert.equal(actions['Bật QR'], undefined);
});

test('Chủ vườn chỉ có tem khi đã bật QR và lô đạt', () => {
    const lot = { id: 1, lot_code: 'TH-1', status_code: 'pending_qc', qr_code: 'ab-123', accepted_kg: 0 };
    let html;
    const BO = { modal(title, body) { html = body; return { querySelector: () => ({}) }; } };
    assert.equal(lotActions('farm-owner', lot, BO)['Bật QR'], undefined);
    Object.assign(lot, { status_code: 'passed', accepted_kg: 5, is_public_trace: 1 });
    const actions = lotActions('farm-owner', lot, BO);
    assert.equal(actions['Xác nhận kg đạt'], undefined);
    assert.equal(actions['Duyệt ảnh'], undefined);
    actions['Xem và in QR']();
    assert.match(html, /https:\/\/freshfruit.example\/truy-xuat\/ab-123/);
    assert.match(html, /<path d="M/);
    lot.status_code = 'locked';
    assert.equal(lotActions('farm-owner', lot, BO)['Xem và in QR'], undefined);
});

test('Chi tiết hiển thị ảnh nhật ký và thu hoạch, đóng ảnh trở lại đúng vị trí', () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared/canh-tac.js'), 'utf8');
    let click, opened, focused;
    const back = {};
    const dialog = { append() {}, querySelector: () => back, showModal() { opened = true; },
        close() { this.onclose(); }, remove() { opened = false; } };
    const document = { addEventListener(event, fn) { click = fn; }, createElement: () => dialog, body: { append() {} } };
    const ctx = { document, BO: { date: String, num: String, kg: String, badge: String }, esc: String };
    const ct = vm.runInNewContext(source + '\nCT', ctx);
    const html = ct.seasonDetail({ stages: [], records: [{ record_type_code: 'log', photos: ['/uploads/log.jpg'] }],
        harvests: [{ photos: ['/uploads/fruit.png'] }] });
    assert.match(html, /src="\/uploads\/log.jpg"/);
    assert.match(html, /src="\/uploads\/fruit.png"/);
    const button = { querySelector: () => ({ cloneNode() {} }), focus(options) { focused = options.preventScroll; } };
    click({ target: { closest: () => button } });
    assert.equal(opened, true);
    assert.match(dialog.innerHTML, /Quay lại/);
    back.onclick();
    assert.equal(opened, false);
    assert.equal(focused, true);
});

test('Quy trình đã áp dụng chỉ còn xem, quy trình trống cho sửa và xóa', () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/farm-owner/quy-trinh.js'), 'utf8');
    let actions;
    vm.runInNewContext(source, { CT: { text() {}, listPage(config) { actions = config.acts; } } });
    assert.equal(actions({ used: 1 }).map(a => a[0]).join(','), 'Chi tiết');
    assert.equal(actions({ used: 0 }).map(a => a[0]).join(','), 'Chi tiết,Sửa,Xóa');
});

test('Hủy trước ngày chỉ xác nhận và gửi yêu cầu trống', async () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared/canh-tac.js'), 'utf8');
    let request;
    const BO = { confirm: (_, __, ___, apply) => apply(), send: async (url, body) => { request = { url, body }; } };
    const ct = vm.runInNewContext(source + '\nCT', { BO, document: { addEventListener() {} } });
    await ct.closeSeason(12, () => {}, true);
    assert.match(request.url, /mua-vu\/12\/ket-thuc$/);
    assert.equal(Object.keys(request.body).length, 0);
});

test('Nhật ký tải đủ 101 mùa vụ, chỉ cho ghi ở vụ đang hoạt động', async () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared/canh-tac.js'), 'utf8');
    const elements = Object.fromEntries(['q','f0','f1','f2','f3','from','to','sort'].map(k => [k, { value: '', focus() {} }]));
    const form = { elements }, count = { classList: { toggle() {} } }, body = {}, clear = {};
    const location = { href: 'https://example.test/field-staff/nhat-ky' };
    const nodes = { 'tbody': body, '.farm-search': form, '[data-count]': count, '[data-clear]': clear, '.pagination': {} };
    const BO = { today: () => '2026-01-03', params: () => new URLSearchParams(), options: () => '', actions: {}, app: {}, date: String, badge: String, button: (name, label) => label, on() {},
        get: async url => {
            const first = url.endsWith('trang=1');
            return { data: Array.from({ length: first ? 100 : 1 }, (_, i) => ({
                id: first ? i + 1 : 101, active_stage_id: first ? null : 5, status_code: first ? 'completed' : 'growing', variety_name: 'Dưa'
            })), meta: { tong: 101 } };
        } };
    const ct = vm.runInNewContext(source + '\nCT', { BO, document: { addEventListener() {} }, URLSearchParams,
        esc: String, boDau: s => s.toLowerCase(), URL, location, history: { replaceState(_, __, url) { location.href = url.href; } },
        renderPagination() {}, $: selector => nodes[selector] });
    assert.equal(ct.diary().map(field => field[0]).join(','), 'note,photos');
    assert.equal(ct.diary().some(field => field[2] === 'select'), false);
    ct.staffSeasons(true);
    await new Promise(resolve => setImmediate(resolve));
    assert.doesNotMatch(BO.app.innerHTML, /data-season/);
    assert.equal(body.innerHTML.match(/Xem nhật ký/g)?.length, 101);
    assert.equal(body.innerHTML.match(/Ghi nhật ký/g)?.length, 1);
    assert.match(body.innerHTML, /#101/);
    elements.q.value = '#101';
    form.oninput({ target: { type: 'search' } });
    assert.equal(count.textContent, '1 / 101 kết quả');
    assert.match(ct.seasonUrl(101, true), /mua-vu.*q=%23101.*tu=nhat-ky/);
    clear.onclick();
    assert.equal(count.textContent, '101 / 101 kết quả');
    form.onclick({ target: { dataset: { days: '7' } } });
    assert.equal(elements.from.value, '2025-12-28');
    assert.equal(elements.to.value, '2026-01-03');
    elements.from.value = '2026-01-05';
    form.onchange({ target: { type: 'date' } });
    assert.match(count.textContent, /Ngày bắt đầu/);
});

test('Theo kỳ chỉ tính đúng hành động, tách kỳ trước, kỳ hiện tại và lịch cũ', () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared/canh-tac.js'), 'utf8');
    const ct = vm.runInNewContext(source + '\nCT', { document: { addEventListener() {} }, esc: String });
    const stage = { from: '2026-12-01', to: '2026-12-09', environment_guide: 'Mỗi 3 ngày · Tỉa lá · Bỏ lá già' };
    const water = { recorded_at: '2026-12-04T12:00', note: '[Chăm sóc] Tưới nước' };
    const trim = { ...water, note: '[Chăm sóc] Tỉa lá, Tưới nước\nGhi chú' };
    assert.match(ct.checks(stage, [water], '2026-12-04'), /Kỳ 2 · Chưa ghi · Thiếu 1 kỳ trước/);
    assert.match(ct.checks(stage, [trim], '2026-12-04'), /Kỳ 2 · Đã ghi/);
    assert.match(ct.checks(stage, [trim, trim], '2026-12-10'), /Thiếu 2 kỳ trước/);
    assert.match(ct.checks(stage, [], '2026-11-30'), /Chưa đến kỳ/);
    assert.equal(ct.parseGuide('Theo dõi cây').detail, 'Theo dõi cây');
});

test('Lô đã giao một phần không có nút bàn giao lần hai', () => {
    const lot = { id: 3, status_code: 'pending_qc', quantity_kg: 20, gia_nhap_kg: 30000, handed_kg: 10, pending_count: 1 };
    assert.equal(lotActions('field-staff', lot, {})['Bàn giao'], undefined);
    assert.ok(lotActions('field-staff', { ...lot, handed_kg: 0, pending_count: 0 }, {})['Xác nhận kg đạt']);
});

function searchPage(pathName, journal = false) {
    const shared = path.join(__dirname, '../../main/resources/static/js/shared');
    const normalize = fs.readFileSync(path.join(shared, 'ui.js'), 'utf8').match(/^const boDau = .*$/m)[0];
    const source = fs.readFileSync(path.join(shared, 'canh-tac.js'), 'utf8');
    const ct = vm.runInNewContext(normalize + '\n' + source + '\nCT', {
        document: { addEventListener() {} }, BO: { today: () => '2026-12-16' }
    });
    return (items, state) => Array.from(ct.filterRows(ct.filterIndex(ct.filterSpec(pathName, journal), items), state), x => x.id);
}

test('Tìm nhiều từ không dấu trên tên giống, nhà kính, phân biệt mất mùa với hủy', () => {
    const select = searchPage('mua-vu');
    const data = [1,2].map(id => ({ id, status_code: 'cancelled', lost: id === 1, greenhouse_name: 'Nhà số 5',
        variety_name: 'Dưa lưới', seed_source: { supplier: 'Đức Lâm' } }));
    assert.deepEqual(select(data, { q: ' luoi   dua nha ', f0: 'Mất mùa' }), [1]);
    assert.deepEqual(select(data, { f0: 'Đã hủy' }), [2]);
});

test('Khoảng ngày gồm hai đầu, lọc QR và ngày hết hạn trên lô, sắp xếp mới nhất', () => {
    const select = searchPage('lo-thu-hoach');
    const data = [1,2,3,4].map(id => ({ id, harvested_on: '2026-12-0' + id, status_code: 'passed',
        accepted_kg: 5, is_public_trace: id !== 3, expires_on: id === 4 ? '2026-12-15' : '2026-12-16' }));
    assert.deepEqual(select(data, { from: '2026-12-01', to: '2026-12-02', f2: 'Đã bật', sort: 'new' }), [2,1]);
    assert.deepEqual(select(data, { f0: 'Hết hạn' }), [4]);
    assert.deepEqual(select(data, { f0: 'Đã nhận đạt', f2: 'Chưa bật' }), [3]);
});

test('Lọc mức độ sự cố, quá hạn và mã vụ chính xác', () => {
    const select = searchPage('su-co');
    const data = [1,2,3].map(id => ({ id, crop_cycle_id: id === 2 ? 110 : 11, note: '[Nghiêm trọng] [Thiếu nước]',
        incident_status_code: 'open', overdue: id !== 3 }));
    Object.assign(data[1],{greenhouse_name:'Nhà kính Đông',variety_name:'Dưa lưới',greenhouse_code:'NK02'});
    assert.deepEqual(select(data, { q:'dong luoi NK02' }),[2]);
    assert.deepEqual(select(data, { q: '#11 nuoc', f1: 'Nghiêm trọng', f2: '7 ngày chưa cập nhật' }), [1]);
});

test('Khoảng ngày nhật ký bỏ các vụ chưa ghi, không nhầm ngày bắt đầu', () => {
    const select = searchPage('mua-vu', true);
    const data = [{ id: 2, last_record: '2026-12-10' }, { id: 3, start_date: '2026-12-01' }];
    assert.deepEqual(select(data, { to: '2026-12-10' }), [2]);
    assert.deepEqual(select(data, { f3: 'Chưa ghi' }), [3]);
});

test('Chỉ nhân viên thấy nút chuyển giai đoạn và ghi nhật ký đúng giai đoạn đang mở', () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared/canh-tac.js'), 'utf8');
    const BO = { date: String, today: () => '2026-12-17', num: Number, badge: String };
    const ct = vm.runInNewContext(source + '\nCT', { BO, esc: String, document: { addEventListener() {} } });
    const cycle = { id: 1, status_code: 'growing', cycle_stages: [
        {id:12, seq:1, name:'Gieo', status_code:'in_progress'}, {id:13, seq:2, name:'Cây con', status_code:'pending'}
    ], records: [{record_type_code:'log',cycle_stage_id:12,note:'Ghi riêng',photos:[]}] };
    const staff = ct.seasonDetail(cycle,true);
    assert.match(staff, /data-step="log" data-id="12"/);
    assert.doesNotMatch(staff, /data-id="13"/);
    assert.equal(staff.split('Ghi riêng').length, 2);
    assert.doesNotMatch(ct.seasonDetail(cycle), /data-step=/);
    assert.match(staff,/data-step="complete"/);
    assert.doesNotMatch(staff,/data-step="skip"|data-step="start"|Bắt đầu giai đoạn/);
    cycle.cycle_stages[0].status_code='pending';
    assert.doesNotMatch(ct.seasonDetail(cycle,true),/data-step=/);
    cycle.status_code='growing';
    cycle.cycle_stages=[{id:14,seq:3,name:'Chăm sóc sau thu hoạch đợt 1',harvest_id:5,status_code:'in_progress',actual_start_date:'2026-12-17'}];
    const care=ct.seasonDetail(cycle,true);
    assert.doesNotMatch(care,/data-step="complete"|Bỏ qua/);
    cycle.cycle_stages[0].log_count=1;
    assert.match(ct.seasonDetail(cycle,true),/Hoàn thành chăm sóc/);
    assert.match(care,/data-step="log" data-id="14"/);
    assert.doesNotMatch(care,/Ghi riêng|Dự kiến undefined/);
});

test('Chốt giá trước khi bàn giao lô', () => {
    const lot={id:7,quantity_kg:5,handed_kg:0,status_code:'pending_qc',gia_nhap_kg:null};
    assert.ok(lotActions('farm-owner',lot,{today:()=> '2026-12-18'})['Chốt giá xuất']);
    assert.ok(!lotActions('field-staff',lot,{})['Xác nhận kg đạt']);
    lot.gia_nhap_kg=30000;
    assert.ok(lotActions('field-staff',lot,{})['Xác nhận kg đạt']);
    assert.ok(!lotActions('farm-owner',lot,{today:()=> '2026-12-18'})['Chốt giá xuất']);
});

test('Chỉ Field Staff xác nhận sự cố, Farm Owner đưa hướng xử lý', () => {
    function actions(role, status) {
        const source = fs.readFileSync(path.join(__dirname,'../../main/resources/static/js',role,'su-co.js'),'utf8');
        let config;
        vm.runInNewContext(source,{CT:{listPage(c){config=c;},date(){},text(){},open:(...args)=>args}});
        return Object.fromEntries(config.acts({id:42,incident_status_code:status},()=>{}));
    }
    const owner=actions('farm-owner','handling'), staff=actions('field-staff','handling');
    assert.ok(owner['Hướng xử lý']);
    assert.ok(!owner['Xác nhận đã xử lý'] && !owner['Yêu cầu bổ sung']);
    assert.equal(staff['Xác nhận đã xử lý']()[3].extra.incident_status_code,'resolved');
    assert.equal(staff['Cập nhật']()[3].extra.incident_status_code,'handling');
    assert.deepEqual(Object.keys(actions('field-staff','resolved')),['Lịch sử']);
});

test('Field Staff nhập ngày hết hạn và không được quyết định đợt cuối', () => {
    const source=fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/field-staff/de-xuat.js'),'utf8');
    let config;
    const CT={text(){},date(){},open:(...args)=>args,listPage(c){ config=c; }};
    vm.runInNewContext(source,{CT,BO:{today:()=> '2026-12-17'}});
    for (const note of ['Thu một lần','Thu nhiều lần','Nội dung đề xuất cũ']) {
        const [,fields,,opts]=config.acts({id:1,decision_code:'approved',final_harvest:1,note})[0][1]();
        assert.equal(fields.some(x=>x[0]==='shelf_days'),true);
        assert.equal(fields.some(x=>x[0]==='final_harvest'),false);
        assert.equal(opts.shelfDays,undefined);
    }
});

test('Vị trí sự cố mở đúng vụ theo vai trò', () => {
    const source = fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/shared/canh-tac.js'),'utf8');
    for (const role of ['farm-owner','field-staff']) {
        const ct = vm.runInNewContext(source + '\nCT', {
            document:{addEventListener(){}}, location:{pathname:'/'+role+'/su-co'}, esc:String
        });
        const html = ct.incidentLocation({crop_cycle_id:42,greenhouse_name:'Đông',greenhouse_code:'NK02',variety_name:'Cam'});
        assert.ok(html.includes('/'+role+'/mua-vu?id=42'));
        assert.match(html,/Đông \(NK02\).*Cam/);
    }
});

test('Nút đề xuất chỉ mở khi không còn đơn chờ hoặc đợt chưa ghi thu hoạch', () => {
    const source = fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/field-staff/mua-vu.js'),'utf8');
    for (const status of ['pending','approved','rejected',null]) {
        const submit = {dataset:{q:'2'}};
        const BO = {params:()=>new URLSearchParams('id=4'),today:()=> '2026-12-17',
            app:{insertAdjacentHTML(){}}, actions:{prepend(){},querySelectorAll:()=>[submit]},
            view:(app,get,render)=>render({status_code:'growing',proposal_status:status})};
        const CT = {diary(){},seasonUrl(){},seasonDetail(){}};
        vm.runInNewContext(source,{BO,CT,document:{createElement:()=>({})}});
        const blocked = status === 'pending' || status === 'approved';
        assert.equal(submit.hidden,blocked);
        assert.equal(submit.disabled,blocked);
    }
});

test('Hạn dùng tính theo ngày lịch, kể cả năm nhuận', () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/shared/canh-tac.js'), 'utf8');
    const ct = vm.runInNewContext(source + '\nCT', { BO:{}, document:{addEventListener(){}} });
    assert.equal(ct.expiry('2028-02-28',1),'2028-02-29');
    assert.equal(ct.expiry('2026-12-31','2'),'2027-01-02');
    for (const n of [0,-1,1.5,'',Infinity]) assert.equal(ct.expiry('2026-12-31',n),'');
});

test('Xác nhận chốt giá nêu đúng đơn giá và lô trước khi lưu', () => {
    let config, message;
    const CT = {lotCols:[], listPage: value => { config = value; }};
    const BO = {input:()=>'', form:(_,body,save,options)=>{message=options.confirmMessage({gia_nhap_kg:'25700'});}};
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/farm-owner/lo-thu-hoach.js'), 'utf8');
    vm.runInNewContext(source, {BO, CT});
    const actions = Object.fromEntries(config.acts({id:1,lot_code:'TH-01'}));
    actions['Chốt giá xuất']();
    assert.match(message,/25\.700 đ\/kg.*TH-01/);
    assert.ok(!Object.fromEntries(config.acts({id:1,gia_nhap_kg:25700}))['Chốt giá xuất']);
});

test('Giống đang có vụ vẫn lưu được quy trình chăm sóc mới, chỉ khóa hình thức thu', async () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/farm-owner/giong-cay.js'), 'utf8');
    const procedures = [1,2].map(id => ({id, name:'Bưởi · Đợt '+id, procedure_type:'aftercare', status_code:'active'}));
    let page, submit, saved;
    const attrs = {};
    const CT = {text:()=>String, listPage: p => {page=p;}, catalog: async()=>procedures, act:async (_,data)=>{saved=data;}};
    const BO = {
        input:()=>'', select:(name,label,options,value,config)=>{attrs[name]=config?.attrs;return '';},
        form:(_,html,save)=>{
            submit=save;
            return {elements:{harvest_type:{value:'multiple'},aftercare_procedure_id:{},procedure_id:{}},querySelector:()=>({})};
        }
    };
    vm.runInNewContext(source,{CT,BO,esc:String});
    const variety = {name:'Bưởi xanh',id:3,harvest_type:'multiple',used:1,aftercare_procedure_id:1};
    await page.acts({...variety,in_use:1})[0][1]();
    assert.equal(attrs.harvest_type,'disabled');
    assert.notEqual(attrs.aftercare_procedure_id,'disabled');
    await submit({aftercare_procedure_id:'2'});
    assert.equal(saved.aftercare_procedure_id,'2');
    assert.equal(saved.harvest_type,'multiple');
    await page.acts({...variety,in_use:0})[0][1]();
    assert.equal(attrs.harvest_type,'required');
    await submit({harvest_type:'single',aftercare_procedure_id:'2'});
    assert.equal(saved.aftercare_procedure_id,null);
});
