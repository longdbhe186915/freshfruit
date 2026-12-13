'use strict';
/*
 * Màn Chiến dịch khuyến mãi của chủ shop (templates/shop-owner/catalog/chien-dich.html).
 * LUỒNG:
 *   danh sách -> GET  /api/quan-tri/chien-dich
 *   ô chọn    -> GET  /api/quan-tri/chien-dich/san-pham  (sản phẩm đang bán)
 *   chi tiết  -> GET  /api/quan-tri/chien-dich/{id}
 *   lưu       -> POST /api/quan-tri/chien-dich | PUT /api/quan-tri/chien-dich/{id}
 *   chạy/kết thúc -> PATCH /api/quan-tri/chien-dich/{id}/trang-thai {trang_thai}
 * Máy chủ chặn sửa/đổi trạng thái chiến dịch đã kết thúc; JS chỉ hiện lỗi trả về.
 */
(() => {
    const NHAN = {
        draft: ['Nháp', 'info'],
        active: ['Đang chạy', 'success'],
        ended: ['Đã kết thúc', 'danger']
    };
    let sanPhamCache = null;

    const nhan = (tt) => BO.badge(...(NHAN[tt] || [tt, '']));

    async function sanPham() {
        if (!sanPhamCache) sanPhamCache = await BO.get('/api/quan-tri/chien-dich/san-pham');
        return sanPhamCache;
    }

    const table = BO.list(BO.app, {
        heads: ['Chiến dịch', 'Thời gian', 'Sản phẩm', 'Trạng thái', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/chien-dich'),
        empty: 'Chưa có chiến dịch nào.',
        filters: [
            { name: 'q', html: BO.search('q', 'Tìm theo tên chiến dịch'), test: (v, x) =>
                    v.ten.toLowerCase().includes(x.trim().toLowerCase()) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái',
                    Object.entries(NHAN).map(([k, [ten]]) => [k, ten])), test: (v, x) => v.trang_thai === x }
        ],
        row: (v) => `<tr>
            <td><strong>${esc(v.ten)}</strong>${v.mo_ta ? `<br><span class="small muted">${esc(v.mo_ta)}</span>` : ''}</td>
            <td>${BO.date(v.bat_dau)} – ${BO.date(v.ket_thuc)}</td>
            <td>${BO.num(v.so_san_pham)} sản phẩm</td>
            <td>${nhan(v.trang_thai)}</td>
            <td class="cell-actions">
                ${v.trang_thai === 'ended' ? '' : BO.button('edit', 'Sửa', v.id)}
                ${v.trang_thai === 'draft' ? BO.button('run', 'Chạy', v.id, 'primary') : ''}
                ${v.trang_thai === 'active' ? BO.button('end', 'Kết thúc', v.id, 'danger') : ''}
            </td></tr>`
    });

    /** Ô chọn nhiều sản phẩm: checkbox theo id, giữ đúng thứ tự tick. */
    function chonSanPham(ds, daChon) {
        if (!ds.length) return '<p class="small muted">Chưa có sản phẩm đang bán.</p>';
        return `<div class="check-list">${ds.map((p) => `
            <label class="check-item">
                <input type="checkbox" name="san_pham" value="${p.id}" ${daChon.includes(p.id) ? 'checked' : ''}>
                <span>${esc(p.ten)}${p.tenDanhMuc ? ` <span class="small muted">· ${esc(p.tenDanhMuc)}</span>` : ''}</span>
            </label>`).join('')}</div>`;
    }

    async function form(cd) {
        const ds = await sanPham();
        const tao = !cd;
        const daChon = tao ? [] : (await BO.get(`/api/quan-tri/chien-dich/${cd.id}`)).san_pham.map((p) => p.id);
        const homNay = BO.today();

        const m = BO.modal(tao ? 'Tạo chiến dịch' : `Sửa chiến dịch ${cd.ten}`,
            `<form novalidate><div class="form-grid">
                ${BO.input('ten', 'Tên chiến dịch', { value: cd?.ten, attrs: 'required maxlength="200"' })}
                ${BO.input('banner', 'Đường dẫn banner', { value: cd?.banner ?? '', attrs: 'maxlength="500"',
                    hint: 'Tùy chọn, ví dụ /images/banner-he.jpg.' })}
                ${BO.input('bat_dau', 'Bắt đầu', { type: 'datetime-local', value: cd?.bat_dau ?? homNay + 'T00:00', attrs: 'required' })}
                ${BO.input('ket_thuc', 'Kết thúc', { type: 'datetime-local', value: cd?.ket_thuc, attrs: 'required' })}
                ${BO.field('mo_ta', 'Mô tả', `<textarea class="textarea" id="f-mo_ta" name="mo_ta" maxlength="1000" rows="2">${esc(cd?.mo_ta ?? '')}</textarea>`, '', 'full')}
                ${BO.field('san_pham', 'Sản phẩm trong chiến dịch', chonSanPham(ds, daChon), '', 'full')}
            </div></form>`,
            `<div class="modal-footer"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button>
             <button class="btn btn-primary" type="button" data-ok>${tao ? 'Tạo chiến dịch' : 'Lưu thay đổi'}</button></div>`);

        const f = $('form', m), button = $('[data-ok]', m);
        button.onclick = async () => {
            if (button.disabled) return;
            BO.clearErrors(m);
            if (!BO.validate(f)) return;
            const chon = $$('input[name="san_pham"]:checked', f).map((x) => Number(x.value));
            if (!chon.length) {
                BO.fieldError(f, 'san_pham', 'Chọn ít nhất một sản phẩm.');
                return;
            }
            const body = {
                ten: $('[name="ten"]', f).value.trim(),
                banner: $('[name="banner"]', f).value.trim() || null,
                mo_ta: $('[name="mo_ta"]', f).value.trim() || null,
                bat_dau: $('[name="bat_dau"]', f).value,
                ket_thuc: $('[name="ket_thuc"]', f).value,
                san_pham: chon
            };
            button.disabled = true;
            try {
                if (tao) await BO.send('/api/quan-tri/chien-dich', body);
                else await BO.send(`/api/quan-tri/chien-dich/${cd.id}`, body, 'PUT');
                m.classList.remove('open');
                toast(tao ? 'Đã tạo chiến dịch.' : 'Đã lưu chiến dịch.');
                table.reload();
            } catch (e) {
                BO.serverError(f, e, button.parentElement);
            }
            button.disabled = false;
        };
    }

    BO.actions.innerHTML = '<button class="btn btn-primary" type="button" data-new>+ Tạo chiến dịch</button>';
    BO.actions.onclick = (e) => { if (e.target.closest('[data-new]')) form(null); };

    BO.on(BO.app, {
        edit: (id) => form(table.find(id)),
        run: async (id) => {
            await BO.send(`/api/quan-tri/chien-dich/${id}/trang-thai`, { trang_thai: 'active' }, 'PATCH');
            toast('Chiến dịch đang chạy trong khoảng thời gian đã đặt.');
            table.reload();
        },
        end: (id) => {
            const v = table.find(id);
            BO.confirm('Kết thúc chiến dịch', `Kết thúc "${v.ten}" ngay? Banner và danh sách sản phẩm sẽ thôi hiện với khách.`, 'Kết thúc',
                async () => {
                    await BO.send(`/api/quan-tri/chien-dich/${id}/trang-thai`, { trang_thai: 'ended' }, 'PATCH');
                    table.reload();
                });
        }
    });
})();
