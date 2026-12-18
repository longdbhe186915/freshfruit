'use strict';
/*
 * Màn danh mục: GET /api/quan-tri/danh-muc -> bảng.
 * Thêm / sửa / ẩn hiện / đổi thứ tự: POST hoặc PATCH -> tải lại bảng.
 */
(() => {
    const table = BO.list(BO.app, {
        heads: ['Tên', 'Số sản phẩm', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/danh-muc').then((d) => d.sort((a, b) => a.thu_tu - b.thu_tu)),
        empty: 'Chưa có danh mục.',
        row: (c) => `<tr><td>${esc(c.ten)}</td><td>${BO.num(c.so_san_pham)}</td>
            <td class="cell-actions">${BO.button('edit', 'Sửa', c.id)}
                ${c.hien_thi ? '' : BO.button('toggle', 'Hiện', c.id)}
                ${c.so_san_pham === 0 ? BO.button('remove', 'Xóa', c.id, 'danger') : ''}</td></tr>`
    });

    function edit(c) {
        BO.form(c ? 'Sửa danh mục' : 'Thêm danh mục',
            `<div class="form-grid">${BO.input('ten', 'Tên danh mục', { value: c?.ten, attrs: 'required maxlength="100"', cls: 'full' })}
             ${BO.field('mo_ta', 'Mô tả', `<textarea class="textarea" id="f-mo_ta" name="mo_ta">${esc(c?.mo_ta)}</textarea>`, '', 'full')}</div>`,
            // Lưu: POST …/danh-muc | PATCH …/danh-muc/{id} -> CategoryController.create | update
            //   -> CategoryService.create | update. Gửi: ten, mo_ta. Xong: toast, tải lại bảng.
            // BE tự làm: danh mục mới xếp cuối và mặc định hiện; cấm đổi tên hoặc ẩn danh mục "Nhà vườn".
            async (v, form) => {
                const same = table.all().some((x) => x.id !== c?.id && x.ten.trim().toLowerCase() === v.ten.toLowerCase());
                if (same) throw Object.assign(new Error('Tên danh mục đã tồn tại.'), { status: 409, data: { field: 'ten' } });
                await BO.send(c ? `/api/quan-tri/danh-muc/${c.id}` : '/api/quan-tri/danh-muc', v, c ? 'PATCH' : 'POST');
                toast('Đã lưu danh mục.');
                table.reload();
            });
    }

    BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm danh mục</button>';
    // Thêm danh mục: chỉ chạy ở JS, không gọi BE (mở form; API gọi ở nút Lưu).
    BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
    BO.on(BO.app, {
        // Sửa: chỉ chạy ở JS, không gọi BE (mở form có sẵn dữ liệu; API gọi ở nút Lưu).
        edit: (id) => edit(table.find(id)),
        // Hiện: PATCH …/danh-muc/{id} -> CategoryController.update
        //   -> CategoryService.update. Gửi: hien_thi = true. Xong: tải lại bảng.
        toggle: async (id) => {
            await BO.send(`/api/quan-tri/danh-muc/${id}`, { hien_thi: !table.find(id).hien_thi }, 'PATCH');
            table.reload();
        },
        // Xóa: DELETE …/danh-muc/{id} -> CategoryController.delete
        //   -> CategoryService.delete. Gửi: không có body (có hộp xác nhận). Xong: toast, tải lại bảng.
        // BE tự làm: không xóa danh mục "Nhà vườn" và danh mục còn sản phẩm (kể cả nháp, đã tắt bán).
        remove: (id) => BO.confirm('Xóa danh mục', `Xóa danh mục "${table.find(id).ten}"? Không hoàn tác được.`, 'Xóa', async () => {
            await BO.send(`/api/quan-tri/danh-muc/${id}`, undefined, 'DELETE');
            toast('Đã xóa danh mục.');
            table.reload();
        })
    });
})();
