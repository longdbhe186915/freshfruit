'use strict';
(() => {
    const methods = [['single','Một lần'],['multiple','Nhiều lần']];
    const status = x => !x.harvest_type ? 'Chờ bổ sung' : Number(x.is_active) ? 'Đang dùng' : 'Đã ngừng';
    async function edit(x, reload) {
        try {
            const all = await CT.catalog('quy-trinh-canh-tac');
            const words = text => text.trim().normalize().replace(/\s+/g,' ').toLowerCase();
            const choices = purpose => all.filter(p => {
                if (p.status_code !== 'active' || p.procedure_type !== purpose) return false;
                const current = purpose === 'initial' ? x.procedure_id : x.aftercare_procedure_id;
                const [group, title] = words(p.name).split(' · ');
                return Number(current) === Number(p.id) || (title && (words(x.name)+' ').startsWith(group+' '));
            })
                .map(p => [p.id,p.name + ' · ' + p.days + ' ngày']);
            const locked = Number(x.in_use) && x.harvest_type;
            const form = BO.form(x.name, '<div class="stack"><p>' + esc(x.traits || '') + '</p>'
                + BO.select('harvest_type','Hình thức thu',methods,x.harvest_type,{attrs:locked?'disabled':'required'})
                + (locked ? '<small>Còn kế hoạch hoặc mùa vụ đang thực hiện. Chưa thể đổi hình thức thu.</small>' : '')
                + BO.select('procedure_id','Quy trình ban đầu',choices('initial'),x.procedure_id,{attrs:'required'})
                + '<div data-care>' + BO.select('aftercare_procedure_id','Quy trình chăm sóc sau thu',choices('aftercare'),x.aftercare_procedure_id)
                + '<p class="muted">Khi nhân viên ghi thu hoạch và vụ tiếp tục chăm sóc, hệ thống dùng quy trình được lưu gần nhất tại đây. Áp dụng cho mọi nhà kính trồng giống này. Các giai đoạn đã tạo được giữ nguyên.</p></div>'
                + BO.input('density','Mật độ (cây/m²)',{type:'number',value:x.density,attrs:'required min="0.0001" step="0.0001"'})
                + BO.input('expected_growth_days','Số ngày sinh trưởng',{type:'number',value:x.expected_growth_days,attrs:'required min="1" step="1"'})
                + '</div>', async data => {
                    const harvest_type=locked?x.harvest_type:data.harvest_type;
                    await CT.act('giong-cay/'+x.id,{harvest_type, density:data.density,expected_growth_days:data.expected_growth_days,
                        procedure_id:data.procedure_id, aftercare_procedure_id:harvest_type==='multiple'?
                            data.aftercare_procedure_id:null},reload,'PUT');
                });
            const fields=form.elements;
            fields.harvest_type.onchange=()=>{
                const multiple=fields.harvest_type.value==='multiple';
                form.querySelector('[data-care]').hidden=!multiple;
                fields.aftercare_procedure_id.required=multiple;
            };
            fields.harvest_type.onchange();
            fields.procedure_id.onchange=()=>{
                const step=all.find(p=>String(p.id)===fields.procedure_id.value);
                if(step) fields.expected_growth_days.value=step.days;
            };
        } catch(e) { toast(e.message,'error'); }
    }
    CT.listPage({path:'giong-cay',
        cols:[['Giống từ shop',x=>'<span class="variety-name">'+(x.photo?'<img class="thumb-sm" loading="lazy" src="'+esc(x.photo)+'" alt="">':'')+esc(x.name)+'</span>'],
            ['Mã sản phẩm',CT.text('product_id')],['Hình thức thu',x=>methods.find(m=>m[0]===x.harvest_type)?.[1] || '—'],
            ['Mật độ (cây/m²)',x=>esc(x.density || '—')],['Số ngày',x=>esc(x.expected_growth_days || '—')],
            ['Ban đầu',x=>esc(x.procedure_name || '—')],['Chăm sóc',x=>esc(x.care_name || '—')],
            ['Trạng thái',x=>BO.badge(status(x),!x.harvest_type?'warning':Number(x.is_active)?'success':'')]],
        acts:(x,reload)=>[[x.harvest_type?'Chi tiết và sửa':'Bổ sung',()=>edit(x,reload)],
            ...(x.harvest_type && !Number(x.in_use)?[[Number(x.is_active)?'Ngừng':'Kích hoạt',()=>BO.confirm('Trạng thái giống', (Number(x.is_active)?'Ngừng sử dụng ':'Kích hoạt ') + x.name + '?','Xác nhận',
                ()=>CT.act('giong-cay/'+x.id+'/trang-thai',
                {is_active:!Number(x.is_active)},reload,'PATCH'))]]:[])]
    });
})();
