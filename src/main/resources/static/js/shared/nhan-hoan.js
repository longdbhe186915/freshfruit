'use strict';
(() => {
    document.addEventListener('click',async e=>{
        const trigger=e.target.closest('[data-receive-return]');if(!trigger||trigger.disabled)return;
        const id=trigger.dataset.receiveReturn;trigger.disabled=true;
        try{
            const r=await fetch(`/api/quan-tri/van-don/${encodeURIComponent(id)}/hang-hoan`,{headers:{Accept:'application/json'}});
            if(r.redirected||!r.ok||!r.headers.get('Content-Type')?.includes('application/json'))throw new Error('Không tải được hàng đã xuất.');
            const data=await r.json(),lines=data.dong;
            if(data.bien_ban?.id||!lines.length)throw new Error('Vận đơn đã nhận hoàn hoặc không có hàng đã xuất.');
            $('#ngocTitle').textContent='Kho nhận hàng hoàn';
            $('#ngocBody').innerHTML=`<form id="receiveReturnForm"><p>Nhập theo số kiểm đếm thực tế. Hỏng = thực nhận − đạt; thiếu = đã xuất − thực nhận. Hàng khóa/hết hạn không được nhập lại hàng đạt.</p><div class="table-wrap"><table class="data-table"><thead><tr><th>Hàng / lô</th><th>Đã xuất</th><th>Thực nhận</th><th>Đạt</th></tr></thead><tbody>${lines.map((l,i)=>`<tr><td>${esc(l.sku)} · ${esc(l.ma_lo)}<div class="small muted">${esc(l.ten)} · hạn ${esc(l.han_dung)}</div></td><td>${esc(l.da_xuat)}</td><td><input class="input cell-input" type="number" id="returnActual${i}" min="0" max="${Number(l.da_xuat)}" step="1" required aria-label="Thực nhận ${esc(l.sku)}"></td><td><input class="input cell-input" type="number" id="returnGood${i}" min="0" max="${Number(l.da_xuat)}" step="1" required aria-label="Hàng đạt ${esc(l.sku)}"></td></tr>`).join('')}</tbody></table></div><div class="field mt-16"><label for="returnReceiptNote">Ghi chú kiểm nhận (ghi rõ hỏng/thiếu nếu có)</label><textarea id="returnReceiptNote" class="textarea" maxlength="500" required></textarea></div><p id="returnReceiptError" role="alert" class="notice notice-danger" hidden></p><div class="modal-footer modal-footer-flat"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit" id="receiveReturnSubmit">Xác nhận nhận hàng</button></div></form>`;
            $('#receiveReturnForm').addEventListener('submit',async event=>{
                event.preventDefault();const b=$('#receiveReturnSubmit');if(b.disabled)return;$('#returnReceiptError').hidden=true;
                const dong=lines.map((l,i)=>({lo_id:l.lo_id,sku_id:l.sku_id,thuc_nhan:Number($('#returnActual'+i).value),dat:Number($('#returnGood'+i).value)}));
                if(dong.some((d,i)=>!Number.isInteger(d.thuc_nhan)||!Number.isInteger(d.dat)||d.dat<0||d.thuc_nhan<d.dat||d.thuc_nhan>Number(lines[i].da_xuat))){$('#returnReceiptError').textContent='Số thực nhận/đạt không hợp lệ.';$('#returnReceiptError').hidden=false;return;}
                b.disabled=true;
                try{const result=await postJson(`/api/quan-tri/van-don/${encodeURIComponent(id)}/nhan-hoan`,{dong,ghi_chu:$('#returnReceiptNote').value.trim()});if(!result?.ok)throw new Error('Chưa nhận được xác nhận từ hệ thống.');closeModalFrom(b);toast('Đã nhận hàng hoàn và ghi tồn hàng đạt.');location.reload();}
                catch(err){$('#returnReceiptError').textContent=err.message;$('#returnReceiptError').hidden=false;}finally{b.disabled=false;}
            });
            openModal('ngocModal');
        }catch(err){toast(err.message,'error');}finally{trigger.disabled=false;}
    });
})();
