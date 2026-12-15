'use strict';
(async () => {
    const host=$('#customerRefund'),id=document.body.dataset.orderId;
    if(!host||!id)return;
    try{
        const r=await fetch(`/api/don-hang/${encodeURIComponent(id)}/hoan-tien`,{headers:{Accept:'application/json'}});
        if(r.redirected||!r.ok||!r.headers.get('Content-Type')?.includes('application/json'))throw new Error('Không tải được trạng thái hoàn tiền.');
        const refund=await r.json();if(!refund.id)return;
        host.hidden=false;host.innerHTML=`<section class="card"><div class="card-body"><h2>Hoàn tiền</h2><p><strong>${refund.status_code==='completed'?'Đã hoàn tiền':'Đã duyệt, chờ chuyển khoản'}</strong> · ${money(refund.amount)}</p><p>${esc(refund.reason)}</p>${refund.transfer_ref?`<p>Mã giao dịch: ${esc(refund.transfer_ref)}</p>`:''}<p class="small muted">Cửa hàng hoàn tiền bằng chuyển khoản bên ngoài hệ thống.</p></div></section>`;
    }catch(e){host.hidden=false;host.innerHTML=`<p class="notice notice-danger" role="alert">${esc(e.message)}</p>`;}
})();
