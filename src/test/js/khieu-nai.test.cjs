const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const tick = () => new Promise(setImmediate);
const order = {don_id:7,ma_don:'DH7',so_gio:24,han_khieu_nai:'2026-12-15T08:00:00Z',dong:[{dong_don_id:11,ten:'Cam',da_mua:3,da_khieu_nai:0}]};
const eligible = {don_hang:[order],ly_do:[{ma:'missing',ten:'Thiếu hàng'},{ma:'damaged',ten:'Hỏng'}]};
const claim = {id:5,don_id:7,ma_don:'DH7',mo_ta:'<script>x</script>',ly_do:'missing',trang_thai:'awaiting_customer',thanh_toan:'paid',anh:['javascript:alert(1)','/uploads/khieu-nai/1/proof.png'],tao_luc:'2026-12-15T01:00:00Z'};

async function page({shop=false,search='',data=[],candidate=eligible,post=async()=>({ok:true,id:5}),failure}={}) {
    const nodes = new Map(), events = {}, calls = [], requests = [], messages = [];
    let opened = 0, closed = 0;
    const node = selector => {
        if (!nodes.has(selector)) nodes.set(selector,{value:'',innerHTML:'',textContent:'',hidden:false,disabled:false,checked:false,files:[],addEventListener(e,f){this[e]=f;}});
        return nodes.get(selector);
    };
    const location = {origin:'http://localhost',pathname:shop?'/shop-owner/khieu-nai':'/khieu-nai',search,href:''};
    vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/shared/khieu-nai.js','utf8'),{
        $:node,esc,money:n=>`${n} đ`,toast:(...args)=>messages.push(args),openModal:()=>opened++,closeModalFrom:()=>closed++,URL,URLSearchParams,Date,location,
        FormData:class {append(){}},
        document:{body:{dataset:{admin:String(shop)}},querySelector:node,addEventListener(e,f){events[e]=f;}},
        postJson:async(url,body)=>{calls.push({url,body});return post(url,body);},
        fetch:async(url,options)=>{
            requests.push({url,options});
            const bad = failure?.(url);
            return {ok:!bad,redirected:bad==='redirect',headers:{get:()=> 'application/json'},json:async()=>bad?{message:bad}:url.endsWith('/anh')?{url:'/uploads/khieu-nai/1/proof.png'}:url.endsWith('/du-dieu-kien')?candidate:data};
        }
    });
    await tick();
    const click = async(selector,dataset={}) => {
        const button = {disabled:false,dataset};
        await events.click({target:{closest:s=>s===selector?button:null}});
        return button;
    };
    const submit = () => node('#claimForm').submit({preventDefault(){}});
    const fill = () => {node('#claimNote').value='Thiếu một phần hàng';node('#claimReason').value='missing';node('#claimCheck0').checked=true;node('#claimQty0').value='1';};
    return {node,events,calls,requests,messages,location,click,submit,fill,opened:()=>opened,closed:()=>closed};
}

test('customer detail escapes content and history, blocks unsafe photos, and exposes only valid actions',async()=>{
    const p = await page({search:'?id=5',data:{khieu_nai:claim,dong:[{ten:'<img onerror=x>',sku:'CAM',da_mua:3,so_luong:1}],lich_su:[{loai:'response',noi_dung:'<script>bad</script>',nguoi_gui:'Shop',luc:claim.tao_luc,anh:[]}]}});
    const html = p.node('#ngocContent').innerHTML;
    assert.ok(html.includes('&lt;script&gt;'));
    assert.ok(!html.includes('<script>'));
    assert.ok(!html.includes('href="javascript:'));
    assert.ok(html.includes('data-claim-action="bo-sung"'));
    assert.ok(html.includes('data-claim-action="rut"'));
    assert.ok(!html.includes('data-claim-action="tu-choi"'));
    assert.ok(html.includes('08:00:00'));
    assert.match(p.node('#ngocActions').innerHTML,/href="\/khieu-nai"/);
    assert.equal(p.requests[0].url,'/api/khieu-nai/5');
});

test('creation validates quantities/photos before upload and prevents duplicate submit',async()=>{
    let release;
    const p = await page({post:()=>new Promise(r=>release=r)});
    await p.click('[data-claim-create]');p.fill();
    p.node('#claimQty0').value='4';await p.submit();assert.equal(p.calls.length,0);
    p.node('#claimQty0').value='1.5';await p.submit();assert.equal(p.calls.length,0);
    p.node('#claimQty0').value='1';p.node('#claimReason').value='damaged';await p.submit();assert.equal(p.calls.length,0);
    p.node('#claimPhotos').files=[{type:'image/png',size:6*1024*1024}];await p.submit();assert.equal(p.calls.length,0);
    p.node('#claimPhotos').files=[{type:'image/png',size:20}];
    const pending=p.submit();await tick();await p.submit();
    assert.equal(p.calls.length,1);assert.equal(p.node('#claimSubmit').disabled,true);
    assert.deepEqual(JSON.parse(JSON.stringify(p.calls[0].body)),{don_id:7,ly_do:'damaged',mo_ta:'Thiếu một phần hàng',dong:[{dong_don_id:11,so_luong:1}],anh:['/uploads/khieu-nai/1/proof.png']});
    release({id:5});await pending;
    assert.equal(p.location.href,'/khieu-nai?id=5');assert.equal(p.node('#claimSubmit').disabled,false);
});

test('an unavailable preferred order never silently submits a different order',async()=>{
    const p = await page({search:'?don_id=999'});
    const button = await p.click('[data-claim-create]');
    assert.equal(p.opened(),0);assert.equal(p.calls.length,0);assert.equal(button.disabled,false);
    assert.match(p.messages[0][0],/Đơn được chọn/);
});

test('failed supplement retains form and error, then can be retried',async()=>{
    let attempt = 0;
    const p=await page({search:'?id=5',data:{khieu_nai:claim,dong:[],lich_su:[]},post:async()=>{if(!attempt++)throw new Error('Khiếu nại đã thay đổi');return {ok:true};}});
    await p.click('[data-claim-action]',{claimAction:'bo-sung',id:'5'});p.node('#claimNote').value='Bổ sung theo yêu cầu';
    await p.submit();assert.equal(p.closed(),0);assert.equal(p.node('#claimError').hidden,false);assert.match(p.node('#claimError').textContent,/đã thay đổi/);
    assert.equal(p.calls[0].url,'/api/khieu-nai/5/bo-sung');
    await p.submit();assert.equal(p.closed(),1);
});

test('owner uses authorized API and paid complaint links to its own refund candidate',async()=>{
    const p=await page({shop:true,search:'?id=5',data:{khieu_nai:{...claim,trang_thai:'submitted'},dong:[],lich_su:[]}});
    assert.equal(p.requests[0].url,'/api/quan-tri/khieu-nai/5');
    const html=p.node('#ngocContent').innerHTML;
    assert.match(html,/data-claim-action="tiep-nhan"/);assert.match(html,/hoan-tien\?khieu_nai_id=5/);assert.ok(!html.includes('data-claim-action="rut"'));
    await p.click('[data-claim-action]',{claimAction:'tiep-nhan',id:'5'});
    assert.equal(p.calls[0].url,'/api/quan-tri/khieu-nai/5/tiep-nhan');
});

test('closed complaint hides customer changes and login expiry gives recoverable error',async()=>{
    const p=await page({search:'?id=5',data:{khieu_nai:{...claim,trang_thai:'resolved'},dong:[],lich_su:[]}});
    assert.ok(!p.node('#ngocContent').innerHTML.includes('data-claim-action='));
    const expired=await page({failure:()=> 'redirect'});
    assert.match(expired.node('#ngocContent').innerHTML,/đăng nhập lại/);
    assert.match(expired.node('#ngocContent').innerHTML,/data-claim-retry/);
    assert.equal(expired.calls.length,0);
});

test('customer order link opens creation immediately and selects the requested order, not the first', async () => {
    const p = await page({ search: '?don_id=8', candidate: { ...eligible, don_hang: [order, { ...order, don_id: 8, ma_don: 'DH8' }] } });
    assert.equal(p.opened(), 1);
    assert.equal(p.node('#claimOrder').value, '8');
    assert.match(p.node('#claimItems').innerHTML, /Cam/);
    assert.equal(p.calls.length, 0);
});
test('normal list and shop do not open creation automatically', async () => {
    assert.equal((await page()).opened(), 0);
    assert.equal((await page({ shop: true, search: '?don_id=7' })).opened(), 0);
});
test('ineligible order link does not open another order or submit data', async () => {
    const p = await page({ search: '?don_id=999' });
    assert.equal(p.opened(), 0);
    assert.equal(p.messages.length, 1);
    assert.equal(p.calls.length, 0);
});
test('list loading failure does not auto-open the create dialog', async () => {
    const p = await page({ search: '?don_id=7', failure: () => 'API error' });
    assert.equal(p.opened(), 0);
    assert.equal(p.requests.length, 1);
});
