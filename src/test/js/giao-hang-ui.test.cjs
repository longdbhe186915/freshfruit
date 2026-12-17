const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const staffSource = fs.readFileSync('src/main/resources/static/js/shared/giao-hang-quan-ly.js', 'utf8');
const driverSource = fs.readFileSync('src/main/resources/static/js/field-staff/giao-hang.js', 'utf8');
const escape = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function createDom({ admin = false } = {}) {
    const nodes = new Map();
    const docListeners = {};
    const node = (sel) => {
        if (!nodes.has(sel)) {
            nodes.set(sel, {
                innerHTML: '',
                textContent: '',
                value: '',
                disabled: false,
                hidden: false,
                dataset: {},
                files: [],
                addEventListener(ev, fn) { this['on_' + ev] = fn; },
                closest() { return null; }
            });
        }
        return nodes.get(sel);
    };
    const document = {
        body: { dataset: { admin: String(admin) } },
        querySelector: node,
        addEventListener(ev, fn) { (docListeners[ev] ||= []).push(fn); }
    };
    return { node, document, docListeners };
}

async function runStaff({ shipments = [], queue = [], slip, postImpl, query = '' } = {}) {
    const dom = createDom({ admin: true });
    const toasts = [];
    const modals = [];
    const fetches = [];
    let loadCount = 0;

    vm.runInNewContext(staffSource, {
        URLSearchParams, Date, Number, encodeURIComponent, Promise, Array, Object, Boolean, String,
        document: dom.document,
        location: { search: query, pathname: '/staff/giao-hang' },
        $: dom.node,
        esc: escape,
        money: (n) => `${n} đ`,
        fmtDate: (s) => s,
        toast: (msg, type = 'success') => toasts.push({ msg, type }),
        openModal: (id) => modals.push({ action: 'open', id }),
        closeModalFrom: () => modals.push({ action: 'close' }),
        postJson: postImpl || (async () => ({ ok: true })),
        fetch: async (url) => {
            fetches.push(url);
            if (url.startsWith('/api/quan-tri/nhan-vien-giao-hang')) {
                return { ok: true, redirected: false, headers: { get: () => 'application/json' }, json: async () => [{ id: 7, ten: 'Shipper A' }] };
            }
            if (url.startsWith('/api/quan-tri/hang-doi-xuat')) {
                const list = typeof queue === 'function' ? queue() : queue;
                return { ok:true,headers:{get:()=> 'application/json'},json:async()=>list };
            }
            if (url.endsWith('/phieu-nhat')) {
                if (slip instanceof Error) return {ok:false,headers:{get:()=> 'application/json'},json:async()=>({message:slip.message})};
                return {ok:true,headers:{get:()=> 'application/json'},json:async()=>slip};
            }
            loadCount += 1;
            const list = typeof shipments === 'function' ? shipments(loadCount) : shipments;
            return { ok: true, redirected: false, headers: { get: () => 'application/json' }, json: async () => list };
        }
    });
    await new Promise(setImmediate);
    return { ...dom, toasts, modals, fetches, html: () => dom.node('#ngocContent').innerHTML, toolbar: () => dom.node('#ngocToolbar').innerHTML };
}

async function runDriver({ shipments, postImpl, uploadImpl, clock = { now: Date.now() } } = {}) {
    const dom = createDom({ admin: false });
    const toasts = [];
    let loadCount = 0;
    const timers = [];
    class ClockDate extends Date { static now() { return clock.now; } }

    vm.runInNewContext(driverSource, {
        URLSearchParams, Date: ClockDate, Number, encodeURIComponent, Promise, Array, Object, Boolean, String,
        setTimeout: (fn, delay) => { timers.push({ fn, delay }); return timers.length; }, clearTimeout() {}, FormData: class { append() {} },
        document: dom.document,
        location: { search: '', pathname: '/field-staff/giao-hang' },
        $: dom.node,
        esc: escape,
        money: (n) => `${n} đ`,
        fmtDate: (s) => s,
        toast: (msg, type = 'success') => toasts.push({ msg, type }),
        openModal: () => {},
        closeModalFrom: () => {},
        postJson: postImpl || (async () => ({ ok: true })),
        fetch: async (url, options) => {
            if (options?.method === 'POST') return uploadImpl(url, options);
            loadCount += 1;
            const list = typeof shipments === 'function' ? shipments(loadCount) : shipments;
            return { ok: true, redirected: false, headers: { get: () => 'application/json' }, json: async () => list };
        }
    });
    await new Promise(setImmediate);
    return { ...dom, toasts, timers, html: () => dom.node('#ngocContent').innerHTML };
}

test('unified warehouse list sorts newest orders first across queue and shipments, with id breaking time ties', async () => {
    const ui = await runStaff({
        queue:[
            {don_id:99,ma_don:'OLD-QUEUE',ngay_dat:'2026-12-16T21:00:00Z',nguoi_nhan:'<Khách>',phuong_thuc:'cod',tong_tien:100},
            {don_id:1,ma_don:'NEW-QUEUE-1',ngay_dat:'2026-12-16T22:00:00Z',phuong_thuc:'cod'},
            {don_id:3,ma_don:'NEW-QUEUE-3',ngay_dat:'2026-12-16T22:00:00Z',phuong_thuc:'cod'}
        ],
        shipments:[{id:900,don_id:200,ma_don:'OLDER-SHIPMENT',ma_van_don:'VD-OLD',ngay_dat:'2026-12-15T23:00:00Z',trang_thai:'created'}]
    });
    const html=ui.html();
    assert.ok(html.indexOf('NEW-QUEUE-3')<html.indexOf('NEW-QUEUE-1'));
    assert.ok(html.indexOf('NEW-QUEUE-1')<html.indexOf('OLD-QUEUE'));
    assert.ok(html.indexOf('OLD-QUEUE')<html.indexOf('OLDER-SHIPMENT'));
    assert.match(html,/&lt;Khách&gt;/);
    assert.match(html,/data-export-order="1"/);
    assert.ok(!html.includes('?id=order-'));
    ui.docListeners.click[0]({target:{closest:s=>s==='[data-delivery-stage]'?{dataset:{deliveryStage:'ban_giao'}}:null}});
    assert.match(ui.html(),/OLDER-SHIPMENT/);
    assert.doesNotMatch(ui.html(),/NEW-QUEUE/);
    assert.equal(ui.fetches.filter(url=>url==='/api/quan-tri/hang-doi-xuat').length,1);
});

test('export requires confirmation, blocks duplicate submissions and moves the new shipment to handover without bypassing assignment', async () => {
    let exported=false,resolvePost;
    const posts=[];
    const ui=await runStaff({
        queue:()=>exported?[]:[{don_id:42,ma_don:'DH-42',ngay_dat:'2026-12-16T01:00:00Z',phuong_thuc:'cod'}],
        shipments:()=>exported?[{id:77,don_id:42,ma_don:'DH-42',ma_van_don:'VD-77',trang_thai:'created',ngay_dat:'2026-12-16T01:00:00Z'}]:[],
        slip:{ma_don:'DH-42',dong:[{sku:'FF-1',ten_san_pham:'Dâu <tây>',ma_lo:'LOT-1',han_dung:'2026-12-30',so_luong:2}]},
        postImpl:(url,body)=>new Promise(resolve=>{posts.push({url,body});resolvePost=resolve;})
    });
    await ui.docListeners.click[0]({target:{closest:s=>s==='[data-export-order]'?{dataset:{exportOrder:'42'}}:null}});
    assert.equal(posts.length,0);
    assert.match(ui.node('#ngocBody').innerHTML,/Dâu &lt;tây&gt;/);
    assert.match(ui.node('#ngocBody').innerHTML,/LOT-1/);
    const submit=ui.node('#ngocExportForm').on_submit({preventDefault(){}});
    await ui.node('#ngocExportForm').on_submit({preventDefault(){}});
    assert.equal(posts.length,1);
    assert.equal(posts[0].url,'/api/quan-tri/don-hang/42/xuat-kho');
    assert.equal(JSON.stringify(posts[0].body),'{}');
    assert.equal(ui.node('#exportSubmit').disabled,true);
    exported=true;resolvePost({van_don_id:77});await submit;
    assert.match(ui.html(),/VD-77/);
    assert.match(ui.html(),/data-assign="77"/);
    assert.doesNotMatch(ui.html(),/data-export-order="42"|data-handover="77"/);
    assert.ok(ui.modals.some(m=>m.action==='close'));
    assert.match(ui.node('#ngocStages').innerHTML,/class="active"[^>]*data-delivery-stage="ban_giao"/);
    await ui.node('#ngocExportForm').on_submit({preventDefault(){}});
    assert.equal(posts.length,1);
    assert.equal(ui.node('#exportSubmit').disabled,true);
});

test('legacy order deep link opens pick list, and changed order or missing stock does not create a shipment', async () => {
    const queue=[{don_id:42,ma_don:'DH-42',phuong_thuc:'cod'}];
    let posted=0;
    const ui=await runStaff({queue,query:'?don=42',
        slip:{ma_don:'DH-42',dong:[{sku:'FF-1',ma_lo:'LOT-1',so_luong:1}]},
        postImpl:async()=>{posted++;throw new Error('Đơn đã được xuất bởi nhân viên khác.');}
    });
    assert.match(ui.node('#ngocBody').innerHTML,/ngocExportForm/);
    await ui.node('#ngocExportForm').on_submit({preventDefault(){}});
    assert.equal(posted,1);
    assert.equal(ui.node('#exportSubmit').disabled,false);
    assert.match(ui.node('#exportError').textContent,/nhân viên khác/);
    assert.equal(ui.node('#exportError').hidden,false);
    const empty=await runStaff({queue,query:'?don=42',slip:{ma_don:'DH-42',dong:[]},postImpl:async()=>{posted++;}});
    assert.match(empty.node('#ngocBody').innerHTML,/không còn hàng giữ/);
    assert.doesNotMatch(empty.node('#ngocBody').innerHTML,/ngocExportForm/);
    const failed=await runStaff({queue,query:'?don=42',slip:new Error('Không tải được <phiếu>.')});
    assert.match(failed.node('#ngocBody').innerHTML,/&lt;phiếu&gt;/);
    assert.equal(posted,1);
});

test('staff screen renders handed_over state and shows handover button only for eligible assigned shipments', async () => {
    const rows = [
        { id: 1, ma_van_don: 'VD-1', ma_don: 'DH-1', nguoi_nhan: 'A', sdt: '090', dia_chi: 'HN', ten_vung: 'CG', ngay_giao: '2026-12-15', phuong_thuc: 'cod', tong_tien: 100000, trang_thai: 'created', nhan_vien_id: null, nhan_vien: null, phan_cong_luc: null, ban_giao_luc: null, so_lan_giao: 0 },
        { id: 2, ma_van_don: 'VD-2', ma_don: 'DH-2', nguoi_nhan: 'B', sdt: '091', dia_chi: 'HN', ten_vung: 'CG', ngay_giao: '2026-12-15', phuong_thuc: 'cod', tong_tien: 150000, trang_thai: 'assigned', nhan_vien_id: 7, nhan_vien: 'Shipper A', phan_cong_luc: '2026-12-15T00:00:00Z', ban_giao_luc: null, so_lan_giao: 0 },
        { id: 3, ma_van_don: 'VD-3', ma_don: 'DH-3', nguoi_nhan: 'C', sdt: '092', dia_chi: 'HN', ten_vung: 'CG', ngay_giao: '2026-12-15', phuong_thuc: 'online', tong_tien: 200000, trang_thai: 'handed_over', nhan_vien_id: 7, nhan_vien: 'Shipper A', phan_cong_luc: '2026-12-15T00:00:00Z', ban_giao_luc: '2026-12-15T01:00:00Z', so_lan_giao: 0 }
    ];
    const ui = await runStaff({ shipments: rows });
    assert.match(ui.toolbar(), /value="handed_over">Đã bàn giao/);
    assert.match(ui.html(), /data-handover="2"/);
    assert.ok(!ui.html().includes('data-handover="1"'));
    assert.ok(!ui.html().includes('data-handover="3"'));
    assert.ok(!ui.html().includes('data-assign="3"'));
    assert.match(ui.html(), /Đã bàn giao/);
    assert.match(ui.html(), /href="\?id=2"/);
});

test('staff handover confirms via modal, disables buttons while sending, reloads on success, and reports errors', async () => {
    const assignedRow = { id: 2, ma_van_don: 'VD-2', ma_don: 'DH-2', nguoi_nhan: 'B', sdt: '091', dia_chi: 'HN', ten_vung: 'CG', ngay_giao: '2026-12-15', phuong_thuc: 'cod', tong_tien: 150000, trang_thai: 'assigned', nhan_vien_id: 7, nhan_vien: 'Shipper A', phan_cong_luc: '2026-12-15T00:00:00Z', ban_giao_luc: null, so_lan_giao: 0 };
    const handedRow = { ...assignedRow, trang_thai: 'handed_over', ban_giao_luc: '2026-12-15T01:00:00Z' };

    let resolvePost;
    const calls = [];
    const payloads = [];
    const ui = await runStaff({
        shipments: (n) => (n === 1 ? [assignedRow] : [handedRow]),
        postImpl: (url, body) => new Promise((res) => { calls.push(url); payloads.push(body); resolvePost = res; })
    });

    const triggerBtn = { disabled: false, dataset: { handover: '2' } };
    ui.docListeners.click[0]({ target: { closest: (sel) => (sel === '[data-handover]' ? triggerBtn : null) } });
    // Chưa gửi trước khi xác nhận trong modal.
    assert.equal(calls.length, 0);
    assert.equal(ui.modals[0].action, 'open');

    const submitPromise = ui.node('#ngocHandoverForm').on_submit({ preventDefault() {} });
    assert.equal(calls[0], '/api/quan-tri/van-don/2/ban-giao');
    assert.equal(payloads[0].nhan_vien_id, assignedRow.nhan_vien_id);
    assert.equal(payloads[0].phan_cong_luc, assignedRow.phan_cong_luc);
    assert.equal(ui.node('#ngocHandoverSubmit').disabled, true);
    assert.equal(triggerBtn.disabled, true);

    resolvePost({ ok: true });
    await submitPromise;
    assert.equal(ui.toasts[0].msg, 'Đã xác nhận bàn giao');
    assert.ok(!ui.html().includes('data-handover="2"'));

    // Lỗi từ server hiện toast error và tải lại dữ liệu.
    const uiErr = await runStaff({
        shipments: [assignedRow],
        postImpl: async () => { throw new Error('Vận đơn đã được bàn giao trước đó.'); }
    });
    const triggerErr = { disabled: false, dataset: { handover: '2' } };
    uiErr.docListeners.click[0]({ target: { closest: (sel) => (sel === '[data-handover]' ? triggerErr : null) } });
    await uiErr.node('#ngocHandoverForm').on_submit({ preventDefault() {} });
    assert.equal(uiErr.toasts[0].type, 'error');
    assert.match(uiErr.toasts[0].msg, /đã được bàn giao/);
    assert.equal(triggerErr.disabled, false);
});

test('driver screen: assigned waits, handed_over starts, failed waits for schedule, in_transit finishes', async () => {
    const base = { nguoi_nhan: 'Khách', sdt: '090', dia_chi: 'HN', ten_vung: 'CG', ngay_giao: '2026-12-15', phuong_thuc: 'cod', tong_tien: 90000 };
    const rows = [
        { ...base, id: 10, ma_van_don: 'VD-10', ma_don: 'DH-10', trang_thai: 'assigned' },
        { ...base, id: 11, ma_van_don: 'VD-11', ma_don: 'DH-11', trang_thai: 'handed_over', ban_giao_luc: '2026-12-15T01:00:00Z' },
        { ...base, id: 12, ma_van_don: 'VD-12', ma_don: 'DH-12', trang_thai: 'failed', ban_giao_luc: '2026-12-15T01:00:00Z' },
        { ...base, id: 13, ma_van_don: 'VD-13', ma_don: 'DH-13', trang_thai: 'in_transit', ban_giao_luc: '2026-12-15T01:00:00Z' }
    ];
    const posts = [];
    const ui = await runDriver({ shipments: rows, postImpl: async (url) => { posts.push(url); return { ok: true }; } });
    const html = ui.html();

    assert.match(html, /Chờ kho bàn giao/);
    assert.ok(!html.includes('data-start="10"'));
    assert.match(html, /data-start="11">Bắt đầu giao</);
    assert.ok(!html.includes('data-start="12"'));
    assert.match(html, /Chờ kho hẹn lịch giao lại/);
    assert.match(html, /data-done="13">Giao thành công</);
    assert.match(html, /data-fail="13">Giao thất bại</);

    const startBtn = { disabled: false, dataset: { start: '11' } };
    await ui.docListeners.click[0]({ target: { closest: (sel) => (sel === '[data-start]' ? startBtn : null) } });
    assert.equal(posts[0], '/api/giao-hang/11/bat-dau');
    assert.equal(startBtn.disabled, false);
});

test('warehouse schedules failed shipment with Vietnam time, reason and attempt snapshot; duplicate submits are blocked', async () => {
    const row = { id: 8, ma_van_don: 'VD-8', trang_thai: 'failed', nhan_vien: '<script>bad</script>', so_lan_giao: 2 };
    const calls = [];
    let release;
    const ui = await runStaff({ shipments: [row], postImpl: (url, body) => {
        calls.push({ url, body }); return new Promise(resolve => { release = resolve; });
    } });
    assert.match(ui.html(), /data-reschedule="8"/);
    const trigger = { disabled: false, dataset: { reschedule: '8' } };
    ui.docListeners.click[0]({ target: { closest: s => s === '[data-reschedule]' ? trigger : null } });
    assert.ok(!ui.node('#ngocBody').innerHTML.includes('<script>'));
    const submit = () => ui.node('#ngocScheduleForm').on_submit({ preventDefault() {} });
    ui.node('#scheduleTime').value = '2000-01-01T08:30';
    ui.node('#scheduleReason').value = 'Khách hẹn lại';
    await submit();
    assert.equal(calls.length, 0);
    ui.node('#scheduleTime').value = '2099-01-01T08:30';
    ui.node('#scheduleReason').value = '  ';
    await submit();
    assert.equal(calls.length, 0);
    ui.node('#scheduleReason').value = ' Khách hẹn lại ';
    const pending = submit();
    await submit();
    assert.equal(calls.length, 1);
    assert.equal(calls[0].url, '/api/quan-tri/van-don/8/giao-lai');
    assert.equal(calls[0].body.hen_lai_luc, '2099-01-01T01:30:00.000Z');
    assert.equal(calls[0].body.ly_do, 'Khách hẹn lại');
    assert.equal(calls[0].body.lan_giao, 2);
    release({ ok: true }); await pending;
    assert.equal(ui.toasts.at(-1).msg, 'Đã lưu lịch hẹn giao lại');
});

test('driver cannot start early and automatically enables redelivery at appointment time', async () => {
    const at = '2099-01-01T01:30:00Z';
    const clock = { now: new Date(at).getTime() - 60000 };
    const calls = [];
    const ui = await runDriver({ clock, shipments: [{ id: 8, trang_thai: 'rescheduled', hen_lai_luc: at }],
        postImpl: async url => { calls.push(url); } });
    assert.match(ui.html(), /08:30:00/);
    assert.match(ui.html(), /data-start="8" disabled/);
    const button = { disabled: true, dataset: { start: '8' } };
    await ui.docListeners.click[0]({ target: { closest: s => s === '[data-start]' ? button : null } });
    assert.equal(calls.length, 0);
    assert.equal(ui.timers[0].delay, 60050);
    clock.now += 60050;
    ui.timers[0].fn();
    assert.ok(!ui.html().includes('data-start="8" disabled'));
    button.disabled = false;
    await ui.docListeners.click[0]({ target: { closest: s => s === '[data-start]' ? button : null } });
    assert.equal(calls[0], '/api/giao-hang/8/bat-dau');
});

test('an open confirmation retains the assignee snapshot after the list is reassigned', async () => {
    const a = { id: 2, ma_van_don: 'VD-2', ma_don: 'DH-2', trang_thai: 'assigned', nhan_vien_id: 7,
        nhan_vien: 'Shipper A', phan_cong_luc: '2026-12-15T00:00:00.123000Z', ban_giao_luc: null };
    const b = { ...a, nhan_vien_id: 8, nhan_vien: 'Shipper B', phan_cong_luc: '2026-12-15T00:00:02.456000Z' };
    const calls = [];
    const ui = await runStaff({
        shipments: n => [n === 1 ? a : b],
        postImpl: async (url, body) => {
            calls.push({ url, body });
            if (url.endsWith('/ban-giao')) throw new Error('Phân công đã thay đổi. Vui lòng tải lại danh sách.');
            return { ok: true };
        }
    });
    const trigger = { disabled: false, dataset: { handover: '2' } };
    ui.docListeners.click[0]({ target: { closest: selector => selector === '[data-handover]' ? trigger : null } });
    const reassign = { value: '8', dataset: { assign: '2' }, disabled: false };
    await ui.docListeners.change[0]({ target: { closest: () => reassign } });
    await ui.node('#ngocHandoverForm').on_submit({ preventDefault() {} });
    assert.equal(calls[1].body.nhan_vien_id, 7);
    assert.equal(calls[1].body.phan_cong_luc, a.phan_cong_luc);
    assert.ok(ui.toasts.some(t => t.type === 'error' && t.msg.includes('Phân công đã thay đổi')));
});

test('COD finish requires actual amount before upload and sends the entered amount', async () => {
    const posts=[]; let uploads=0;
    const ui=await runDriver({
        shipments:[{ id:1, trang_thai:'in_transit', phuong_thuc:'cod', tong_tien:100000 }],
        postImpl:async (url,body)=>{posts.push({url,body});return {ok:true};},
        uploadImpl:async ()=>{uploads++;return {ok:true,json:async()=>({url:'/uploads/proof.webp'})};}
    });
    const done={dataset:{done:'1'}};
    await ui.docListeners.click[0]({target:{closest:s=>s==='[data-done]'?done:null}});
    assert.match(ui.node('#ngocBody').innerHTML,/id="codCollected"/);
    assert.ok(!ui.node('#ngocBody').innerHTML.includes('value="100000"'));
    ui.node('#proof').files=[{}]; ui.node('#note').value='Đã nhận đủ';
    for(const bad of ['', '-1','99999','100001','1.001']) {
        ui.node('#codCollected').value=bad;
        await ui.node('#ngocForm').on_submit({preventDefault(){}});
    }
    assert.equal(uploads,0); assert.equal(posts.length,0);
    ui.node('#codCollected').value='100000.00';
    await ui.node('#ngocForm').on_submit({preventDefault(){}});
    assert.equal(uploads,1); assert.equal(posts.length,1);
    assert.equal(posts[0].body.cod_thu,100000);
    assert.equal(posts[0].body.anh[0],'/uploads/proof.webp');
});

test('online delivery success has no COD field or amount in the request', async () => {
    const posts=[];
    const ui=await runDriver({
        shipments:[{ id:1, trang_thai:'in_transit', phuong_thuc:'online', tong_tien:100000 }],
        postImpl:async (url,body)=>{posts.push(body);return {ok:true};},
        uploadImpl:async ()=>({ok:true,json:async()=>({url:'/uploads/proof.webp'})})
    });
    await ui.docListeners.click[0]({target:{closest:s=>s==='[data-done]'?{dataset:{done:'1'}}:null}});
    assert.ok(!ui.node('#ngocBody').innerHTML.includes('id="codCollected"'));
    ui.node('#proof').files=[{}]; ui.node('#note').value='';
    await ui.node('#ngocForm').on_submit({preventDefault(){}});
    assert.equal(posts.length,1);
    assert.ok(!Object.hasOwn(posts[0],'cod_thu'));
});

test('warehouse sees returning filter, return button only on failed, validates reason, locks submit and handles errors', async () => {
    const base = { nguoi_nhan: 'Khách', sdt: '090', dia_chi: 'HN', ten_vung: 'CG', ngay_giao: '2026-12-15', phuong_thuc: 'cod', tong_tien: 100000, nhan_vien_id: 7, nhan_vien: 'Shipper <B>', phan_cong_luc: '2026-12-15T00:00:00Z', ban_giao_luc: '2026-12-15T01:00:00Z', so_lan_giao: 2 };
    const rows = [
        { ...base, id: 1, ma_van_don: 'VD-1', ma_don: 'DH-1', trang_thai: 'created', nhan_vien_id: null, phan_cong_luc: null, ban_giao_luc: null, so_lan_giao: 0 },
        { ...base, id: 2, ma_van_don: 'VD-2', ma_don: 'DH-2', trang_thai: 'assigned', ban_giao_luc: null, so_lan_giao: 0 },
        { ...base, id: 3, ma_van_don: 'VD-3', ma_don: 'DH-3', trang_thai: 'handed_over', so_lan_giao: 0 },
        { ...base, id: 4, ma_van_don: 'VD-4', ma_don: 'DH-4', trang_thai: 'in_transit', so_lan_giao: 1 },
        { ...base, id: 5, ma_van_don: 'VD-5', ma_don: 'DH-5', trang_thai: 'rescheduled', hen_lai_luc: '2099-01-01T01:00:00Z' },
        { ...base, id: 6, ma_van_don: 'VD-6', ma_don: 'DH-6', trang_thai: 'failed' },
        { ...base, id: 7, ma_van_don: 'VD-7', ma_don: 'DH-7', trang_thai: 'returning', yeu_cau_hoan_luc: '2026-12-15T02:00:00Z' },
        { ...base, id: 8, ma_van_don: 'VD-8', ma_don: 'DH-8', trang_thai: 'delivered' },
        { ...base, id: 9, ma_van_don: 'VD-9', ma_don: 'DH-9', trang_thai: 'returned' }
    ];
    let release;
    const calls = [];
    const ui = await runStaff({
        shipments: (n) => (n === 1 ? rows : rows.map(r => (r.id === 6 ? { ...r, trang_thai: 'returning', yeu_cau_hoan_luc: '2026-12-15T02:30:00Z' } : r))),
        postImpl: (url, body) => { calls.push({ url, body }); return new Promise(res => { release = res; }); }
    });
    assert.match(ui.toolbar(), /value="returning">Chờ hoàn kho/);
    assert.match(ui.html(), /Chờ hoàn kho/);
    assert.match(ui.html(), /data-return-request="6"/);
    for (const id of [1, 2, 3, 4, 5, 7, 8, 9]) {
        assert.ok(!ui.html().includes(`data-return-request="${id}"`), `id ${id} must not show return button`);
    }

    const trigger = { disabled: false, dataset: { returnRequest: '6' } };
    ui.docListeners.click[0]({ target: { closest: (s) => (s === '[data-return-request]' ? trigger : null) } });
    assert.match(ui.node('#ngocBody').innerHTML, /VD-6/);
    assert.match(ui.node('#ngocBody').innerHTML, /Shipper &lt;B&gt;/);
    assert.match(ui.node('#ngocBody').innerHTML, /<label for="returnReason">Lý do hoàn kho<\/label>/);

    // Chặn lý do trống.
    ui.node('#returnReason').value = '   ';
    await ui.node('#ngocReturnForm').on_submit({ preventDefault() {} });
    assert.equal(calls.length, 0);
    assert.equal(ui.node('#returnError').hidden, false);

    // Khóa nút khi đang gửi, gửi kèm snapshot lan_giao và đóng modal khi thành công.
    ui.node('#returnReason').value = '  Khách từ chối nhận  ';
    const pending = ui.node('#ngocReturnForm').on_submit({ preventDefault() {} });
    await ui.node('#ngocReturnForm').on_submit({ preventDefault() {} });
    assert.equal(calls.length, 1);
    assert.equal(calls[0].url, '/api/quan-tri/van-don/6/hoan-kho');
    assert.equal(calls[0].body.ly_do, 'Khách từ chối nhận');
    assert.equal(calls[0].body.lan_giao, 2);
    assert.equal(ui.node('#returnSubmit').disabled, true);
    assert.equal(trigger.disabled, true);
    release({ ok: true });
    await pending;
    assert.equal(ui.modals.at(-1).action, 'close');
    assert.equal(ui.toasts.at(-1).msg, 'Đã gửi yêu cầu hoàn kho');
    assert.ok(!ui.html().includes('data-return-request="6"'));

    // Lỗi server: hiển thị rõ, không báo thành công giả.
    const uiErr = await runStaff({
        shipments: [rows[5]],
        postImpl: async () => { throw new Error('Vận đơn hoặc lần giao đã thay đổi'); }
    });
    const triggerErr = { disabled: false, dataset: { returnRequest: '6' } };
    uiErr.docListeners.click[0]({ target: { closest: (s) => (s === '[data-return-request]' ? triggerErr : null) } });
    uiErr.node('#returnReason').value = 'Khách từ chối';
    await uiErr.node('#ngocReturnForm').on_submit({ preventDefault() {} });
    assert.equal(uiErr.modals.filter(m => m.action === 'close').length, 0);
    assert.equal(uiErr.toasts.at(-1).type, 'error');
    assert.match(uiErr.node('#returnError').textContent, /đã thay đổi/);
    assert.equal(triggerErr.disabled, false);
});

test('driver screen shows returning notice, escapes return reason, and hides action buttons', async () => {
    const ui = await runDriver({
        shipments: [{
            id: 21, ma_van_don: 'VD-21', ma_don: 'DH-21', nguoi_nhan: 'Khách', sdt: '090', dia_chi: 'HN', ten_vung: 'CG',
            ngay_giao: '2026-12-15', phuong_thuc: 'cod', tong_tien: 120000, trang_thai: 'returning',
            yeu_cau_hoan_ly_do: '<script>alert(1)</script> Khách bom hàng'
        }]
    });
    const html = ui.html();
    assert.match(html, /Chờ hoàn kho/);
    assert.match(html, /mang hàng về kho/);
    assert.match(html, /&lt;script&gt;alert\(1\)&lt;\/script&gt; Khách bom hàng/);
    assert.ok(!html.includes('<script>'));
    assert.match(html, /href="\?id=21"/);
    assert.ok(!html.includes('data-start="21"'));
    assert.ok(!html.includes('data-done="21"'));
    assert.ok(!html.includes('data-fail="21"'));
});

test('driver screen computes stats and filters by status chip and search keyword', async () => {
    const base = { sdt: '0901234567', dia_chi: 'Cầu Giấy', ten_vung: 'Hà Nội', ngay_giao: '2026-12-15' };
    const rows = [
        { ...base, id: 1, ma_van_don: 'VD-1', ma_don: 'DH-1', nguoi_nhan: 'Nguyễn An', trang_thai: 'handed_over', phuong_thuc: 'cod', tong_tien: 120000 },
        { ...base, id: 2, ma_van_don: 'VD-2', ma_don: 'DH-2', nguoi_nhan: 'Trần Bình', trang_thai: 'in_transit', phuong_thuc: 'online', tong_tien: 200000 },
        { ...base, id: 3, ma_van_don: 'VD-3', ma_don: 'DH-3', nguoi_nhan: 'Lê Chi', trang_thai: 'failed', phuong_thuc: 'cod', tong_tien: 50000 }
    ];
    const ui = await runDriver({ shipments: rows });
    const statsHtml = ui.node('#ngocStats').innerHTML;
    assert.match(statsHtml, /120000 đ/);
    assert.ok(!statsHtml.includes('170000 đ'));

    // Lọc theo trạng thái "Đang giao"
    const transitChip = { dataset: { filter: 'in_transit' } };
    await ui.docListeners.click[0]({ target: { closest: (s) => (s === '[data-filter]' ? transitChip : null) } });
    assert.match(ui.html(), /VD-2/);
    assert.ok(!ui.html().includes('VD-1'));

    // Đặt lại tất cả và tìm không dấu theo tên người nhận
    const allChip = { dataset: { filter: 'all' } };
    await ui.docListeners.click[0]({ target: { closest: (s) => (s === '[data-filter]' ? allChip : null) } });
    ui.docListeners.input[0]({ target: { id: 'driverSearch', value: 'nguyen an' } });
    assert.match(ui.html(), /VD-1/);
    assert.ok(!ui.html().includes('VD-2'));
});


test('driver history separates completed shipments, searches and exposes read-only details', async () => {
    const base = { nguoi_nhan: 'Khách', sdt: '090', dia_chi: 'HN', ten_vung: 'CG', phuong_thuc: 'cod', tong_tien: 90000 };
    const ui = await runDriver({ shipments: [
        { ...base, id: 20, ma_van_don: 'VD-ACTIVE', ma_don: 'DH-ACTIVE', trang_thai: 'in_transit' },
        { ...base, id: 21, ma_van_don: 'VD-DONE', ma_don: 'DH-DONE', trang_thai: 'delivered' },
        { ...base, id: 22, ma_van_don: 'VD-RETURN', ma_don: 'DH-RETURN', trang_thai: 'returned' }
    ] });
    assert.match(ui.html(), /DH-ACTIVE/);
    assert.doesNotMatch(ui.html(), /DH-DONE|DH-RETURN/);
    assert.match(ui.node('#ngocTabs').innerHTML, /Lịch sử/);
    await ui.docListeners.click[0]({ target: { closest: sel => sel === '[data-delivery-tab]' ? { dataset: { deliveryTab: 'history' } } : null } });
    assert.match(ui.html(), /DH-DONE/);
    assert.match(ui.html(), /DH-RETURN/);
    assert.doesNotMatch(ui.html(), /DH-ACTIVE|data-start|data-done|data-fail/);
    assert.match(ui.html(), /id=21&tab=history/);
    assert.match(ui.html(), /COD đã thu/);
    assert.match(ui.node('#ngocToolbar').innerHTML, /Đã giao|Đã hoàn kho/);
    assert.match(ui.node('#ngocStats').innerHTML, /COD cần thu<\/span><strong class="value">90000 đ/);
    await ui.docListeners.click[0]({ target: { closest: sel => sel === '[data-filter]' ? { dataset: { filter: 'returned' } } : null } });
    assert.match(ui.html(), /DH-RETURN/);
    assert.doesNotMatch(ui.html(), /DH-DONE/);
});

test('refused delivery hides reschedule but retains return; absent customer can be rescheduled', async () => {
    const ui = await runStaff({ shipments: [
        { id: 81, ma_van_don: 'VD-81', trang_thai: 'failed', so_lan_giao: 1, ly_do_that_bai: 'refused' },
        { id: 82, ma_van_don: 'VD-82', trang_thai: 'failed', so_lan_giao: 1, ly_do_that_bai: 'customer_absent' }
    ] });
    assert.doesNotMatch(ui.html(), /data-reschedule="81"/);
    assert.match(ui.html(), /data-return-request="81"/);
    assert.match(ui.html(), /data-reschedule="82"/);
});

test('driver refusal notice directs warehouse return without suggesting redelivery', async () => {
    const ui = await runDriver({ shipments: [{ id: 81, trang_thai: 'failed', ly_do_that_bai: 'refused' }] });
    assert.match(ui.html(), /Kh\u00e1ch t\u1eeb ch\u1ed1i nh\u1eadn/);
    assert.doesNotMatch(ui.html(), /h\u1eb9n l\u1ecbch giao l\u1ea1i/);
});

for (const problem of [Object.assign(new Error('Already exported'), {status:409}), new Error('Network response lost')]) {
    test('export reconciles committed shipment after ' + problem.message + ' and never submits again', async () => {
        let exported=false,posts=0;
        const ui=await runStaff({
            queue:()=>exported?[]:[{don_id:42,ma_don:'DH42',phuong_thuc:'cod'}],
            shipments:()=>exported?[{id:77,don_id:42,ma_don:'DH42',ma_van_don:'VD77',trang_thai:'created'}]:[],
            slip:{ma_don:'DH42',dong:[{sku:'FF1',ma_lo:'L1',so_luong:1}]},
            postImpl:async()=>{posts++;exported=true;throw problem;}
        });
        await ui.docListeners.click[0]({target:{closest:s=>s==='[data-export-order]'?{dataset:{exportOrder:'42'}}:null}});
        await ui.node('#ngocExportForm').on_submit({preventDefault(){}});
        assert.equal(posts,1);assert.equal(ui.node('#exportSubmit').disabled,true);
        assert.ok(ui.modals.some(m=>m.action==='close'));
        assert.equal(ui.node('#exportError').hidden,true);
        assert.match(ui.html(),/data-assign="77"/);
        await ui.node('#ngocExportForm').on_submit({preventDefault(){}});
        assert.equal(posts,1);
    });
}
