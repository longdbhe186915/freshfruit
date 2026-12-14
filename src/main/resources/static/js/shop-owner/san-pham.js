'use strict';
/*
 * Màn sản phẩm: tải danh mục, loại cây, mùa -> GET /api/quan-tri/san-pham -> bảng.
 * Thêm / sửa: POST hoặc PUT; bật tắt bán: PATCH trang-thai.
 * Ảnh là màn riêng ?anh=<id>: tải lên, đặt đại diện, xóa -> tải lại ảnh.
 */
(() => {
    let categories = [], trees = [], seasons = [], table;

    const missing = (p) => [!p.so_bien_the_dang_ban && 'biến thể đang bán', !p.loai_cay_id && 'loại cây'].filter(Boolean);

    function start() {
        // Có ?anh=<id> thì trang là màn quản lý ảnh của sản phẩm đó, không dựng danh sách.
        const imageId = BO.params().get('anh');
        if (imageId) return images(imageId);
        table = BO.list(BO.app, {
            heads: ['Ảnh', 'Tên', 'Danh mục', 'Trạng thái', 'Thao tác'],
            load: () => BO.get('/api/quan-tri/san-pham'),
            empty: 'Không có sản phẩm phù hợp.',
            filters: [
                { name: 'q', html: BO.search('q', 'Tìm theo tên'), test: (p, v) => p.ten.toLowerCase().includes(v.trim().toLowerCase()) },
                { name: 'danh_muc', html: BO.filter('danh_muc', 'Mọi danh mục', categories.map((c) => [c.id, c.ten])), test: (p, v) => String(p.danh_muc_id) === v },
                { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', [['ban', 'Đang bán'], ['tat', 'Đã tắt bán']]), test: (p, v) => p.dang_ban === (v === 'ban') }
            ],
            row: (p) => `<tr><td>${p.anh_dai_dien ? `<img class="thumb-sm" src="${esc(p.anh_dai_dien)}" alt="${esc(p.ten)}">` : '<span class="muted small">Chưa có</span>'}</td>
                <td>${esc(p.ten)}</td><td>${esc(p.ten_danh_muc)}</td>
                <td>${p.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Đã tắt bán', 'warning')}</td>
                <td class="cell-actions">${BO.button('edit', 'Sửa', p.id)}<a class="btn btn-outline btn-sm" href="?anh=${esc(p.id)}">Ảnh</a>
                    ${BO.button('toggle', p.dang_ban ? 'Tắt bán' : 'Bật bán', p.id)}</td></tr>`
        });
        BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm sản phẩm</button>';
        BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
        BO.on(BO.app, {
            edit: async (id) => edit(await BO.get(`/api/quan-tri/san-pham/${id}`)),
            toggle: async (id) => {
                const p = table.find(id), on = !p.dang_ban;
                if (on && missing(p).length) throw new Error(`Chưa bật bán được vì thiếu ${missing(p).join(' và ')}.`);
                await BO.send(`/api/quan-tri/san-pham/${id}/trang-thai`, { dang_ban: on }, 'PATCH');
                toast(on ? 'Đã bật bán.' : 'Đã tắt bán. Đơn đã đặt không bị ảnh hưởng.');
                table.reload();
            }
        });
    }

    function edit(p) {
        const checks = seasons.map((s) => `<label><input type="checkbox" name="mua" value="${esc(s.ma)}" ${p?.mua?.includes(s.ma) ? 'checked' : ''}> ${esc(s.ten)}</label>`).join(' ');
        BO.form(p ? 'Sửa sản phẩm' : 'Thêm sản phẩm',
            `<div class="form-grid">
             ${BO.input('ten', 'Tên sản phẩm', { value: p?.ten, attrs: 'required maxlength="150"', cls: 'full' })}
             ${BO.select('danh_muc_id', 'Danh mục', categories.map((c) => [c.id, c.ten]), p?.danh_muc_id, { attrs: 'required' })}
             ${BO.select('loai_cay_id', 'Batchại cây', trees.map((t) => [t.id, t.ten]), p?.loai_cay_id, { attrs: 'required', hint: 'Dùng để tính hạn dùng.' })}
             ${BO.field('mo_ta', 'Mô tả', `<textarea class="textarea" id="f-mo_ta" name="mo_ta">${esc(p?.mo_ta)}</textarea>`, '', 'full')}
             <fieldset class="field full" data-field="mua"><legend>Mùa</legend><div class="check-row">${checks}</div></fieldset></div>`,
            async (v, form) => {
                const body = { ten: v.ten, mo_ta: v.mo_ta, danh_muc_id: Number(v.danh_muc_id), loai_cay_id: Number(v.loai_cay_id), mua: new FormData(form).getAll('mua') };
                const same = table.all().some((x) => x.id !== p?.id && x.danh_muc_id === body.danh_muc_id && x.ten.trim().toLowerCase() === v.ten.toLowerCase());
                if (same) throw Object.assign(new Error('Danh mục này đã có sản phẩm cùng tên.'), { status: 409, data: { field: 'ten' } });
                await BO.send(p ? `/api/quan-tri/san-pham/${p.id}` : '/api/quan-tri/san-pham', body, p ? 'PUT' : 'POST');
                toast('Đã lưu sản phẩm.');
                table.reload();
            });
    }

    async function images(id) {
        BO.actions.innerHTML = '<a class="btn btn-outline" href="?">Về danh sách</a>';
        BO.app.innerHTML = '<div class="card"><div class="card-body"></div></div>';
        const host = $('.card-body', BO.app);
        const draw = (p) => {
            host.innerHTML = `<div class="field" data-field="file"><label for="f-file">Tải ảnh lên</label>
                <input class="input" id="f-file" type="file" accept="image/*"></div>
                ${p.anh?.length ? `<div class="image-grid mt-16">${p.anh.map((a) => `<div class="image-tile ${a.dai_dien ? 'primary' : ''}">
                    <img src="${esc(a.url)}" alt="Ảnh của ${esc(p.ten)}"><div class="body">
                    ${a.dai_dien ? BO.badge('Đại diện', 'success') : BO.button('primary', 'Đặt đại diện', a.id)}
                    ${BO.button('remove', 'Xóa', a.id, 'danger')}</div></div>`).join('')}</div>` : '<div class="empty-state">Chưa có ảnh.</div>'}`;
        };
        const reload = () => BO.view(host, () => BO.get(`/api/quan-tri/san-pham/${id}`), draw);
        host.onchange = async (e) => {
            if (!e.target.files?.[0]) return;
            BO.clearErrors(host);
            const data = new FormData();
            data.append('file', e.target.files[0]);
            try {
                await BO.upload(`/api/quan-tri/san-pham/${id}/anh`, data);
                await reload();
            } catch (err) { BO.fieldError(host, 'file', err.message); }
        };
        host.onclick = async (e) => {
            const b = e.target.closest('[data-act]');
            if (!b) return;
            const url = `/api/quan-tri/san-pham/${id}/anh/${b.dataset.id}`;
            if (b.dataset.act === 'remove') {
                return BO.confirm('Xóa ảnh', 'Xóa ảnh này khỏi sản phẩm?', 'Xóa', async () => {
                    await BO.send(url, undefined, 'DELETE');
                    await reload();
                });
            }
            BO.clearErrors(host);
            b.disabled = true;
            try {
                await BO.send(url, { dai_dien: true }, 'PATCH');
                await reload();
            } catch (err) { b.disabled = false; BO.showError(b, err.message); }
        };
        await reload();
    }

    BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/danh-muc'), BO.get('/api/quan-tri/loai-cay'), BO.get('/api/mua')]),
        (data) => { [categories, trees, seasons] = data; start(); });
})();
