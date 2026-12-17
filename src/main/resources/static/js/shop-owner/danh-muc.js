'use strict';
/*
 * Màn danh mục: GET /api/quan-tri/danh-muc -> bảng.
 * Thêm / sửa / ẩn hiện / đổi thứ tự: POST hoặc PATCH -> tải lại bảng.
 */
(() => {
    const byOrder = () => table.all().slice().sort((a, b) => a.thu_tu - b.thu_tu);
    const table = BO.list(BO.app, {
        heads: ['Tên', 'Số sản phẩm', 'Hiển thị', 'Thứ tự', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/danh-muc').then((d) => d.sort((a, b) => a.thu_tu - b.thu_tu)),
        empty: 'Chưa có danh mục.',
        row: (c) => `<tr><td>${esc(c.ten)}</td><td>${BO.num(c.so_san_pham)}</td>
            <td>${c.hien_thi ? BO.badge('Đang hiện', 'success') : BO.badge('Đang ẩn', 'warning')}</td>
            <td>${BO.num(c.thu_tu)}</td>
            <td class="cell-actions">${BO.button('edit', 'Sửa', c.id)}
                ${BO.button('toggle', c.hien_thi ? 'Ẩn' : 'Hiện', c.id)}
                ${BO.button('up', 'Lên', c.id)}${BO.button('down', 'Xuống', c.id)}
                ${c.so_san_pham === 0 ? BO.button('remove', 'Xóa', c.id, 'danger') : ''}</td></tr>`
    });

    function edit(c) {
        BO.form(c ? 'Sửa danh mục' : 'Thêm danh mục',
            `<div class="form-grid">${BO.input('ten', 'Tên danh mục', { value: c?.ten, attrs: 'required maxlength="100"', cls: 'full' })}
             ${BO.field('mo_ta', 'Mô tả', `<textarea class="textarea" id="f-mo_ta" name="mo_ta">${esc(c?.mo_ta)}</textarea>`, '', 'full')}</div>`,
            async (v, form) => {
                const same = table.all().some((x) => x.id !== c?.id && x.ten.trim().toLowerCase() === v.ten.toLowerCase());
                if (same) throw Object.assign(new Error('Tên danh mục đã tồn tại.'), { status: 409, data: { field: 'ten' } });
                await BO.send(c ? `/api/quan-tri/danh-muc/${c.id}` : '/api/quan-tri/danh-muc', v, c ? 'PATCH' : 'POST');
                toast('Đã lưu danh mục.');
                table.reload();
            });
    }

    async function move(id, step) {
        const rows = byOrder(), i = rows.findIndex((x) => String(x.id) === id), other = rows[i + step];
        if (!other) throw new Error(step < 0 ? 'Danh mục đang ở đầu danh sách.' : 'Danh mục đang ở cuối danh sách.');
        // shortcut: hai PATCH không nguyên tử, thay bằng một endpoint đổi thứ tự khi làm backend.
        try {
            await BO.send(`/api/quan-tri/danh-muc/${rows[i].id}`, { thu_tu: other.thu_tu }, 'PATCH');
            await BO.send(`/api/quan-tri/danh-muc/${other.id}`, { thu_tu: rows[i].thu_tu }, 'PATCH');
        } finally {
            table.reload();
        }
    }

    BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm danh mục</button>';
    BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
    BO.on(BO.app, {
        edit: (id) => edit(table.find(id)),
        toggle: async (id) => {
            await BO.send(`/api/quan-tri/danh-muc/${id}`, { hien_thi: !table.find(id).hien_thi }, 'PATCH');
            table.reload();
        },
        remove: (id) => BO.confirm('Xóa danh mục', `Xóa danh mục "${table.find(id).ten}"? Không hoàn tác được.`, 'Xóa', async () => {
            await BO.send(`/api/quan-tri/danh-muc/${id}`, undefined, 'DELETE');
            toast('Đã xóa danh mục.');
            table.reload();
        }),
        up: (id) => move(id, -1),
        down: (id) => move(id, 1)
    });
})();
