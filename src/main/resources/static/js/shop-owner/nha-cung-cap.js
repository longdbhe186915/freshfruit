'use strict';
/*
 * Màn nhà cung cấp: GET /api/quan-tri/nha-cung-cap -> bảng.
 * Thêm / sửa / ngừng hợp tác: POST hoặc PATCH -> tải lại bảng.
 */
(() => {
    const table = BO.list(BO.app, {
        heads: ['Tên', 'Số điện thoại', 'Địa chỉ', 'Trạng thái', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/nha-cung-cap'),
        empty: 'Không có nhà cung cấp phù hợp.',
        filters: [{ name: 'q', html: BO.search('q', 'Tìm theo tên hoặc số điện thoại'), test: (s, v) => `${s.ten} ${s.sdt}`.toLowerCase().includes(v.trim().toLowerCase()) }],
        row: (s) => `<tr><td>${esc(s.ten)}</td><td>${esc(s.sdt)}</td><td>${esc(s.dia_chi)}</td>
            <td>${s.hoat_dong ? BO.badge('Đang hợp tác', 'success') : BO.badge('Đã ngừng', 'warning')}</td>
            <td class="cell-actions">${BO.button('edit', 'Sửa', s.id)}${s.hoat_dong ? BO.button('stop', 'Ngừng hợp tác', s.id, 'danger') : ''}</td></tr>`
    });

    function edit(s) {
        BO.form(s ? 'Sửa nhà cung cấp' : 'Thêm nhà cung cấp',
            `<div class="form-grid">${BO.input('ten', 'Tên', { value: s?.ten, attrs: 'required maxlength="150"' })}
             ${BO.input('sdt', 'Số điện thoại', { type: 'tel', value: s?.sdt, attrs: 'required maxlength="15"' })}
             ${BO.input('dia_chi', 'Địa chỉ', { value: s?.dia_chi, attrs: 'required maxlength="255"', cls: 'full' })}</div>`,
            async (v) => {
                if (table.all().some((x) => x.id !== s?.id && x.sdt === v.sdt))
                    throw Object.assign(new Error('Số điện thoại đã thuộc nhà cung cấp khác.'), { status: 409, data: { field: 'sdt' } });
                await BO.send(s ? `/api/quan-tri/nha-cung-cap/${s.id}` : '/api/quan-tri/nha-cung-cap', v, s ? 'PATCH' : 'POST');
                toast('Đã lưu nhà cung cấp.');
                table.reload();
            });
    }

    BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm nhà cung cấp</button>';
    BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
    BO.on(BO.app, {
        edit: (id) => edit(table.find(id)),
        stop: (id) => BO.confirm('Ngừng hợp tác', `Ngừng hợp tác với "${table.find(id).ten}"? Nhà cung cấp này sẽ không chọn được ở phiếu mua mới.`, 'Ngừng hợp tác', async () => {
            await BO.send(`/api/quan-tri/nha-cung-cap/${id}`, { hoat_dong: false }, 'PATCH');
            table.reload();
        })
    });
})();
