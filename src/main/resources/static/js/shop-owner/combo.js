'use strict';
/*
 * Màn Combo của chủ shop (templates/shop-owner/catalog/combo.html).
 * LUỒNG:
 *   danh sách   -> GET   /api/quan-tri/combo
 *   mở form sửa -> GET   /api/quan-tri/combo/{id}  (kèm thành phần)
 *   ô chọn      -> GET   /api/quan-tri/combo/bien-the (biến thể đang bán)
 *   lưu         -> POST  /api/quan-tri/combo | PUT /api/quan-tri/combo/{id}
 *   ngừng/mở    -> PATCH /api/quan-tri/combo/{id}/trang-thai {trang_thai}
 * Máy chủ chặn đổi thành phần của combo đã có đơn; JS chỉ hiện thông báo đó, không tự suy luận.
 */
const tinhTongThanhPhan = (items, rows) => rows.reduce((tong, row) => {
    const item = items.find((b) => String(b.id) === row.variantId);
    const quantity = Number(row.quantity);
    return tong + (item && Number.isInteger(quantity) && quantity > 0 ? Number(item.gia) * quantity : 0);
}, 0);

(() => {
    const NHAN = {
        draft: ['Nháp', 'info'],
        active: ['Đang bán', 'success'],
        inactive: ['Ngừng bán', 'danger']
    };
    let bienTheCache = null;

    const nhan = (tt) => BO.badge(...(NHAN[tt] || [tt, '']));

    async function bienThe() {
        if (!bienTheCache) bienTheCache = await BO.get('/api/quan-tri/combo/bien-the');
        return bienTheCache;
    }

    const table = BO.list(BO.app, {
        heads: ['Ảnh', 'Combo', 'Giá', 'Thành phần', 'Đã bán', 'Trạng thái', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/combo'),
        empty: 'Chưa có combo nào.',
        filters: [
            { name: 'q', html: BO.search('q', 'Tìm theo tên combo'), test: (v, x) =>
                    khopTuKhoa(v.ten, x) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái',
                    Object.entries(NHAN).map(([k, [ten]]) => [k, ten])), test: (v, x) => v.trang_thai === x }
        ],
        row: (v) => `<tr>
            <td>${v.anh ? `<img class="thumb-sm" src="${esc(v.anh)}" alt="${esc(v.ten)}">` : '<span class="muted small">Chưa có</span>'}</td>
            <td><strong>${esc(v.ten)}</strong>${v.mo_ta ? `<br><span class="small muted">${esc(v.mo_ta)}</span>` : ''}</td>
            <td>${money(v.gia)}</td>
            <td>${BO.num(v.so_thanh_phan)} loại</td>
            <td>${BO.num(v.da_ban)}</td>
            <td>${nhan(v.trang_thai)}</td>
            <td class="cell-actions">
                ${v.trang_thai === 'inactive' ? '' : BO.button('edit', 'Sửa', v.id)}
                ${v.trang_thai === 'active' ? BO.button('stop', 'Ngừng bán', v.id, 'danger') : ''}
                ${v.trang_thai === 'inactive' || v.trang_thai === 'draft' ? BO.button('open', 'Mở bán', v.id, 'primary') : ''}
            </td></tr>`
    });

    /* Một dòng thành phần trong form: chọn biến thể, số lượng, giá và nút xóa. */
    function dongThanhPhan(items, tp) {
        const item = items.find((b) => String(b.id) === String(tp?.variant_id ?? ''));
        return `<div class="combo-row field" data-combo-row>
            <select class="select" name="variant_id" required>
                ${BO.options(items.map((b) => [b.id, `${b.ten_san_pham} · ${b.sku} (${b.don_vi})`]), tp?.variant_id ?? '', 'Chọn biến thể')}
            </select>
            <input class="input" type="number" name="so_luong" min="1" step="1" value="${tp?.so_luong_trong_combo ?? 1}" aria-label="Số lượng" required>
            <div class="combo-row-price">
                <span class="small muted">Giá biến thể</span>
                <strong data-component-price>${item ? money(item.gia) : 'Chọn biến thể'}</strong>
            </div>
            <button class="btn btn-outline btn-sm" type="button" data-remove-row>Xóa</button>
        </div>`;
    }

    async function form(combo) {
        const items = await bienThe();
        const tao = !combo;
        const thanhPhan = tao ? [{ variant_id: '', so_luong_trong_combo: 1 }]
            : (await BO.get(`/api/quan-tri/combo/${combo.id}`)).thanh_phan;

        const m = BO.modal(tao ? 'Tạo combo' : `Sửa combo ${combo.ten}`,
            `<form novalidate><div class="form-grid">
                ${BO.input('ten', 'Tên combo', { value: combo?.ten, attrs: 'required maxlength="200"',
                    hint: tao ? '' : (combo.da_ban > 0 ? 'Combo đã có đơn: đổi thành phần phải tạo combo mới với tên khác.' : '') })}
                ${BO.input('gia', 'Giá combo (đ)', { type: 'number', value: combo?.gia, attrs: 'min="0" step="1000" required' })}
                ${BO.field('mo_ta', 'Mô tả', `<textarea class="textarea" id="f-mo_ta" name="mo_ta" maxlength="1000" rows="2">${esc(combo?.mo_ta ?? '')}</textarea>`, '', 'full')}
                ${BO.field('anh', 'Ảnh combo',
                    `${combo?.anh ? `<img class="thumb-lg" src="${esc(combo.anh)}" alt="${esc(combo.ten)}">` : ''}
                     <input class="input" id="f-anh" name="anh" type="file" accept="image/jpeg,image/png,image/webp">`,
                    combo?.anh ? 'Chọn ảnh mới để thay ảnh hiện tại.' : 'Ảnh JPG, PNG hoặc WEBP.', 'full')}
            </div>
            <div class="card-header mt-16"><h3>Thành phần</h3></div>
            <div id="rows">${thanhPhan.map((tp) => dongThanhPhan(items, tao ? null : tp)).join('')}</div>
            <div id="rowsError"></div>
            <div class="summary-list mt-16">
                <div class="summary-row total"><span>Tổng giá thành phần</span><strong data-combo-total>0 đ</strong></div>
            </div>
            <button class="btn btn-outline btn-sm" type="button" data-add-row>+ Thêm biến thể</button></form>`,
            `<div class="modal-footer"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button>
             <button class="btn btn-primary" type="button" data-ok>${tao ? 'Tạo combo' : 'Lưu thay đổi'}</button></div>`);

        const f = $('form', m), rows = $('#rows', m), button = $('[data-ok]', m);
        const dataRows = () => $$('[data-combo-row]', rows).map((row) => ({
            variantId: $('[name="variant_id"]', row).value,
            quantity: $('[name="so_luong"]', row).value
        }));
        const capNhatTong = () => {
            $$('[data-combo-row]', rows).forEach((row) => {
                const id = $('[name="variant_id"]', row).value;
                const item = items.find((b) => String(b.id) === id);
                $('[data-component-price]', row).textContent = item ? money(item.gia) : 'Chọn biến thể';
            });
            $('[data-combo-total]', m).textContent = money(tinhTongThanhPhan(items, dataRows()));
        };
        // Bỏ qua placeholder: chỉ lấy option thật để nhân bản cho dòng mới.
        m.addEventListener('click', (e) => {
            if (e.target.closest('[data-add-row]')) {
                rows.insertAdjacentHTML('beforeend', dongThanhPhan(items, null));
                capNhatTong();
            }
            const del = e.target.closest('[data-remove-row]');
            if (del) {
                if ($$('[data-combo-row]', rows).length === 1) return BO.showError(del, 'Combo phải có ít nhất một thành phần.');
                del.closest('[data-combo-row]').remove();
                capNhatTong();
            }
        });
        m.addEventListener('change', (e) => {
            if (e.target.matches('[name="variant_id"]')) capNhatTong();
        });
        m.addEventListener('input', (e) => {
            if (e.target.matches('[name="so_luong"]')) capNhatTong();
        });
        capNhatTong();

        button.onclick = async () => {
            if (button.disabled) return;
            BO.clearErrors(m);
            $('#rowsError', m).innerHTML = '';
            if (!BO.validate(f)) return;

            const map = new Map();
            let loi = '';
            $$('[data-combo-row]', rows).forEach((r) => {
                const id = $('[name="variant_id"]', r).value;
                const sl = Number($('[name="so_luong"]', r).value);
                if (!id) loi = 'Chọn biến thể cho mọi dòng thành phần.';
                else if (!Number.isInteger(sl) || sl < 1) loi = 'Số lượng mỗi thành phần phải là số nguyên từ 1.';
                else if (map.has(Number(id))) loi = 'Một biến thể chỉ được chọn một lần; hãy tăng số lượng.';
                else map.set(Number(id), sl);
            });
            if (loi) return BO.showError($('[data-add-row]', m), loi);

            const body = {
                ten: $('[name="ten"]', f).value.trim(),
                mo_ta: $('[name="mo_ta"]', f).value.trim() || null,
                gia: Number($('[name="gia"]', f).value),
                thanh_phan: Object.fromEntries(map)
            };
            button.disabled = true;
            try {
                let saved;
                if (tao) saved = await BO.send('/api/quan-tri/combo', body);
                else await BO.send(`/api/quan-tri/combo/${combo.id}`, body, 'PUT');
                const file = new FormData(f).get('anh');
                if (file && file.size > 0) {
                    const image = new FormData();
                    image.append('file', file);
                    try {
                        await BO.upload(`/api/quan-tri/combo/${tao ? saved.id : combo.id}/anh`, image);
                    } catch (e) {
                        throw Object.assign(new Error('Đã lưu combo nhưng tải ảnh thất bại. Mở Sửa để thử lại.'), { status: e.status, data: e.data });
                    }
                }
                m.classList.remove('open');
                toast(tao ? 'Đã tạo combo.' : 'Đã lưu combo.');
                table.reload();
            } catch (e) {
                if (e.data?.field === 'thanh_phan') BO.showError($('#rowsError', m), e.message);
                else BO.serverError(f, e, button.parentElement);
            }
            button.disabled = false;
        };
    }

    BO.actions.innerHTML = '<button class="btn btn-primary" type="button" data-new>+ Tạo combo</button>';
    BO.actions.onclick = (e) => { if (e.target.closest('[data-new]')) form(null); };

    BO.on(BO.app, {
        edit: (id) => form(table.find(id)),
        open: async (id) => {
            await BO.send(`/api/quan-tri/combo/${id}/trang-thai`, { trang_thai: 'active' }, 'PATCH');
            toast('Đã mở bán combo.');
            table.reload();
        },
        stop: (id) => {
            const v = table.find(id);
            BO.confirm('Ngừng bán combo', `Ngừng bán "${v.ten}"? Combo biến mất khỏi web; muốn đổi thành phần thì tạo combo mới sau khi ngừng.`, 'Ngừng bán',
                async () => {
                    await BO.send(`/api/quan-tri/combo/${id}/trang-thai`, { trang_thai: 'inactive' }, 'PATCH');
                    table.reload();
                });
        }
    });
})();
