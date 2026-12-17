'use strict';
(() => {
    let candidates = [], refunds = [], selected;
    const icon = (name) => `<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><use href="/images/ui/admin-icons.svg#${name}"></use></svg>`;
    const time = (v) => {
        if (!v) return '—';
        const d = new Date(v);
        if (Number.isNaN(d.getTime())) return '—';
        return `${d.toLocaleTimeString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour12: false })} · ${d.toLocaleDateString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })}`;
    };
    async function get(url) {
        const r=await fetch(url,{headers:{Accept:'application/json'}});
        if(r.redirected || !r.ok || !r.headers.get('Content-Type')?.includes('application/json'))throw new Error('Không tải được dữ liệu. Kiểm tra đăng nhập và thử lại.');
        return r.json();
    }
    function currentCandidate(){const value=$('#refundCandidate').value;return value===''?undefined:candidates[Number(value)];}
    function pick(){const c=currentCandidate();$('#refundAmount').value=c?.muc_hoan||'';$('#refundAmount').max=c?.muc_hoan||'';$('#refundAmount').readOnly=!c?.khieu_nai_id;const info=$('#refundLimit');if(info)info.textContent=!c?'':Number(c.phi_ship_hoan)>0?`Ho\u00e0n to\u00e0n b\u1ed9: ti\u1ec1n h\u00e0ng ${money(c.tien_hang)} + ph\u00ed ship ${money(c.phi_ship_hoan)} = ${money(c.muc_hoan)}. N\u1ebfu ho\u00e0n m\u1ed9t ph\u1ea7n, t\u1ed1i \u0111a ${money(c.tien_hang)}, kh\u00f4ng g\u1ed3m ph\u00ed ship.`:c.khieu_nai_id?`Ho\u00e0n ti\u1ec1n h\u00e0ng t\u1ed1i \u0111a ${money(c.muc_hoan)}, kh\u00f4ng g\u1ed3m ph\u00ed ship.`:'\u0110\u01a1n kh\u00f4ng giao \u0111\u01b0\u1ee3c ho\u00e0n \u0111\u1ee7 ti\u1ec1n th\u1ef1c thu.';}
    function renderStats(){
        const stats=$('#refundStats');if(!stats)return;
        const approved=refunds.filter(r=>r.trang_thai==='approved').length;
        const completed=refunds.filter(r=>r.trang_thai==='completed').length;
        const cards=[
            ['is-blue','clipboard',candidates.length,'Đơn chờ duyệt hoàn',`${candidates.length} đơn`],
            ['','ticket',refunds.length,'Tổng phiếu hoàn',`${refunds.length} phiếu`],
            ['is-amber','coins',approved,'Chờ chuyển khoản',`${approved} đơn`],
            ['is-green','award',completed,'Đã hoàn tiền',`${completed} đã hoàn`]
        ];
        stats.innerHTML=cards.map(([tone,code,val,label,sub])=>`<div class="card stat-card refund-stat ${tone}">
            <div class="refund-stat-body">
                <div class="value">${val}</div>
                <div class="label">${label}</div>
                <div class="refund-stat-sub">${sub}</div>
            </div>
            <span class="refund-stat-chip" aria-hidden="true">${icon(code)}</span>
        </div>`).join('');
    }
    function renderRow(r){
        const done=r.trang_thai==='completed';
        const ref=r.ma_giao_dich?`<div class="small muted refund-ref">${esc(r.ma_giao_dich)}</div>`:'';
        const action=r.trang_thai==='approved'
            ?`<button class="btn btn-primary btn-sm" type="button" data-refund-complete="${r.id}">Xác nhận chuyển khoản</button>`
            :`<div class="refund-action-cell">${safeLink(r.bang_chung)}${ref}</div>`;
        return `<tr>
            <td><strong>${esc(r.ma_don)}</strong><div class="small muted">${esc(r.khach||'—')}</div></td>
            <td class="refund-amount-col"><strong>${money(r.so_tien)}</strong></td>
            <td><div class="refund-reason">${esc(r.ly_do||'—')}</div></td>
            <td><span class="badge badge-${done?'success':'warning'}">${done?'Đã hoàn tiền':'Chờ chuyển khoản'}</span><div class="small muted refund-time">${esc(time(r.hoan_luc||r.duyet_luc))}</div></td>
            <td>${action}</td>
        </tr>`;
    }
    async function load(){
        $('#refundList').innerHTML='<div class="card empty-state" role="status">Đang tải danh sách hoàn tiền...</div>';
        try{
            [candidates,refunds]=await Promise.all([get('/api/quan-tri/hoan-tien/du-dieu-kien'),get('/api/quan-tri/hoan-tien')]);
            $('#refundCandidate').innerHTML=candidates.map((c,i)=>`<option value="${i}">${esc(c.ma_don)} · ${esc(c.loai)} · tối đa ${money(c.muc_hoan)}</option>`).join('')||'<option value="">Chưa có đơn đủ điều kiện</option>';
            const claim=new URLSearchParams(location.search||'').get('khieu_nai_id');
            if(claim){const index=candidates.findIndex(c=>String(c.khieu_nai_id)===claim);if(index>=0)$('#refundCandidate').value=String(index);else{$('#refundCandidate').innerHTML='<option value="">Khiếu nại được chọn chưa đủ điều kiện hoàn hoặc đã có phiếu hoàn</option>'+$('#refundCandidate').innerHTML;$('#refundCandidate').value='';}}
            pick();
            renderStats();
            $('#refundList').innerHTML=`<section class="card refund-history-card">
                <div class="card-header"><h2>Lịch sử phiếu hoàn tiền</h2><span class="small muted">${refunds.length} phiếu hoàn</span></div>
                ${refunds.length
                    ?`<div class="table-wrap"><table class="data-table"><thead><tr><th>Đơn / khách hàng</th><th>Số tiền hoàn</th><th>Lý do hoàn</th><th>Trạng thái</th><th>Thao tác</th></tr></thead><tbody>${refunds.map(renderRow).join('')}</tbody></table></div>`
                    :'<div class="empty-state">Chưa có phiếu hoàn tiền.</div>'}
            </section>`;
        }catch(e){
            $('#refundCandidate').innerHTML='<option value="">Không tải được danh sách đủ điều kiện</option>';
            $('#refundStats').innerHTML='';
            $('#refundList').innerHTML=`<div class="card empty-state"><p class="text-danger" role="alert">${esc(e.message)}</p><button class="btn btn-outline mt-16" type="button" data-refund-retry>Thử lại</button></div>`;
        }
    }
    function safeLink(v){try{const u=new URL(v,location.origin);return ['https:','http:'].includes(u.protocol)?`<a class="btn btn-outline btn-sm refund-proof-link" href="${esc(u.href)}" target="_blank" rel="noopener noreferrer">${icon('search')}Xem bằng chứng</a>`:'';}catch{return '';}}
    $('#refundCandidate').addEventListener('change',pick);
    $('#refundReload').addEventListener('click',load);
    $('#refundApprove').addEventListener('submit',async e=>{
        e.preventDefault();const c=currentCandidate(),button=e.submitter||$('#refundApprove button');if(button.disabled)return;
        if(!c){toast('Chưa có đơn đủ điều kiện.','error');return;}button.disabled=true;
        try{await postJson('/api/quan-tri/hoan-tien',{don_id:c.don_id,khieu_nai_id:c.khieu_nai_id,so_tien:$('#refundAmount').value,ly_do:$('#refundReason').value.trim()});toast('Đã duyệt hoàn, đang chờ chuyển khoản.');$('#refundReason').value='';await load();}catch(err){toast(err.message,'error');}finally{button.disabled=false;}
    });
    document.addEventListener('click',e=>{const b=e.target.closest('[data-refund-complete]');if(b){selected=refunds.find(r=>String(r.id)===b.dataset.refundComplete);if(!selected)return;$('#refundComplete').reset();$('#refundConfirmInfo').textContent=`${selected.ma_don} · ${money(selected.so_tien)}. Chỉ xác nhận sau khi đã chuyển khoản cho khách.`;$('#refundConfirmSection').hidden=false;$('#refundConfirmSection').scrollIntoView({behavior:'smooth'});return;}if(e.target.closest('[data-refund-retry]'))load();});
    $('#refundCancel').addEventListener('click',()=>{$('#refundConfirmSection').hidden=true;selected=null;});
    $('#refundComplete').addEventListener('submit',async e=>{
        e.preventDefault();const button=e.submitter||$('#refundComplete button[type="submit"]');if(button.disabled||!selected)return;
        const refund=selected;let proof;const photo=$('#refundPhoto').files[0];
        if(!photo){toast('T\u1ea3i \u1ea3nh ch\u1ee9ng t\u1eeb chuy\u1ec3n kho\u1ea3n.','error');return;}button.disabled=true;
        try{
            if(photo){const body=new FormData();body.append('file',photo);const token=document.querySelector('meta[name="_csrf"]')?.content,header=document.querySelector('meta[name="_csrf_header"]')?.content;const r=await fetch('/api/quan-tri/hoan-tien/anh',{method:'POST',headers:token?{[header]:token}:{},body});if(r.redirected||!r.ok||!r.headers.get('Content-Type')?.includes('application/json'))throw new Error('Không tải được ảnh bằng chứng.');proof=(await r.json()).url;}
            await postJson(`/api/quan-tri/hoan-tien/${refund.id}/xac-nhan`,{ma_giao_dich:$('#refundTransfer').value.trim(),bang_chung:proof});toast('Đã xác nhận hoàn tiền.');$('#refundConfirmSection').hidden=true;selected=null;await load();
        }catch(err){toast(err.message,'error');}finally{button.disabled=false;}
    });
    load();
})();
