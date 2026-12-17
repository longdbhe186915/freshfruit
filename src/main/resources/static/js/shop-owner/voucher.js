'use strict';
/*
 * Màn Voucher của chủ shop (templates/shop-owner/voucher/voucher.html).
 * LUỒNG:
 *   tải trang      -> GET /api/quan-tri/voucher (một lần, lọc và tìm ngay trên trình duyệt)
 *   tạo / sửa      -> POST /api/quan-tri/voucher, PATCH /api/quan-tri/voucher/{id}
 *   bật / dừng / kết thúc -> PATCH /api/quan-tri/voucher/{id}/trang-thai {trang_thai}
 *   thống kê       -> GET  /api/quan-tri/voucher/{id}/thong-ke
 *   bồi thường     -> GET  /api/quan-tri/voucher/khach, POST /api/quan-tri/voucher/boi-thuong
 * Trạng thái hiển thị do server tính theo thời gian; JS chỉ đổi nhãn, không tự đoán.
 */
(() => {
    const NHAN = {
        scheduled: ['Sắp diễn ra', 'info'],
        active: ['Đang hoạt động', 'success'],
        paused: ['Tạm dừng', 'warning'],
        ended: ['Đã kết thúc', 'danger']
    };
    const LOAI = { percent: 'Giảm theo %', fixed: 'Giảm số tiền' };
    const HANG = {
        member: 'Thành viên',
        silver: 'Bạc',
        gold: 'Vàng',
        diamond: 'Kim cương'
    };

    const nhan = (tt) => BO.badge(...(NHAN[tt] || [tt, '']));
    const nhanHang = (v) => {
        if (v.voucher_boi_thuong) return BO.badge('Bồi thường', 'warning');
        const tiers = v.hang_duoc_dung || [];
        return !tiers.length || tiers.length === Object.keys(HANG).length
            ? BO.badge('Mọi hạng', 'success')
            : BO.badge(tiers.map((tier) => HANG[tier]).join(', '), 'info');
    };
    const giam = (v) => v.loai === 'percent'
        ? `${Number(v.gia_tri)}%${v.tran_giam ? ` · tối đa ${money(v.tran_giam)}` : ''}`
        : money(v.gia_tri);
    // Ô datetime-local cần yyyy-MM-ddTHH:mm; server trả LocalDateTime nên chỉ cần cắt 16 ký tự.
    const forInput = (s) => String(s ?? '').slice(0, 16);
    const today = () => BO.today();

    const table = BO.list(BO.app, {
        heads: ['Mã', 'Tên chương trình', 'Giảm', 'Đơn tối thiểu', 'Đã dùng / tổng', 'Hạn dùng', 'Trạng thái', 'Thao tác'],
        load: () => BO.get('/api/quan-tri/voucher'),
        empty: 'Chưa có voucher nào. Bấm "Tạo voucher" để bắt đầu.',
        filters: [
            { name: 'q', html: BO.search('q', 'Tìm theo mã hoặc tên'), test: (v, x) =>
                    khopTuKhoa(`${v.ma} ${v.ten}`, x) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái',
                    Object.entries(NHAN).map(([k, [ten]]) => [k, ten])), test: (v, x) => v.trang_thai === x }
        ],
        row: (v) => `<tr>
            <td><strong>${esc(v.ma)}</strong>${v.voucher_rieng ? ' ' + BO.badge('Riêng', 'info') : ''}</td>
            <td>${esc(v.ten)}<br>${nhanHang(v)}${v.nguoi_nhan ? `<br><span class="small muted">cho ${esc(v.nguoi_nhan)}</span>` : ''}${v.ly_do_boi_thuong ? `<br><span class="small muted">Lý do: ${esc(v.ly_do_boi_thuong)}</span>` : ''}</td>
            <td>${giam(v)}</td>
            <td>${v.don_toi_thieu ? money(v.don_toi_thieu) : '—'}</td>
            <td>${BO.num(v.da_dung)} / ${BO.num(v.so_luong)}<br><span class="small muted">tối đa ${BO.num(v.so_lan_toi_da_moi_khach)} lượt/khách</span></td>
            <td>${BO.date(v.ket_thuc)}</td>
            <td>${nhan(v.trang_thai)}</td>
            <td class="cell-actions">
                ${BO.button('stats', 'Thống kê', v.id)}
                ${v.trang_thai === 'ended' ? '' : BO.button('edit', 'Sửa', v.id)}
                ${v.trang_thai === 'active' || v.trang_thai === 'scheduled' ? BO.button('pause', 'Tạm dừng', v.id) : ''}
                ${v.trang_thai === 'paused' ? BO.button('enable', 'Bật lại', v.id) : ''}
                ${v.trang_thai === 'ended' ? '' : BO.button('end', 'Kết thúc', v.id, 'danger')}
            </td></tr>`
    });

    /* ---------------- Tạo / sửa ---------------- */
    // Dòng "= 500.000 đ" dưới ô tiền cho dễ đọc; ô Giá trị giảm chỉ hiện khi loại giảm là số tiền.
    function hienTien(f) {
        const laTien = $('[name="loai"]', f)?.value === 'fixed';
        ['gia_tri', 'tran_giam', 'don_toi_thieu'].forEach((ten) => {
            const o = $(`[name="${ten}"]`, f);
            if (!o) return;
            let dong = $('[data-tien]', o.parentElement);
            if (!dong) { dong = document.createElement('small'); dong.dataset.tien = ''; o.after(dong); }
            dong.hidden = !(Number(o.value) > 0 && (ten !== 'gia_tri' || laTien));
            dong.textContent = dong.hidden ? '' : `= ${money(Number(o.value))}`;
        });
    }
    const theoDoiTien = (f) => {
        hienTien(f);
        f.addEventListener('input', () => hienTien(f));
        f.addEventListener('change', () => hienTien(f));
    };

    function form(v) {
        const tao = !v;
        const hangDuocDung = v?.voucher_boi_thuong
            ? `<div class="field full"><label>Hạng được dùng</label><p class="muted">Voucher bồi thường không giới hạn theo hạng.</p></div>`
            : `<fieldset class="field full" data-field="hang_duoc_dung"><legend>Hạng được dùng</legend>
                <div class="check-row">${Object.entries(HANG).map(([ma, ten]) =>
                    `<label><input type="checkbox" name="hang_duoc_dung" value="${ma}" ${v?.hang_duoc_dung?.includes(ma) ? 'checked' : ''}> ${ten}</label>`
                ).join('')}</div>
                <small>Không chọn hoặc chọn đủ các hạng nghĩa là mọi khách hàng đều được dùng.</small>
              </fieldset>`;
        const f = BO.form(tao ? 'Tạo voucher' : `Sửa voucher ${v.ma}`,
            `<div class="form-grid">
             ${tao ? BO.input('ma', 'Mã voucher', { value: '', attrs: 'required maxlength="50" class="input uppercase"' })
                   : BO.field('ma', 'Mã voucher', `<input class="input" id="f-ma" name="ma" value="${esc(v.ma)}" readonly>`)}
             ${BO.input('ten', 'Tên chương trình', { value: v?.ten, attrs: 'required maxlength="200"' })}
             ${BO.select('loai', 'Loại giảm', Object.entries(LOAI), v?.loai ?? 'percent',
                        { attrs: tao ? 'required' : 'disabled', hint: tao ? '' : 'Không đổi được loại giảm sau khi tạo.' })}             ${BO.input('gia_tri', tao ? 'Giá trị giảm (%, hoặc đ)' : 'Giá trị giảm', { type: 'number', value: v?.gia_tri,
                        attrs: tao ? 'min="1" step="1" required' : 'readonly',
                        hint: tao ? '' : 'Không đổi được giá trị sau khi tạo; hãy tạo voucher mới.' })}
             ${BO.input('tran_giam', 'Trần giảm (đ)', { type: 'number', value: v?.tran_giam, attrs: 'min="0" step="1000"' })}
             ${BO.input('don_toi_thieu', 'Đơn tối thiểu (đ)', { type: 'number', value: v?.don_toi_thieu ?? 0,
                        attrs: 'min="0" step="1000"' })}
             ${tao ? BO.input('so_luong', 'Số lượng phát hành', { type: 'number', value: 1, attrs: 'min="1" step="1" required',
                        hint: 'Voucher riêng cho một khách luôn có số lượng 1.' })
                   : BO.input('so_luong', 'Số lượng phát hành', { type: 'number', value: v.so_luong,
                        attrs: v.voucher_rieng ? 'readonly' : `min="${v.da_dung}" step="1"`,
                        hint: v.voucher_rieng ? 'Voucher riêng luôn có số lượng 1.'
                            : `Đã dùng ${BO.num(v.da_dung)} lượt, không đặt thấp hơn.` })}
             ${BO.input('so_lan_toi_da_moi_khach', 'Lượt dùng tối đa mỗi khách', { type: 'number',
                        value: v?.so_lan_toi_da_moi_khach ?? 1, attrs: 'min="1" max="1000000" step="1" required' })}
             ${tao ? BO.input('bat_dau', 'Bắt đầu', { type: 'datetime-local', value: today() + 'T00:00', attrs: 'required' })
                   : BO.field('bat_dau', 'Bắt đầu', `<input class="input" id="f-bat_dau" value="${esc(forInput(v.bat_dau))}" readonly>`)}
             ${BO.input('ket_thuc', 'Kết thúc', { type: 'datetime-local', value: forInput(v?.ket_thuc), attrs: 'required' })}
             ${hangDuocDung}
            </div>`,
            async (values, modalForm) => {
                const hang = [...modalForm.querySelectorAll('input[name="hang_duoc_dung"]:checked')]
                    .map((input) => input.value);
                const body = {
                    ten: values.ten,
                    so_luong: Number(values.so_luong),
                    don_toi_thieu: values.don_toi_thieu === '' ? null : Number(values.don_toi_thieu),
                    tran_giam: values.tran_giam === '' ? null : Number(values.tran_giam),
                    so_lan_toi_da_moi_khach: Number(values.so_lan_toi_da_moi_khach),
                    ket_thuc: values.ket_thuc
                };
                if (tao) {
                    await BO.send('/api/quan-tri/voucher', {
                        ...body,
                        hang_duoc_dung: hang,
                        ma: values.ma.trim().toUpperCase(),
                        loai: values.loai,
                        gia_tri: Number(values.gia_tri),
                        bat_dau: values.bat_dau
                    });
                } else {
                    await BO.send(`/api/quan-tri/voucher/${v.id}`, {
                        ...body,
                        ...(v.voucher_boi_thuong ? {} : { hang_duoc_dung: hang })
                    }, 'PATCH');
                }
                toast(tao ? 'Đã tạo voucher.' : 'Đã lưu thay đổi.');
                table.reload();
            }, { ok: tao ? 'Tạo voucher' : 'Lưu thay đổi' });
        theoDoiTien(f);
    }

    /* ---------------- Thống kê ---------------- */
    async function thongKe(id) {
        const v = table.find(id);
        let s;
        try {
            s = await BO.get(`/api/quan-tri/voucher/${id}/thong-ke`);
        } catch (e) {
            return toast(e.message, 'error');
        }
        BO.modal(`Hiệu quả voucher ${v.ma}`, `
            <div class="stat-grid">
                <div class="card stat-card"><div><div class="value">${BO.num(s.da_luu)}</div><div class="label">Lượt khách đã lưu</div></div></div>
                <div class="card stat-card"><div><div class="value">${BO.num(s.da_dung)}</div><div class="label">Lượt đã sử dụng</div></div></div>
                <div class="card stat-card"><div><div class="value">${BO.num(s.con_lai)}</div><div class="label">Lượt còn lại</div></div></div>
                <div class="card stat-card"><div><div class="value">${money(s.tong_giam)}</div><div class="label">Tổng giá trị đã giảm</div></div></div>
            </div>
            <p class="small muted mt-16">Đã dùng đếm từ đơn còn hiệu lực có ghi mã này (không tính đơn đã hủy, bị từ chối, giao thất bại); tổng giảm tính trên các đơn đó.</p>
            <div class="modal-footer"><button class="btn btn-outline" type="button" data-modal-close>Đóng</button></div>`);
    }

    /* ---------------- Cấp voucher bồi thường ---------------- */
    async function boiThuong() {
        const m = BO.modal('Cấp voucher bồi thường',
            `<form novalidate><div class="form-grid">
                ${BO.field('nguoi_nhan_id', 'Khách nhận',
                    `<select class="select" id="f-nguoi_nhan_id" name="nguoi_nhan_id" required><option value="">Đang tải khách...</option></select>`,
                    'Voucher luôn có số lượng 1 và vào thẳng kho voucher của khách.')}
                ${BO.input('ma', 'Mã voucher', { attrs: 'required maxlength="50"' })}
                ${BO.input('ten', 'Tên chương trình', { value: 'Voucher bồi thường', attrs: 'required maxlength="200"' })}
                ${BO.select('loai', 'Loại giảm', Object.entries(LOAI), 'fixed', { attrs: 'required' })}
                ${BO.input('gia_tri', 'Giá trị giảm (đ hoặc %)', { type: 'number', value: 30000, attrs: 'min="1" step="1000" required' })}
                ${BO.input('tran_giam', 'Trần giảm (đ)', { type: 'number', attrs: 'min="0" step="1000"', })}
                ${BO.input('don_toi_thieu', 'Đơn tối thiểu (đ)', { type: 'number', value: 0, attrs: 'min="0" step="1000"' })}
                ${BO.input('ket_thuc', 'Hạn dùng', { type: 'datetime-local', attrs: 'required' })}
                ${BO.field('ly_do', 'Lý do', `<input class="input" id="f-ly_do" name="ly_do" maxlength="300" placeholder="Bồi thường khiếu nại đơn DH0012">`, '', 'full')}
            </div></form>`,
            `<div class="modal-footer"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button>
             <button class="btn btn-primary" type="button" data-ok>Cấp voucher</button></div>`);

        const form = $('form', m), select = $('#f-nguoi_nhan_id', m), ok = $('[data-ok]', m);
        theoDoiTien(form);
        try {
            const guests = await BO.get('/api/quan-tri/voucher/khach');
            select.innerHTML = BO.options(guests.map((g) => [g.id, `${g.full_name} · ${g.phone || g.email}`]), '', 'Chọn khách');
        } catch (e) {
            select.innerHTML = '<option value="">Không tải được danh sách khách</option>';
            BO.showError(select, e.message);
        }
        ok.onclick = async () => {
            if (ok.disabled) return;
            BO.clearErrors(m);
            if (!BO.validate(form)) return;
            const v = Object.fromEntries([...new FormData(form)].map(([k, x]) => [k, String(x).trim()]));
            ok.disabled = true;
            try {
                await BO.send('/api/quan-tri/voucher/boi-thuong', {
                    nguoi_nhan_id: Number(v.nguoi_nhan_id), ma: v.ma.toUpperCase(), ten: v.ten, loai: v.loai,
                    gia_tri: Number(v.gia_tri),
                    tran_giam: v.tran_giam === '' ? null : Number(v.tran_giam),
                    don_toi_thieu: v.don_toi_thieu === '' ? null : Number(v.don_toi_thieu),
                    ket_thuc: v.ket_thuc, ly_do: v.ly_do || null
                });
                m.classList.remove('open');
                toast('Đã cấp voucher vào kho của khách.');
                table.reload();
            } catch (e) {
                BO.serverError(form, e, ok.parentElement);
            }
            ok.disabled = false;
        };
    }

    /* ---------------- Nút trên đầu trang + hành động trong bảng ---------------- */
    BO.actions.innerHTML = `<button class="btn btn-outline" type="button" data-new-compensation>Cấp voucher bồi thường</button>
        <button class="btn btn-primary" type="button" data-new-voucher>+ Tạo voucher</button>`;
    BO.actions.onclick = (e) => {
        if (e.target.closest('[data-new-voucher]')) form();
        if (e.target.closest('[data-new-compensation]')) boiThuong();
    };

    BO.on(BO.app, {
        edit: (id) => form(table.find(id)),
        stats: (id) => thongKe(id),
        enable: async (id) => {
            await BO.send(`/api/quan-tri/voucher/${id}/trang-thai`, { trang_thai: 'active' }, 'PATCH');
            toast('Đã bật voucher.');
            table.reload();
        },
        pause: async (id) => {
            await BO.send(`/api/quan-tri/voucher/${id}/trang-thai`, { trang_thai: 'paused' }, 'PATCH');
            toast('Đã tạm dừng voucher. Khách không dùng được mã này nữa.');
            table.reload();
        },
        end: (id) => {
            const v = table.find(id);
            BO.confirm('Kết thúc voucher', `Kết thúc sớm ${v.ma}? Khách sẽ không dùng được mã này nữa, đơn đã đặt không bị ảnh hưởng.`, 'Kết thúc',
                async () => {
                    await BO.send(`/api/quan-tri/voucher/${id}/trang-thai`, { trang_thai: 'ended' }, 'PATCH');
                    table.reload();
                });
        }
    });
})();
