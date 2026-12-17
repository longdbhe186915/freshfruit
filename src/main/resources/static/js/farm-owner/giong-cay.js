'use strict';
(() => {
    const showTypes = BO.params().get('tab') === 'loai';
    const typePath = 'giong-cay/loai-cay';
    const tab = (key, title, current) => '<a class="btn ' + (current ? 'btn-primary" aria-current="page' : 'btn-outline') + '" href="?tab=' + key + '">' + title + '</a>';
    BO.app.insertAdjacentHTML('beforebegin', '<nav class="toolbar" aria-label="Danh mục cây trồng">'
        + tab('loai','Loại cây',showTypes) + tab('giong','Giống cây',!showTypes) + '</nav>');

    function editType(reload, x = {}) {
        BO.form(x.id ? 'Sửa loại cây' : 'Thêm loại cây',
            BO.input('name','Tên loại cây',{value:x.name, attrs:'required maxlength="150" placeholder="Ví dụ: Dưa lưới"',
                hint:'Dùng tên chung như <strong>Dưa lưới</strong>. Tránh thêm “Quả”, tên giống hoặc chữ “Test”. Tên giống phải bắt đầu bằng toàn bộ tên loại, ví dụ <strong>Dưa lưới Hàn Test</strong>.'})
            + BO.input('shelf_life_days','Hạn dùng tham khảo sau thu hoạch (ngày)',{type:'number',value:x.shelf_life_days,attrs:'required min="1" step="1"'}),
            data => CT.act(x.id ? typePath + '/' + x.id : typePath,
                {name:data.name,shelf_life_days:Number(data.shelf_life_days)},reload,x.id ? 'PUT' : 'POST'));
    }

    if (showTypes) {
        const varietyLink = x => '?tab=giong&f2=' + encodeURIComponent(x.name);
        CT.listPage({path:typePath, add:['Thêm loại cây',editType],
            cols:[['Mã',CT.text('code')],['Loại cây',x => '<a href="' + esc(varietyLink(x)) + '">' + esc(x.name) + '</a>'],['Hạn dùng',x => esc(x.shelf_life_days) + ' ngày'],
                ['Giống',x => Number(x.varieties) ? '<a href="?tab=giong&amp;f2=' + encodeURIComponent(x.name) + '">' + esc(x.varieties) + ' giống</a>' : '0'],
                ['Quy trình',CT.text('procedures')],['Sản phẩm',CT.text('products')],
                ['Trạng thái',x => Number(x.is_active) ? BO.badge('Đang dùng','success') : BO.badge('Đã ngừng','warning')]],
            acts:(x,reload) => {
                const route = typePath + '/' + x.id;
                const actions = [];
                if (Number(x.is_active)) actions.push(['Thêm giống', () => edit(reload,{plant_type_id:x.id, fromType:true})]);
                actions.push(['Sửa',() => editType(reload,x)]);
                const linked = Number(x.varieties) || Number(x.procedures) || Number(x.products);
                if (!Number(x.is_active) || !Number(x.active_varieties))
                    actions.push([Number(x.is_active) ? 'Ngừng' : 'Kích hoạt',() => CT.act(route+'/trang-thai',{is_active:!Number(x.is_active)},reload,'PATCH')]);
                if (linked) actions.push(['Chi tiết',() => BO.modal(x.name,'<p>Còn ' + Number(x.active_varieties)
                    + ' giống đang hoạt động. Có thể ngừng loại cây khi tất cả giống đã ngừng. Muốn xóa, hãy gỡ hết liên kết giống, quy trình và sản phẩm.</p>')]);
                else actions.push(['Xóa',() => BO.confirm('Xóa loại cây','Xóa loại cây “'+x.name+'”?','Xóa',() => CT.act(route,undefined,reload,'DELETE'))]);
                return actions;
            }
        });
        return;
    }

    async function edit(reload, x = {}) {
        try {
            const [types, procedures] = await Promise.all([BO.get('/api/quan-tri/loai-cay'), CT.catalog('quy-trinh-canh-tac')]);
            const selectedType = x.plant_type_id ?? types.find(t => t.ten === BO.params().get('f2'))?.id;
            if (x.fromType && !types.some(t => String(t.id) === String(selectedType))) throw new Error('Loại cây đã ngừng. Hãy tải lại danh sách.');
            const html = `<div class="stack"><div class="form-grid">
                ${BO.select('plant_type_id','Loại cây',types.filter(t => t.ten !== 'Trái cây tươi').map(t => [t.id,t.ten]),selectedType,{attrs:Number(x.used) || x.fromType ? 'disabled' : 'required'})}
                ${BO.input('name', 'Tên giống', { value: x.name, attrs: Number(x.used) ? 'readonly' : 'required maxlength="150"', hint: Number(x.used) ? '' : 'Giữ nguyên tên loại ở đầu, rồi thêm đặc điểm hoặc tên giống.' })}
                <p class="full muted">${Number(x.used) ? 'Giống đã lập vụ. Tên và loại cây được giữ nguyên.' : x.product_id ? 'Tên và loại cây sẽ đồng bộ với sản phẩm trên shop.' : 'Lưu giống sẽ tạo sản phẩm nháp trong danh mục Chờ phân loại.'}</p>
                ${BO.input('expected_growth_days', 'Số ngày sinh trưởng', { type: 'number', value: x.expected_growth_days, attrs: 'required min="1" step="1"' })}
                ${BO.input('density', 'Mật độ (cây/m²)', { type: 'number', value: x.density, attrs: 'required min="0.0001" step="0.0001"' })}
                </div>
                ${BO.select('procedure_id', 'Quy trình mặc định', [], x.procedure_id, { hint: 'Có thể đổi khi lập mùa vụ.' })}
                ${x.photo ? '<div><img class="thumb-sm" src="' + esc(x.photo) + '" alt="Ảnh sản phẩm"> Ảnh hiện do shop quản lý</div>'
                    : BO.field('photo','Ảnh sản phẩm (tùy chọn)','<input type="file" name="photo" accept="image/jpeg,image/png,image/webp"><small>Dùng làm ảnh đại diện tại kho và shop.</small>')}
                ${BO.field('traits', 'Mô tả giống', '<textarea class="textarea" name="traits" required rows="4" maxlength="1000">' + esc(x.traits || '') + '</textarea>')}</div>`;
            const form = BO.form(x.id ? 'Sửa giống' : 'Thêm giống', html, async data => {
                const { expected_growth_days, traits } = data;
                const type = types.find(t => String(t.id) === String(data.plant_type_id || x.plant_type_id));
                const normalize = s => s.normalize('NFC').trim().replace(/\s+/gu,' ').toLowerCase();
                if (type) {
                    const prefix = normalize(type.ten), name = normalize(data.name);
                    if (name !== prefix && !name.startsWith(prefix+' ') && !name.startsWith(prefix+'-')) {
                        const message = 'Tên giống phải bắt đầu bằng “'+type.ten+'”. Nếu tên loại quá cụ thể, hãy sửa trong tab Loại cây.';
                        throw Object.assign(new Error(message), {status:400,data:{field:'name',message}});
                    }
                }
                const photo = data.photo?.size ? (await CT.upload([data.photo]))[0] : undefined;
                await BO.send(CT.api(x.id ? 'giong-cay/' + x.id : 'giong-cay'),
                    { photo, name: data.name, plant_type_id: data.plant_type_id || x.plant_type_id, expected_growth_days, traits, suitable_conditions: x.suitable_conditions || '', density: data.density, procedure_id: data.procedure_id || null }, x.id ? 'PUT' : 'POST');
                toast('Đã lưu giống cây.');
                reload();
            });
            const fields = form.elements;
            let suggested = x.name === x.type_name ? x.name : '';
            const refresh = () => {
                if (!Number(x.used) && (!fields.name.value.trim() || fields.name.value === suggested)) {
                    suggested = fields.plant_type_id.value ? fields.plant_type_id.selectedOptions[0].textContent : '';
                    fields.name.value = suggested;
                }
                const type = fields.plant_type_id.value;
                const options = procedures.filter(p => p.status_code === 'active' && String(p.plant_type_id) === String(type));
                fields.procedure_id.innerHTML = BO.options(options.map(p => [p.id, p.name]), !x.id && options.length === 1 ? options[0].id : x.procedure_id, 'Chưa chọn');
            };
            fields.plant_type_id.onchange = refresh;
            refresh();
        } catch (e) { toast(e.message, 'error'); }
    }

    function deletionHint(x) {
        if (Number(x.used)) return Number(x.in_use)
            ? 'Giống đang có kế hoạch hoặc mùa vụ nên chưa thể ngừng và không thể xóa. Khi vụ kết thúc hoặc bị hủy, bạn có thể ngừng giống.'
            : 'Giống đã từng lập vụ, kể cả vụ đã hủy. Chỉ có thể ngừng sử dụng để giữ lịch sử.';
        if (!Number(x.unused_draft)) return 'Không thể xóa vì sản phẩm liên kết không còn là bản nháp nguyên gốc chưa dùng. Hãy kiểm tra danh mục, tên, mô tả, ảnh, SKU và dữ liệu kho. Bạn vẫn có thể ngừng giống.';
        return 'Đóng cửa sổ này và chọn Xóa ở dòng giống.' + (x.product_id ? ' Sản phẩm nháp liên kết cũng sẽ bị xóa.' : '') + ' Quy trình canh tác được giữ lại.';
    }

    CT.listPage({ path: 'giong-cay', add: ['Thêm giống', edit],
        cols: [['Tên giống', x => '<span class="variety-name">' + (x.photo ? '<img class="thumb-sm" loading="lazy" src="' + esc(x.photo) + '" alt=""> ' : '') + esc(x.name) + '</span>'], ['Loại cây', CT.text('type_name')], ['Sản phẩm', x => esc(x.product_name || 'Chưa liên kết') + (x.product_status === 'draft' ? ' · Nháp' : x.product_status === 'off_sale' ? ' · Ngừng bán' : '')], ['Mật độ (cây/m²)', x => esc(x.density || 'Chưa có')], ['Quy trình', x => esc(x.procedure_name || 'Chưa chọn')], ['Số ngày', CT.text('expected_growth_days')],
            ['Mô tả', CT.text('traits')], ['Đang dùng', x => Number(x.in_use) ? 'Đang có vụ' : Number(x.is_active) ? 'Có' : 'Không']],
        acts: (x, reload) => [['Chi tiết', () => BO.modal(x.name,
            '<h3>Mô tả giống</h3><p>' + esc(x.traits) + (x.suitable_conditions ? '</p><h3>Điều kiện đã lưu</h3><p>' + esc(x.suitable_conditions) : '')
            + '</p><h3>Quy trình mặc định</h3><p>' + esc(x.procedure_name || 'Chưa chọn') + '</p><h3>Điều kiện xóa</h3><p>' + deletionHint(x) + '</p>')],
            ...(x.procedure_id && !Number(x.used) ? [['Xem quy trình', () => CT.showProcedure(x.procedure_id)]] : []), ...(Number(x.type_active) ? [['Sửa', () => edit(reload, x)]] : []),
            ...(!Number(x.used) && Number(x.unused_draft) ? [['Xóa', () => BO.confirm('Xóa giống cây',
                'Xóa giống “' + x.name + '”' + (x.product_id ? ' và sản phẩm nháp “' + x.product_name + '”' : '') + '? Quy trình canh tác vẫn được giữ lại.',
                'Xóa', () => CT.act('giong-cay/' + x.id,undefined,reload,'DELETE'))]] : []),
            ...(Number(x.in_use) || !Number(x.type_active) ? [] : [[Number(x.is_active) ? 'Ngừng' : 'Kích hoạt', () => CT.act(`giong-cay/${x.id}/trang-thai`, { is_active: !Number(x.is_active) }, reload, 'PATCH')]])]
    });
})();
