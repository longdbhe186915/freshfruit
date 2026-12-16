const {test}=require('node:test');const assert=require('node:assert/strict');const fs=require('node:fs');const vm=require('node:vm');
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
async function page(source,{data=[],candidate=[],search='',post=async()=>({ok:true,id:1})}={}){
 const nodes=new Map(),events={},messages=[],calls=[];let reloads=0;
 const node=s=>{if(!nodes.has(s))nodes.set(s,{value:'',innerHTML:'',textContent:'',hidden:false,disabled:false,files:[],addEventListener(e,f){this[e]=f;},reset(){},scrollIntoView(){}});return nodes.get(s);};
 vm.runInNewContext(fs.readFileSync(source,'utf8'),{$:node,esc,money:n=>`${n} đ`,toast:(...a)=>messages.push(a),openModal(){},closeModalFrom(){},URL,URLSearchParams,Date,Number,Promise,Array,Object,String,encodeURIComponent,FormData:class {append(){}},
  location:{origin:'http://localhost',search,reload(){reloads++;}},document:{addEventListener(e,f){events[e]=f;},querySelector:node},
  postJson:async(url,body)=>{calls.push({url,body});return post(url,body);},fetch:async url=>({ok:true,redirected:false,headers:{get:()=> 'application/json'},json:async()=>url.endsWith('/anh')?{url:'/uploads/refund-proof.png'}:url.includes('du-dieu-kien')?candidate:data})});
 await new Promise(setImmediate);return {node,events,messages,calls,reloads:()=>reloads};
}
test('refund screen escapes records and blocks duplicate approval while pending',async()=>{
 let release;const p=await page('src/main/resources/static/js/shop-owner/hoan-tien.js',{candidate:[{don_id:7,ma_don:'DH7',muc_hoan:50000,khieu_nai_id:null,loai:'Hoàn đơn'}],data:[{id:1,ma_don:'<script>x</script>',khach:'Khách',so_tien:50000,ly_do:'<img onerror=x>',trang_thai:'completed',bang_chung:'javascript:bad'}],post:()=>new Promise(r=>release=r)});
 assert.ok(!p.node('#refundList').innerHTML.includes('<script>'));assert.ok(!p.node('#refundList').innerHTML.includes('href="javascript:'));
 p.node('#refundCandidate').value='0';p.node('#refundAmount').value='50000';p.node('#refundReason').value='Hoàn đơn';const button={disabled:false};
 const pending=p.node('#refundApprove').submit({preventDefault(){},submitter:button});await p.node('#refundApprove').submit({preventDefault(){},submitter:button});assert.equal(p.calls.length,1);assert.equal(p.calls[0].body.don_id,7);assert.equal(button.disabled,true);release({id:1});await pending;assert.equal(button.disabled,false);
});
test('confirmation requires proof and sends bank reference only after explicit submit',async()=>{
 const p=await page('src/main/resources/static/js/shop-owner/hoan-tien.js',{data:[{id:2,ma_don:'DH2',so_tien:1000,trang_thai:'approved'}]});
 p.events.click({target:{closest:()=>({dataset:{refundComplete:'2'}})}});p.node('#refundTransfer').value='FT-001';const button={disabled:false};
 await p.node('#refundComplete').submit({preventDefault(){},submitter:button});assert.equal(p.calls.length,0);
 p.node('#refundPhoto').files=[{type:'image/png',size:20}];await p.node('#refundComplete').submit({preventDefault(){},submitter:button});
 assert.equal(p.calls[0].url,'/api/quan-tri/hoan-tien/2/xac-nhan');assert.equal(p.calls[0].body.ma_giao_dich,'FT-001');assert.equal(p.calls[0].body.bang_chung,'/uploads/refund-proof.png');
});

test('complaint deep link selects its own refund and never falls back to another order',async()=>{
 const candidate=[{don_id:7,ma_don:'DH7',khieu_nai_id:3,muc_hoan:1000},{don_id:8,ma_don:'DH8',khieu_nai_id:5,muc_hoan:2000}];
 const selected=await page('src/main/resources/static/js/shop-owner/hoan-tien.js',{candidate,search:'?khieu_nai_id=5'});
 assert.equal(selected.node('#refundCandidate').value,'1');assert.equal(selected.node('#refundAmount').value,2000);
 const missing=await page('src/main/resources/static/js/shop-owner/hoan-tien.js',{candidate,search:'?khieu_nai_id=99'});
 assert.equal(missing.node('#refundCandidate').value,'');
 await missing.node('#refundApprove').submit({preventDefault(){},submitter:{disabled:false}});
 assert.equal(missing.calls.length,0);assert.match(missing.messages[0][0],/Chưa có đơn/);
});
test('warehouse receipt rejects inconsistent counts, retains error on failure, and sends explicit quantities',async()=>{
 const p=await page('src/main/resources/static/js/shared/nhan-hoan.js',{data:{dong:[{lo_id:1,sku_id:2,sku:'<script>x</script>',ma_lo:'L1',da_xuat:3,han_dung:'2099-01-01'}],bien_ban:{}},post:async()=>{throw new Error('Trạng thái đã thay đổi');}});
 await p.events.click({target:{closest:()=>({disabled:false,dataset:{receiveReturn:'9'}})}});
 assert.ok(!p.node('#ngocBody').innerHTML.includes('<script>'));p.node('#returnActual0').value='2';p.node('#returnGood0').value='3';p.node('#returnReceiptNote').value='Kiểm hàng';
 await p.node('#receiveReturnForm').submit({preventDefault(){}});assert.equal(p.calls.length,0);
 p.node('#returnGood0').value='1';await p.node('#receiveReturnForm').submit({preventDefault(){}});assert.equal(p.calls[0].body.dong[0].thuc_nhan,2);assert.equal(p.calls[0].body.dong[0].dat,1);assert.match(p.node('#returnReceiptError').textContent,/đã thay đổi/);assert.equal(p.reloads(),0);
});

test('whole order complaint defaults to goods plus shipping and explains breakdown',async()=>{
 const p=await page('src/main/resources/static/js/shop-owner/hoan-tien.js',{candidate:[{don_id:1,ma_don:'DH1',khieu_nai_id:2,muc_hoan:175000,tien_hang:150000,phi_ship_hoan:25000}],search:'?khieu_nai_id=2'});
 assert.equal(p.node('#refundAmount').value,175000);assert.equal(p.node('#refundAmount').max,175000);
 assert.match(p.node('#refundLimit').textContent,/150000/);assert.match(p.node('#refundLimit').textContent,/25000/);
});
