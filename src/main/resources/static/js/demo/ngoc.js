'use strict';
/*
 * Demo giao hàng, khiếu nại, đánh giá. Dữ liệu trong localStorage, không gọi API.
 * Luồng: data-page chọn loại màn -> render() dựng thanh lọc -> content() vẽ bảng hoặc màn chi tiết
 * -> bấm nút data-ngoc -> form một giao dịch -> lưu localStorage -> render() lại.
 */

// shortcut: mô phỏng trên một trình duyệt, thay bằng API có phân quyền khi tích hợp backend.
(() => {
    const page = document.body.dataset.page;
    const publicReviews = page === 'product-detail';
    if (!page?.startsWith('ngoc-') && !publicReviews) return;
    const admin = document.body.dataset.admin === 'true';
    const kind = publicReviews ? 'review' : page.slice(5);
    const key = 'ff_ngoc_demo_v1';
    const now = new Date().toISOString();
    const labels = {ready:'Chờ phân công', assigned:'Đã phân công', handed:'Đã bàn giao', delivering:'Đang giao', delivered:'Đã giao', failed:'Giao thất bại', returning:'Chờ hoàn kho', submitted:'Chờ tiếp nhận', reviewing:'Đang xử lý', awaiting_customer:'Chờ bổ sung', compensating:'Đang bồi thường', resolved:'Đã giải quyết', rejected:'Từ chối', withdrawn:'Đã rút'};
    const staff = ['Ngọc Vũ', 'Minh Anh'];
    const seed = () => ({
        orders: [
            {id:'DEMO-101', customer:CURRENT_CUSTOMER, product:1, qty:2, total:90000, status:'delivered', deliveredAt:now},
            {id:'DEMO-102', customer:CURRENT_CUSTOMER, product:2, qty:1, total:120000, status:'completed', deliveredAt:now},
            {id:'DEMO-103', customer:CURRENT_CUSTOMER, product:3, qty:2, total:180000, status:'shipped_out'},
            {id:'DEMO-104', customer:'Lan Phương', product:1, qty:3, total:135000, status:'shipped_out'}
        ],
        deliveries: [
            {id:'VD-101',order:'DEMO-103',name:CURRENT_CUSTOMER,phone:'0901 234 567',address:'12 Phố Huế, Hai Bà Trưng, Hà Nội',zone:'Hai Bà Trưng',slot:'09:00–12:00',date:todayISO(),cod:180000,status:'ready',staff:'',history:[]},
            {id:'VD-102',order:'DEMO-100',name:'Hiếu Phạm',phone:'0902 345 678',address:'8 Nguyễn Trãi, Thanh Xuân, Hà Nội',zone:'Thanh Xuân',slot:'14:00–17:00',date:todayISO(),cod:96000,status:'delivering',staff:'Ngọc Vũ',attempts:1,history:[{at:now,text:'Đã bàn giao; Ngọc Vũ bắt đầu giao lần 1.'}]},
            {id:'VD-103',order:'DEMO-099',name:'Tấn Lê',phone:'0903 456 789',address:'77 Láng Hạ, Đống Đa, Hà Nội',zone:'Đống Đa',slot:'09:00–12:00',date:todayISO(),cod:0,status:'failed',staff:'Ngọc Vũ',attempts:1,history:[{at:now,text:'Giao thất bại: khách vắng mặt.'}]}
        ],
        complaints:[{id:'KN-101',order:'DEMO-101',product:1,qty:1,reason:'Hỏng / thối',note:'Một phần trái cây bị dập khi nhận.',photo:'/images/tao.jpg',status:'awaiting_customer',created:now,events:[{at:now,text:'Khách gửi yêu cầu.'},{at:now,text:'Cửa hàng: vui lòng bổ sung ảnh bao bì.'}]}],
        reviews:[{id:'DG-101',order:'DEMO-102',product:2,author:CURRENT_CUSTOMER,rating:5,note:'Hoa quả tươi, đóng gói cẩn thận.',photo:'/images/dau.jpg',created:now,reply:'FreshFruit cảm ơn bạn đã ủng hộ!',hidden:false}, {id:'DG-102',order:'DEMO-098',product:1,author:'Lan Phương',rating:4,note:'Táo giòn, giao đúng khung giờ.',photo:'',created:now,reply:'',hidden:false}]
    });
    let db;
    try { db = JSON.parse(localStorage.getItem(key)) || seed(); }
    catch { db = seed(); toast('Không đọc được dữ liệu demo. Đang dùng dữ liệu mẫu.', 'warning'); }
    let query = '', filter = '', zone = '', slot = '', imagesOnly = false;
    // Khác rỗng: đang ở màn chi tiết vận đơn / khiếu nại có mã này (thay cho popup nhiều thao tác).
    let detailId = '';
    const badge = s => `<span class="badge badge-${['delivered','resolved'].includes(s)?'success':['failed','rejected','withdrawn'].includes(s)?'danger':'info'}">${esc(labels[s] || s)}</span>`;
    const button = (action,id,text,primary=false) => `<button type="button" class="btn btn-${primary?'primary':'outline'} btn-sm" data-ngoc="${action}" data-id="${esc(id)}">${text}</button>`;
    const select = (id,options,label) => `<label class="small" for="${id}">${label}</label><select class="select" id="${id}">${options.map(([v,t])=>`<option value="${esc(v)}">${esc(t)}</option>`).join('')}</select>`;
    const field = (name,label,type='text',value='',extra='') => `<div class="field"><label for="n-${name}">${label}</label><input class="input" id="n-${name}" name="${name}" type="${type}" value="${esc(value)}" ${extra}></div>`;
    const choices = (name,label,options) => `<div class="field">${select('n-'+name,options,label).replace('<select ',`<select name="${name}" `)}</div>`;
    const noteField = label => `<div class="field full"><label for="n-note">${label}</label><textarea class="input" name="note" id="n-note" rows="3" maxlength="1000" required></textarea></div>`;
    const photoField = () => field('photo','Ảnh minh chứng (JPG/PNG/WebP, tối đa 1 MB)','file','','accept="image/jpeg,image/png,image/webp"');
    const productName = id => productById(id)?.name || 'Sản phẩm';
    const imageHtml = src => src ? `<a href="${esc(src)}" target="_blank" rel="noopener"><img class="ngoc-evidence" src="${esc(src)}" alt="Ảnh minh chứng"></a>` : '';
    const eventList = events => `<h3 class="mt-24">Lịch sử xử lý</h3>${events.map(e=>`<div class="card card-body mt-16"><small class="muted">${esc(new Date(e.at).toLocaleString('vi-VN'))}</small><p class="ngoc-note">${esc(e.text)}</p>${imageHtml(e.photo)}</div>`).join('') || '<p class="muted">Chưa có lần giao.</p>'}`;
    function save() {
        try { localStorage.setItem(key,JSON.stringify(db)); return true; }
        catch { toast('Không lưu được dữ liệu. Bộ nhớ trình duyệt có thể đã đầy.', 'error'); return false; }
    }
    function mutate(fn) {
        const before = JSON.stringify(db);
        fn();
        if (!save()) { db=JSON.parse(before); return false; }
        render(); return true;
    }
    function modal(title,body) { $('#ngocTitle').textContent=title; $('#ngocBody').innerHTML=body; openModal('ngocModal'); }
    function form(title,body,onSubmit) {
        modal(title,`<form id="ngocForm"><div class="form-grid">${body}</div><p class="text-danger mt-16" id="ngocError" role="alert"></p><div class="ngoc-actions mt-24"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit">Lưu mô phỏng</button></div></form>`);
        $('#ngocForm').addEventListener('submit',async e=>{
            e.preventDefault(); const f=e.currentTarget; const data=Object.fromEntries(new FormData(f));
            const submit=f.querySelector('[type="submit"]'); submit.disabled=true;
            try {
                data.photo = await readPhoto(data.photo);
                const before=JSON.stringify(db);
                const error=onSubmit(data);
                if(error) { $('#ngocError').textContent=error; return; }
                if(save()) { $('#ngocModal').classList.remove('open'); render(); toast('Đã lưu thay đổi demo.'); }
                else { db=JSON.parse(before); $('#ngocError').textContent='Chưa lưu được. Hãy đóng hộp thoại và thử lại.'; }
            } catch(err) { $('#ngocError').textContent=err.message; }
            finally { submit.disabled=false; }
        });
    }
    async function readPhoto(file) {
        if (!file?.size) return '';
        if (!['image/jpeg','image/png','image/webp'].includes(file.type) || file.size>1024*1024) throw new Error('Chọn ảnh JPG, PNG hoặc WebP tối đa 1 MB.');
        return new Promise((resolve,reject)=>{ const r=new FileReader(); r.onload=()=>resolve(r.result); r.onerror=()=>reject(new Error('Không đọc được ảnh.')); r.readAsDataURL(file); });
    }
    function table(headers,rows) {
        return `<div class="card"><div class="table-wrap"><table class="data-table"><thead><tr>${headers.map(h=>`<th>${h}</th>`).join('')}</tr></thead><tbody>${rows.join('') || `<tr><td colspan="${headers.length}"><div class="empty-state">Không có dữ liệu phù hợp. Hãy đổi bộ lọc.</div></td></tr>`}</tbody></table></div></div>`;
    }
    const stats = values => { if($('#ngocStats')) $('#ngocStats').innerHTML=values.map(([value,label])=>`<div class="card stat-card"><div><div class="value">${esc(value)}</div><div class="label">${label}</div></div></div>`).join(''); };
    function toolbar(options,extras='') {
        $('#ngocToolbar').innerHTML=`<div class="search"><input class="input" id="ngocSearch" type="search" placeholder="Tìm mã đơn, tên hoặc nội dung..." aria-label="Tìm kiếm" value="${esc(query)}"></div>${select('ngocFilter',[['','Tất cả'],...options],'Lọc kết quả')}${extras}`;
        $('#ngocFilter').value=filter;
        $('#ngocSearch').addEventListener('input',e=>{query=e.target.value; content();});
        $('#ngocFilter').addEventListener('change',e=>{filter=e.target.value; content();});
    }
    const matches = obj => Object.values(obj).filter(v=>typeof v==='string').join(' ').toLocaleLowerCase('vi').includes(query.toLocaleLowerCase('vi'));
    function render() {
        if(kind==='delivery') {
            if(admin) $('#ngocActions').innerHTML=button('receive','','Tiếp nhận đơn xuất kho',true);
            else $('#ngocActions').innerHTML='<p class="muted">Nhân viên demo: Ngọc Vũ</p>';
            toolbar(Object.entries(labels).slice(0,8),select('ngocZone',[['','Mọi khu vực'],...['Hai Bà Trưng','Thanh Xuân','Đống Đa','Cầu Giấy'].map(x=>[x,x])],'Khu vực')+select('ngocSlot',[['','Mọi khung giờ'],['09:00–12:00','09:00–12:00'],['14:00–17:00','14:00–17:00']],'Khung giờ'));
            $('#ngocZone').value=zone; $('#ngocSlot').value=slot;
            $('#ngocZone').onchange=e=>{zone=e.target.value;content();}; $('#ngocSlot').onchange=e=>{slot=e.target.value;content();};
        } else if(kind==='complaint') {
            $('#ngocActions').innerHTML=admin?button('export','','Xuất báo cáo CSV'):button('newComplaint','','Tạo khiếu nại',true);
            toolbar(Object.entries(labels).slice(8),admin?field('from','Từ ngày','date')+field('to','Đến ngày','date'):'');
            if(admin) { $('#n-from').onchange=content; $('#n-to').onchange=content; }
        } else {
            if(!publicReviews) $('#ngocActions').innerHTML=admin?'':button('newReview','','Viết đánh giá',true);
            toolbar([1,2,3,4,5].map(n=>[String(n),n+' sao']),'<label class="small"><input type="checkbox" id="ngocImages"> Chỉ có hình ảnh</label>');
            $('#ngocImages').checked=imagesOnly; $('#ngocImages').onchange=e=>{imagesOnly=e.target.checked;content();};
        }
        content();
    }
    function visibleComplaints() {
        return db.complaints.filter(c=>(admin || db.orders.find(o=>o.id===c.order)?.customer===CURRENT_CUSTOMER) && (!filter||c.status===filter) && matches(c) && (!$('#n-from')?.value || c.created.slice(0,10)>=$('#n-from').value) && (!$('#n-to')?.value || c.created.slice(0,10)<=$('#n-to').value));
    }
    function content() {
        let rows;
        ['ngocStats','ngocToolbar','ngocActions'].forEach(id=>{ const el=document.getElementById(id); if(el) el.hidden=!!detailId; });
        if(detailId) {
            if(kind==='delivery') deliveryDetail(db.deliveries.find(x=>x.id===detailId));
            else complaintDetail(db.complaints.find(x=>x.id===detailId));
            return;
        }
        if(kind==='delivery') {
            rows=db.deliveries.filter(d=>(admin||d.staff==='Ngọc Vũ')&&(!filter||d.status===filter)&&(!zone||d.zone===zone)&&(!slot||d.slot===slot)&&matches(d));
            stats([[rows.length,'Vận đơn'],[rows.filter(d=>d.status==='delivering').length,'Đang giao'],[rows.filter(d=>d.status==='delivered').length,'Giao thành công'],[rows.filter(d=>d.status==='failed').length,'Giao thất bại']]);
            $('#ngocContent').innerHTML=table(['Vận đơn / Đơn hàng','Người nhận','Khu vực / Khung giờ','COD','Nhân viên','Trạng thái','Thao tác'],rows.map(d=>`<tr><td><strong>${esc(d.id)}</strong><div class="muted small">${esc(d.order)}</div></td><td>${esc(d.name)}<div class="muted small">${esc(d.phone)}</div></td><td>${esc(d.zone)}<div class="small muted">${fmtDate(d.date)} · ${esc(d.slot)}</div></td><td>${money(d.cod)}</td><td>${esc(d.staff||'Chưa phân công')}</td><td>${badge(d.status)}</td><td class="cell-actions">${button('deliveryDetail',d.id,'Chi tiết')}</td></tr>`));
        } else if(kind==='complaint') {
            rows=visibleComplaints(); const resolved=rows.filter(c=>c.status==='resolved').length;
            stats([[rows.length,'Khiếu nại theo bộ lọc'],[rows.filter(c=>!['resolved','rejected','withdrawn'].includes(c.status)).length,'Đang mở'],[rows.length?Math.round(resolved/rows.length*100)+'%':'—','Tỷ lệ đã giải quyết'],[money(rows.filter(c=>c.status==='resolved'&&c.method==='refund').reduce((n,c)=>n+(c.amount||0),0)),'Hoàn tiền đã xác nhận']]);
            $('#ngocContent').innerHTML=table(['Mã / Ngày tạo','Đơn hàng / Sản phẩm','Nguyên nhân','Trạng thái','Thao tác'],rows.map(c=>`<tr><td><strong>${esc(c.id)}</strong><div class="small muted">${fmtDate(c.created)}</div></td><td>${esc(c.order)}<div class="small muted">${esc(productName(c.product))} · ${c.qty} sản phẩm</div></td><td>${esc(c.reason)}</td><td>${badge(c.status)}</td><td class="cell-actions">${button('complaintDetail',c.id,'Chi tiết')}</td></tr>`));
            if(admin) {
                const groups=Object.groupBy(rows,c=>c.reason);
                $('#ngocContent').innerHTML+=`<div class="card mt-24"><div class="card-header"><h3>Thống kê theo nguyên nhân và sản phẩm</h3></div><div class="card-body">${Object.entries(groups).map(([reason,list])=>`<p>${esc(reason)}: <strong>${list.length}</strong> · ${esc([...new Set(list.map(c=>productName(c.product)))].join(', '))}</p>`).join('')||'Chưa có khiếu nại.'}</div></div>`;
            }
        } else {
            rows=db.reviews.filter(r=>!r.deleted && (admin || (publicReviews?!r.hidden&&r.product===Number(document.body.dataset.productId):r.author===CURRENT_CUSTOMER)) && (!filter||r.rating===Number(filter)) && (!imagesOnly||r.photo) && matches(r));
            const published=db.reviews.filter(r=>!r.hidden&&!r.deleted&&(!publicReviews||r.product===Number(document.body.dataset.productId)));
            const avg=published.length?(published.reduce((n,r)=>n+r.rating,0)/published.length).toFixed(1):'—';
            stats([[published.length,'Đánh giá công khai'],[avg,'Điểm trung bình / 5'],[rows.filter(r=>r.photo).length,'Có hình ảnh'],[rows.filter(r=>!r.reply).length,'Chưa phản hồi']]);
            $('#ngocContent').innerHTML=`<p class="muted">${publicReviews?`${avg}/5 · ${published.length} đánh giá công khai`:rows.length+' đánh giá theo bộ lọc'}</p>`+ (rows.map(r=>`<article class="card card-body mt-16"><div class="section-head"><div><strong>${esc(r.author)}</strong><div class="muted small">${fmtDate(r.created)} · ${esc(productName(r.product))}</div></div><span class="badge badge-success">${r.rating}/5 sao</span></div><p class="ngoc-note">${esc(r.note)}</p>${imageHtml(r.photo)}${r.reply?`<div class="card card-body mt-16"><strong>FreshFruit phản hồi</strong><p class="ngoc-note">${esc(r.reply)}</p></div>`:''}${r.hidden?`<p class="text-danger">Đã ẩn: ${esc(r.hideReason)}</p>`:''}<div class="ngoc-actions mt-16">${admin?(!r.reply?button('reply',r.id,'Phản hồi'):'')+(!r.hidden?button('hide',r.id,'Ẩn đánh giá'):''):(!publicReviews&&Date.now()-Date.parse(r.created)<=7*86400000?button('editReview',r.id,'Chỉnh sửa')+button('deleteReview',r.id,'Xóa đánh giá'):'')}</div></article>`).join('')||'<div class="card empty-state">Chưa có đánh giá phù hợp.</div>');
        }
    }
    // Màn chi tiết vẽ thẳng vào vùng nội dung. Mỗi nút trong đó mở form một giao dịch, lưu xong render() vẽ lại.
    function detailView(title,body) {
        $('#ngocContent').innerHTML=`<div class="card"><div class="card-header"><h3>${esc(title)}</h3>${button('back','','Về danh sách')}</div><div class="card-body">${body}</div></div>`;
    }
    function deliveryDetail(d) {
        let actions='';
        if(admin) {
            if(['ready','assigned'].includes(d.status)) actions+=button('assign',d.id,'Phân công');
            if(d.status==='assigned') actions+=button('handover',d.id,'Xác nhận bàn giao',true);
            if(d.status==='failed') actions+=button('retry',d.id,'Hẹn giao lại')+button('return',d.id,'Chuyển chờ hoàn kho');
        } else {
            if(d.status==='handed') actions+=button('start',d.id,'Bắt đầu giao',true);
            if(d.status==='delivering') actions+=button('success',d.id,'Giao thành công',true)+button('fail',d.id,'Giao thất bại');
        }
        detailView('Vận đơn '+d.id,`<p>${badge(d.status)}</p><div class="summary-list mt-16"><div class="summary-row"><span>Người nhận</span><strong>${esc(d.name)} · ${esc(d.phone)}</strong></div><p>${esc(d.address)}</p><p>${fmtDate(d.date)} · ${esc(d.slot)}</p><div class="summary-row"><span>COD cần thu</span><strong>${money(d.cod)}</strong></div><p>Nhân viên: ${esc(d.staff||'Chưa phân công')} · Số lần giao: ${d.attempts||0}</p></div><div class="ngoc-actions mt-16">${actions}</div>${d.status==='returning'?'<p class="muted mt-16">Chờ bộ phận kho kiểm tra thực nhận và chất lượng. Demo không tự nhập lại tồn kho.</p>':''}${eventList(d.history)}`);
    }
    const log=(obj,text,photo='')=>(obj.history||obj.events).push({at:new Date().toISOString(),text,photo});
    function complaintDetail(c) {
        let actions='';
        if(admin) {
            if(c.status==='submitted') actions+=button('accept',c.id,'Tiếp nhận',true);
            if(c.status==='reviewing') actions+=button('request',c.id,'Yêu cầu bổ sung')+button('resolve',c.id,'Phương án bồi thường',true)+button('reject',c.id,'Từ chối');
            if(c.status==='compensating') actions+=button('settle',c.id,'Xác nhận bồi thường',true);
        } else {
            if(c.status==='awaiting_customer') actions+=button('supplement',c.id,'Bổ sung thông tin',true);
            if(['submitted','reviewing','awaiting_customer'].includes(c.status)) actions+=button('withdraw',c.id,'Rút khiếu nại');
        }
        detailView('Khiếu nại '+c.id,`<p>${badge(c.status)}</p><p class="mt-16">Đơn ${esc(c.order)} · ${esc(productName(c.product))} · Số lượng ${c.qty}</p><p><strong>${esc(c.reason)}</strong></p><p class="ngoc-note">${esc(c.note)}</p>${imageHtml(c.photo)}${c.amount?`<p class="mt-16">Phương án: ${c.method==='refund'?'Hoàn tiền ngoài hệ thống':'Voucher riêng'} · ${money(c.amount)}</p>`:''}<div class="ngoc-actions mt-16">${actions}</div>${eventList(c.events)}`);
    }
    function complaintForm() {
        const eligible=db.orders.filter(o=>o.customer===CURRENT_CUSTOMER&&['delivered','completed'].includes(o.status)&&Date.now()-Date.parse(o.deliveredAt)<=86400000);
        if(!eligible.length) { toast('Không có đơn trong 24 giờ từ khi giao.', 'warning'); return; }
        form('Tạo khiếu nại',choices('order','Đơn / Sản phẩm',eligible.map(o=>[o.id,`${o.id} · ${productName(o.product)} · đã mua ${o.qty}`]))+field('qty','Số lượng khiếu nại','number',1,'min="1" step="1" required')+choices('reason','Lý do',[['Hỏng / thối','Hỏng / thối'],['Thiếu hàng','Thiếu hàng'],['Sai sản phẩm','Sai sản phẩm'],['Khác','Khác']])+noteField('Mô tả vấn đề')+photoField(),data=>{
            const o=eligible.find(x=>x.id===data.order); const qty=Number(data.qty);
            if(!Number.isInteger(qty)||qty<1||qty>o.qty) return 'Số lượng phải nằm trong số lượng đã mua.';
            if(!data.note.trim()) return 'Vui lòng mô tả vấn đề.';
            if(data.reason==='Hỏng / thối'&&!data.photo) return 'Hàng hỏng / thối cần ảnh minh chứng.';
            const used=db.complaints.filter(c=>c.order===o.id&&c.product===o.product&&!['withdrawn','rejected'].includes(c.status)).reduce((n,c)=>n+c.qty,0);
            if(used+qty>o.qty) return 'Số lượng đã có khiếu nại mở hoặc đã bồi thường không thể gửi lại.';
            db.complaints.unshift({id:'KN-'+Date.now(),order:o.id,product:o.product,qty,reason:data.reason,note:data.note.trim(),photo:data.photo,status:'submitted',created:new Date().toISOString(),events:[{at:new Date().toISOString(),text:'Khách tạo khiếu nại.'}]});
        });
    }
    function reviewForm(existing) {
        const eligible=db.orders.filter(o=>o.customer===CURRENT_CUSTOMER&&o.status==='completed');
        if(!eligible.length) {toast('Chỉ đánh giá sản phẩm mua lẻ trong đơn hoàn tất.', 'warning');return;}
        form(existing?'Chỉnh sửa đánh giá':'Viết đánh giá', (existing?`<p class="full">${esc(existing.order)} · ${esc(productName(existing.product))}</p>`:choices('order','Sản phẩm từ đơn hoàn tất',eligible.map(o=>[o.id,o.id+' · '+productName(o.product)])))+choices('rating','Điểm đánh giá',[5,4,3,2,1].map(n=>[String(n),n+' sao']))+noteField('Nội dung đánh giá')+photoField(),data=>{
            if(!data.note.trim()) return 'Vui lòng nhập nội dung đánh giá.';
            const o=existing?db.orders.find(o=>o.id===existing.order):eligible.find(o=>o.id===data.order);
            if(!existing&&db.reviews.some(r=>r.order===o.id&&r.product===o.product&&!r.deleted)) return 'Bạn đã đánh giá sản phẩm trong đơn này.';
            if(existing) Object.assign(existing,{rating:Number(data.rating),note:data.note.trim(),photo:data.photo||existing.photo});
            else db.reviews.unshift({id:'DG-'+Date.now(),order:o.id,product:o.product,author:CURRENT_CUSTOMER,rating:Number(data.rating),note:data.note.trim(),photo:data.photo,created:new Date().toISOString(),reply:'',hidden:false});
        });
        if(existing) {$('#n-note').value=existing.note;$('#n-rating').value=existing.rating;}
    }
    document.addEventListener('click',e=>{
        const b=e.target.closest('[data-ngoc]'); if(!b) return;
        const action=b.dataset.ngoc,id=b.dataset.id;
        const d=db.deliveries.find(x=>x.id===id),c=db.complaints.find(x=>x.id===id),r=db.reviews.find(x=>x.id===id);
        if(action==='deliveryDetail'||action==='complaintDetail') { detailId=id; return content(); }
        if(action==='back') { detailId=''; return content(); }
        if(action==='newComplaint') return complaintForm();
        if(action==='newReview'||action==='editReview') return reviewForm(r);
        if(action==='receive') {
            const available=db.orders.filter(o=>o.status==='shipped_out'&&!db.deliveries.some(d=>d.order===o.id));
            if(!available.length) return toast('Mọi đơn xuất kho đã có vận đơn.', 'warning');
            return form('Tiếp nhận đơn đã xuất kho',choices('order','Đơn hàng',available.map(o=>[o.id,o.id+' · '+o.customer]))+field('phone','Số điện thoại','tel','','required pattern="[0-9 +]{9,15}"')+field('address','Địa chỉ tại Hà Nội','text','','required maxlength="250"')+choices('zone','Khu vực giao hàng',['Hai Bà Trưng','Thanh Xuân','Đống Đa','Cầu Giấy'].map(x=>[x,x]))+field('date','Ngày giao','date',todayISO(),'required')+choices('slot','Khung giờ',[['09:00–12:00','09:00–12:00'],['14:00–17:00','14:00–17:00']]),data=>{
                if(!data.address.trim()||data.date<todayISO()) return 'Nhập địa chỉ và ngày giao từ hôm nay.';
                const o=available.find(o=>o.id===data.order);
                db.deliveries.push({id:'VD-'+Date.now(),order:o.id,name:o.customer,phone:data.phone,address:data.address,zone:data.zone,date:data.date,slot:data.slot,cod:o.total,status:'ready',staff:'',history:[{at:new Date().toISOString(),text:'Tiếp nhận đơn đã xuất kho.'}]});
            });
        }
        if(action==='assign') return form('Phân công nhân viên',choices('staff','Nhân viên giao hàng',staff.map(x=>[x,x])),data=>{d.staff=data.staff;d.status='assigned';log(d,'Phân công cho '+data.staff);});
        if(['handover','start','return'].includes(action)) {
            const next={handover:'handed',start:'delivering',return:'returning'}[action];
            mutate(()=>{d.status=next;if(action==='start') d.attempts=(d.attempts||0)+1;log(d,{handover:'Đã bàn giao cho nhân viên.',start:'Bắt đầu lần giao '+d.attempts,return:'Chuyển chờ hoàn kho; chờ kho xác nhận thực nhận.'}[action]);});
            return;
        }
        if(action==='retry') return form('Hẹn giao lại',field('date','Ngày giao lại','date',todayISO(),'required')+choices('slot','Khung giờ',[['09:00–12:00','09:00–12:00'],['14:00–17:00','14:00–17:00']])+choices('staff','Nhân viên',staff.map(x=>[x,x]))+noteField('Ghi chú hẹn lại'),data=>{if(data.date<todayISO())return 'Ngày giao lại không được trong quá khứ.';Object.assign(d,{date:data.date,slot:data.slot,staff:data.staff,status:'assigned'});log(d,'Hẹn giao lại '+data.date+' · '+data.slot+'. Cần bàn giao mới. '+data.note);});
        if(action==='success') return form('Xác nhận giao thành công',`<p class="full">COD cần thu: <strong>${money(d.cod)}</strong></p>`+field('amount','COD thực thu','number',d.cod,'min="0" step="1" required')+photoField(),data=>{if(Number(data.amount)!==d.cod)return 'COD thực thu phải đúng số tiền cần thu.';if(!data.photo)return 'Vui lòng chọn ảnh minh chứng giao thành công.';d.status='delivered';log(d,'Giao thành công. COD thực thu '+money(d.cod),data.photo);});
        if(action==='fail') return form('Ghi nhận giao thất bại',choices('reason','Nguyên nhân',[['Khách vắng mặt','Khách vắng mặt'],['Sai địa chỉ','Sai địa chỉ'],['Khách từ chối','Khách từ chối'],['Khác','Khác']])+noteField('Mô tả lần giao')+photoField(),data=>{if(!data.note.trim())return 'Vui lòng ghi rõ tình huống giao thất bại.';d.status='failed';log(d,'Giao thất bại: '+data.reason+'. '+data.note,data.photo);});
        if(action==='accept') {mutate(()=>{c.status='reviewing';log(c,'Cửa hàng tiếp nhận xử lý.');});return;}
        if(['request','supplement','reject','resolve','settle'].includes(action)) {
            let fields=noteField({request:'Thông tin cần bổ sung',supplement:'Nội dung bổ sung',reject:'Lý do từ chối',resolve:'Lý do và phương án',settle:'Chứng từ hoàn tiền hoặc mã voucher riêng'}[action]);
            if(['supplement','settle'].includes(action))fields+=photoField();
            if(action==='resolve')fields+=choices('method','Hình thức',[['refund','Hoàn tiền ngoài hệ thống'],['voucher','Voucher riêng do Khánh cấp']])+field('amount','Giá trị bồi thường','number','','min="1" step="1" required');
            return form('Xử lý khiếu nại '+c.id,fields,data=>{
                if(!data.note.trim())return 'Vui lòng nhập nội dung.';
                if(action==='resolve'){
                    const o=db.orders.find(o=>o.id===c.order); const max=Math.floor(o.total/o.qty*c.qty);
                    if(!Number.isInteger(Number(data.amount))||Number(data.amount)<1||Number(data.amount)>max)return 'Giá trị tối đa theo số lượng khiếu nại: '+money(max);
                    c.method=data.method;c.amount=Number(data.amount);
                }
                if(action==='settle'&&c.method==='refund'&&!data.photo)return 'Hoàn tiền ngoài hệ thống cần ảnh chứng từ.';
                c.status={request:'awaiting_customer',supplement:'reviewing',reject:'rejected',resolve:'compensating',settle:'resolved'}[action];
                log(c,`${admin?'Cửa hàng':'Khách hàng'}: ${data.note}`,data.photo);
            });
        }
        if(action==='withdraw'||action==='deleteReview') return openConfirm(action==='withdraw'?'Rút khiếu nại này?':'Xóa đánh giá của bạn?',()=>{mutate(()=>{if(c){c.status='withdrawn';log(c,'Khách rút khiếu nại.');}else r.deleted=true;});$('#ngocModal').classList.remove('open');});
        if(action==='reply'||action==='hide') return form(action==='reply'?'Phản hồi công khai':'Ẩn đánh giá',noteField(action==='reply'?'Phản hồi của cửa hàng':'Lý do kiểm duyệt'),data=>{if(!data.note.trim())return 'Vui lòng nhập nội dung.';if(action==='reply')r.reply=data.note.trim();else{r.hidden=true;r.hideReason=data.note.trim();r.moderator='Quản trị viên demo';}});
        if(action==='export') {
            const csvCell=v=>'"'+String(v).replace(/^[=+@-]/,"'").replaceAll('"','""')+'"';
            const data=[['Mã','Đơn','Sản phẩm','Nguyên nhân','Trạng thái','Ngày tạo'],...visibleComplaints().map(c=>[c.id,c.order,productName(c.product),c.reason,labels[c.status],c.created])];
            const url=URL.createObjectURL(new Blob(['\uFEFF'+data.map(row=>row.map(csvCell).join(',')).join('\r\n')],{type:'text/csv;charset=utf-8;'}));
            const a=document.createElement('a');a.href=url;a.download='bao-cao-khieu-nai.csv';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
        }
    });
    render();
})();
