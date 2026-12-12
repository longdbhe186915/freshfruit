'use strict';
/*
 * Màn nhập hàng: ?moi=1 lập phiếu, ?id= chi tiết, không tham số là danh sách.
 * Lập phiếu: POST /phieu-mua -> chuyển sang chi tiết; kiểm chất lượng từng dòng: PATCH /phieu-mua/dong/{id}, kèm kg đạt thì server sinh lô.
 */
(() => {
    const base = '/staff/nhap-hang';
    const id = BO.params().get('id');

    function listPage() {
        BO.actions.innerHTML = `<a class="btn btn-primary" href="${base}?moi=1">Lập phiếu mua</a>`;
        BO.view(BO.app, () => BO.get('/api/quan-tri/nha-cung-cap'), (suppliers) => {
            BO.list(BO.app, {
                heads: ['Mã phiếu', 'Nhà cung cấp', 'Ngày nhập', 'Tổng tiền', 'Thao tác'],
                load: () => BO.get('/api/quan-tri/phieu-mua'),
                empty: 'Không có phiếu mua phù hợp.',
                filters: [
                    { name: 'ncc', html: BO.filter('ncc', 'Mọi nhà cung cấp', suppliers.map((s) => [s.id, s.ten])), test: (p, v) => String(p.ncc_id) === v },
                    { name: 'tu', html: '<input class="input cell-input" type="date" name="tu" aria-label="Từ ngày">', test: (p, v) => p.ngay.slice(0, 10) >= v },
                    { name: 'den', html: '<input class="input cell-input" type="date" name="den" aria-label="Đến ngày">', test: (p, v) => p.ngay.slice(0, 10) <= v }
                ],
                row: (p) => `<tr><td>${esc(p.ma)}</td><td>${esc(p.ten_ncc)}</td><td>${BO.date(p.ngay)}</td><td>${money(p.tong_tien)}</td>
                    <td class="cell-actions"><a class="btn btn-outline btn-sm" href="${base}?id=${esc(p.id)}">Chi tiết</a></td></tr>`
            });
        });
    }

    function createPage() {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="${base}">Về danh sách</a>`;
        BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/nha-cung-cap'), BO.get('/api/quan-tri/san-pham')]), ([suppliers, products]) => {
            BO.app.innerHTML = `<form class="stack" novalidate>
                <div class="card"><div class="card-body"><div class="form-grid">
                    ${BO.select('ncc_id', 'Nhà cung cấp', suppliers.filter((s) => s.hoat_dong).map((s) => [s.id, s.ten]), '', { attrs: 'required' })}</div></div></div>
                <div id="lines" class="stack"></div>
                <div><button class="btn btn-outline" type="button" data-add>Thêm dòng</button>
                     <button class="btn btn-primary" type="submit">Lưu phiếu mua</button></div></form>`;
            const form = $('form', BO.app), lines = $('#lines');
            let seq = 0;
            const add = () => {
                const n = seq++;
                lines.insertAdjacentHTML('beforeend', `<div class="card" data-line><div class="card-body"><div class="form-grid">
                    ${BO.select(`san_pham_id.${n}`, 'Sản phẩm', products.map((p) => [p.id, p.ten]), '', { attrs: 'required data-k="san_pham_id"' })}
                    ${BO.input(`khoi_luong_kg.${n}`, 'Khối lượng (kg)', { type: 'number', attrs: 'required min="0.001" step="any" data-k="khoi_luong_kg"' })}
                    ${BO.input(`don_gia.${n}`, 'Đơn giá (đ/kg)', { type: 'number', attrs: 'required min="1" step="1" data-k="don_gia"' })}
                    ${BO.input(`ngay_thu_hoach.${n}`, 'Ngày thu hoạch', { type: 'date', attrs: `required max="${BO.today()}" data-k="ngay_thu_hoach"` })}
                    ${BO.input(`han_dung.${n}`, 'Hạn dùng', { type: 'date', attrs: 'required data-k="han_dung"' })}
                    ${BO.input(`ma_lo_ncc.${n}`, 'Mã lô nhà cung cấp (nếu có)', { attrs: 'maxlength="50" data-k="ma_lo_ncc"' })}
                    </div><button class="btn btn-ghost btn-sm mt-16" type="button" data-remove>Bỏ dòng</button></div></div>`);
            };
            add();
            form.onclick = (e) => {
                if (e.target.closest('[data-add]')) add();
                const remove = e.target.closest('[data-remove]');
                if (remove && $$('[data-line]', lines).length > 1) remove.closest('[data-line]').remove();
                else if (remove) { BO.clearErrors(form); BO.showError(remove, 'Phiếu mua cần ít nhất một dòng.'); }
            };
            form.onsubmit = async (e) => {
                e.preventDefault();
                const save = $('[type="submit"]', form);
                if (save.disabled) return;
                BO.clearErrors(form);
                const rows = $$('[data-line]', lines);
                // Đặt lại khóa theo thứ tự dòng để lỗi server "dong[i].truong" rơi đúng ô.
                rows.forEach((row, i) => $$('[data-k]', row).forEach((el) => { el.closest('[data-field]').dataset.field = `dong[${i}].${el.dataset.k}`; }));
                let ok = BO.validate(form);
                const body = {
                    ncc_id: Number(form.elements.ncc_id.value),
                    dong: rows.map((row, i) => {
                        const v = Object.fromEntries($$('[data-k]', row).map((el) => [el.dataset.k, el.value.trim()]));
                        if (v.han_dung && v.ngay_thu_hoach && v.han_dung <= v.ngay_thu_hoach) {
                            BO.fieldError(form, `dong[${i}].han_dung`, 'Hạn dùng phải sau ngày thu hoạch.');
                            ok = false;
                        }
                        return { ...v, san_pham_id: Number(v.san_pham_id), khoi_luong_kg: Number(v.khoi_luong_kg), don_gia: Number(v.don_gia) };
                    })
                };
                if (!ok) return;
                save.disabled = true;
                try {
                    const created = await BO.send('/api/quan-tri/phieu-mua', body);
                    location.href = `${base}?id=${encodeURIComponent(created.id)}&vua_tao=1`;
                } catch (err) {
                    BO.serverError(form, err, save);
                    save.disabled = false;
                }
            };
        });
    }

    function detailPage() {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="${base}">Về danh sách</a>`;
        let slip;
        const load = () => BO.view(BO.app, () => BO.get(`/api/quan-tri/phieu-mua/${encodeURIComponent(id)}`), (p) => {
            slip = p;
            BO.app.innerHTML = `${BO.params().get('vua_tao') ? '<div class="callout">Đã lập phiếu. Hãy kiểm chất lượng từng dòng; lô được sinh khi dòng có hàng đạt.</div>' : ''}
                <div class="card"><div class="card-header"><h3>${esc(p.ma)}</h3><span class="muted">${esc(p.ten_ncc)}, ${BO.date(p.ngay)}</span></div>
                <div class="table-wrap"><table class="data-table"><thead><tr>
                    <th>Sản phẩm</th><th>Khối lượng</th><th>Đơn giá</th><th>Thu hoạch</th><th>Hạn dùng</th><th>Mã lô NCC</th><th>Lô sinh ra</th><th>QR</th><th>Kiểm chất lượng</th></tr></thead>
                <tbody>${p.dong.map((d) => `<tr><td>${esc(d.ten_san_pham)}</td><td>${BO.kg(d.khoi_luong_kg)}</td><td>${money(d.don_gia)}</td>
                    <td>${BO.date(d.ngay_thu_hoach)}</td><td>${BO.date(d.han_dung)}</td><td>${esc(d.ma_lo_ncc)}</td>
                    <td>${d.lo_id ? `<a href="/staff/lo?id=${esc(d.lo_id)}">${esc(d.ma_lo)}</a>` : '<span class="muted small">Chờ kiểm</span>'}</td>
                    <td>${d.qr_url ? `<img class="thumb-sm" src="${esc(d.qr_url)}" alt="QR của lô ${esc(d.ma_lo)}">` : '<span class="muted small">Chưa có</span>'}</td>
                    <td>${d.kg_dat == null ? BO.button('check', 'Kiểm', d.id)
                        : `Đạt ${BO.kg(d.kg_dat)}, không đạt ${BO.kg(d.kg_khong_dat)}${d.ly_do ? `<div class="muted small">${esc(d.ly_do)}</div>` : ''}`}</td></tr>`).join('')}
                </tbody></table></div></div>`;
        });
        BO.on(BO.app, {
            check: (lineId) => {
                const d = slip.dong.find((x) => String(x.id) === lineId);
                BO.form(`Kiểm chất lượng ${d.ten_san_pham}`,
                    `<p class="muted">Khối lượng nhập: ${BO.kg(d.khoi_luong_kg)}. Chỉ lô đạt mới được đóng gói.</p><div class="form-grid">
                     ${BO.input('kg_dat', 'Kg đạt', { type: 'number', attrs: `required min="0" max="${d.khoi_luong_kg}" step="any"` })}
                     ${BO.input('kg_khong_dat', 'Kg không đạt', { type: 'number', value: 0, attrs: `required min="0" max="${d.khoi_luong_kg}" step="any"` })}
                     ${BO.input('ly_do', 'Lý do không đạt', { attrs: 'maxlength="255"', cls: 'full' })}</div>`,
                    async (v) => {
                        const body = { kg_dat: Number(v.kg_dat), kg_khong_dat: Number(v.kg_khong_dat), ly_do: v.ly_do };
                        const reject = (field, message) => { throw Object.assign(new Error(message), { status: 422, data: { field } }); };
                        // Cộng theo gam để 0,1 + 0,2 không vượt 0,3 do số thực.
                        if (Math.round(body.kg_dat * 1000) + Math.round(body.kg_khong_dat * 1000) > Math.round(d.khoi_luong_kg * 1000))
                            reject('kg_khong_dat', 'Đạt cộng không đạt vượt khối lượng nhập.');
                        if (body.kg_khong_dat > 0 && !body.ly_do) reject('ly_do', 'Cần ghi lý do cho phần không đạt.');
                        await BO.send(`/api/quan-tri/phieu-mua/dong/${d.id}`, body, 'PATCH');
                        toast('Đã ghi kết quả kiểm.');
                        load();
                    });
            }
        });
        load();
    }

    if (id) detailPage();
    else if (BO.params().get('moi')) createPage();
    else listPage();
})();
