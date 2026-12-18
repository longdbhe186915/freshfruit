'use strict';
/*
 * Màn nhập hàng (chủ shop và nhân viên kho dùng chung): ?moi=1 lập phiếu, ?id= chi tiết, không tham số là danh sách.
 * Chủ shop quyết định: lập phiếu POST /phieu-mua (kèm link hợp đồng, hạn giao hàng) -> chuyển sang chi tiết; sửa link PUT /phieu-mua/{id}/chung-tu {url}.
 * Nhân viên kho thực hiện: mở link hợp đồng (chỉ xem), kiểm từng dòng PATCH /phieu-mua/dong/{id}, kèm kg đạt thì server sinh lô.
 * Link và ngày giao nằm trong GET /phieu-mua/{id} (hop_dong_url, han_giao); phiếu xong khi chua_kiem = 0 trong GET /phieu-mua.
 */
(() => {
    const base = BO.owner ? '/shop-owner/nhap-hang' : '/staff/nhap-hang';
    const lotBase = BO.owner ? '/shop-owner/lo' : '/staff/lo';
    const id = BO.params().get('id');
    const contractLink = (url) => url ? `<a href="${esc(url)}" target="_blank" rel="noopener noreferrer">Xem hợp đồng mua bán</a>` : '<span class="muted small">Chưa có link</span>';

    function listPage() {
        BO.actions.innerHTML = BO.owner ? `<a class="btn btn-primary" href="${base}?moi=1">Lập phiếu mua</a>` : '';
        BO.view(BO.app, () => BO.get('/api/quan-tri/nha-cung-cap'), (suppliers) => {
            BO.list(BO.app, {
                heads: ['Mã phiếu', 'Nhà cung cấp', 'Ngày nhập', 'Tổng tiền', 'Link hợp đồng mua hàng', 'Kiểm chất lượng', 'Thao tác'],
                load: () => BO.get('/api/quan-tri/phieu-mua'),
                empty: 'Không có phiếu mua phù hợp.',
                filters: [
                    { name: 'ncc', html: BO.filter('ncc', 'Mọi nhà cung cấp', suppliers.map((s) => [s.id, s.ten])), test: (p, v) => String(p.ncc_id) === v },
                    { name: 'tu', html: '<input class="input cell-input" type="date" name="tu" aria-label="Từ ngày">', test: (p, v) => p.ngay.slice(0, 10) >= v },
                    { name: 'den', html: '<input class="input cell-input" type="date" name="den" aria-label="Đến ngày">', test: (p, v) => p.ngay.slice(0, 10) <= v }
                ],
                row: (p) => `<tr><td>${esc(p.ma)}</td><td>${esc(p.ten_ncc)}</td><td>${BO.date(p.ngay)}</td><td>${money(p.tong_tien)}</td><td>${contractLink(p.hop_dong_url)}</td>
                    <td>${Number(p.chua_kiem) ? BO.badge(`Còn ${p.chua_kiem} dòng chưa kiểm`, 'warning') : BO.badge('Đã kiểm xong', 'success')}</td>
                    <td class="cell-actions"><a class="btn btn-outline btn-sm" href="${base}?id=${esc(p.id)}">Chi tiết</a></td></tr>`
            });
        });
    }

    function createPage() {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="${base}">Về danh sách</a>`;
        // Chọn nhà cung cấp trước: ô sản phẩm bên dưới chỉ liệt kê sản phẩm đã gắn với nhà cung cấp đó.
        // Sản phẩm lấy từ GET /nha-cung-cap/san-pham ({id, ten, ncc_ids}); chỉ hiện sản phẩm đã gắn với nhà cung cấp đang chọn.
        BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/nha-cung-cap'), BO.get('/api/quan-tri/nha-cung-cap/san-pham')]), ([suppliers, products]) => {
            const optionsOf = (supplierId) => [['', 'Chọn'], ...products.filter((p) => p.ncc_ids.includes(Number(supplierId))).map((p) => [p.id, p.ten])]
                .map(([v, l], i) => `<option value="${esc(v)}">${esc(i === 0 && supplierId === '' ? 'Chọn nhà cung cấp trước' : l)}</option>`).join('');
            BO.app.innerHTML = `<form class="stack" novalidate>
                <div class="card"><div class="card-body"><div class="form-grid">
                    ${BO.select('ncc_id', 'Nhà cung cấp', suppliers.filter((s) => s.hoat_dong && !(s.het_han && s.het_han < BO.today())).map((s) => [s.id, s.ten]), '', { attrs: 'required' })}
                    ${BO.input('han_giao', 'Hạn giao hàng', { type: 'date', attrs: `min="${BO.today()}"` })}
                    ${BO.input('hop_dong_url', 'Link hợp đồng mua bán (Drive)', { type: 'url', attrs: 'maxlength="500"', cls: 'full' })}</div></div></div>
                <div id="lines" class="stack"></div>
                <div><button class="btn btn-outline" type="button" data-add>Thêm dòng</button>
                     <button class="btn btn-primary" type="submit">Lưu phiếu mua</button></div></form>`;
            const form = $('form', BO.app), lines = $('#lines');
            let seq = 0;
            const tomorrow = new Date(Date.now() + 864e5).toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
            const addLine = () => {
                const n = seq++;
                lines.insertAdjacentHTML('beforeend', `<div class="card" data-line><div class="card-body"><div class="form-grid">
                    ${BO.select(`san_pham_id.${n}`, 'Sản phẩm', [], '', { attrs: 'required data-k="san_pham_id"' })}
                    ${BO.input(`khoi_luong_kg.${n}`, 'Khối lượng (kg)', { type: 'number', attrs: 'required min="0.001" step="any" data-k="khoi_luong_kg"' })}
                    ${BO.input(`don_gia.${n}`, 'Đơn giá (đ/kg)', { type: 'number', attrs: 'required min="1" step="1" data-k="don_gia"' })}
                    ${BO.input(`han_dung.${n}`, 'Hạn sử dụng', { type: 'date', attrs: `required min="${tomorrow}" data-k="han_dung"` })}
                    </div><button class="btn btn-outline btn-sm mt-16" type="button" data-remove>Bỏ dòng</button></div></div>`);
                sync();
            };
            // Phiếu cần ít nhất một dòng: chỉ hiện nút Bỏ dòng khi có từ hai dòng.
            const sync = () => $$('[data-remove]', lines).forEach((b) => { b.style.display = $$('[data-line]', lines).length < 2 ? 'none' : ''; });
            const fill = (sel) => { sel.innerHTML = optionsOf(form.elements.ncc_id.value); };
            const add = () => { addLine(); fill($$('[data-k="san_pham_id"]', lines).at(-1)); };
            add();
            // Đổi nhà cung cấp: dòng đã chọn sản phẩm của nhà cung cấp cũ bị xóa chọn, sau khi hỏi xác nhận.
            form.elements.ncc_id.addEventListener('change', (e) => {
                const picked = $$('[data-k="san_pham_id"]', lines).filter((x) => x.value);
                if (picked.length && !confirm('Đổi nhà cung cấp sẽ bỏ các sản phẩm đã chọn. Tiếp tục?')) {
                    e.target.value = e.target.dataset.prev || '';
                    return;
                }
                e.target.dataset.prev = e.target.value;
                $$('[data-k="san_pham_id"]', lines).forEach(fill);
            });
            // Thêm dòng / Bỏ dòng: chỉ chạy ở JS, không gọi BE.
            form.onclick = (e) => {
                if (e.target.closest('[data-add]')) add();
                const remove = e.target.closest('[data-remove]');
                if (remove) { remove.closest('[data-line]').remove(); sync(); }
            };
            // Lưu phiếu mua: POST …/phieu-mua -> PurchaseReceiptController.create
            //   -> PurchaseReceiptService.create. Gửi: ncc_id, han_giao, link, dong[]. Xong: sang chi tiết.
            // BE tự làm: sinh mã phiếu PM..., ngày lập = hôm nay; lô chưa sinh, chỉ sinh khi kiểm có kg đạt.
            form.onsubmit = async (e) => {
                e.preventDefault();
                const save = $('[type="submit"]', form);
                if (save.disabled) return;
                BO.clearErrors(form);
                const rows = $$('[data-line]', lines);
                // Đặt lại khóa theo thứ tự dòng để lỗi server "dong[i].truong" rơi đúng ô.
                rows.forEach((row, i) => $$('[data-k]', row).forEach((el) => { el.closest('[data-field]').dataset.field = `dong[${i}].${el.dataset.k}`; }));
                let ok = BO.validate(form);
                const deadline = form.elements.han_giao.value;
                if (deadline && deadline < BO.today()) { BO.fieldError(form, 'han_giao', 'Hạn giao hàng không được ở quá khứ.'); ok = false; }
                rows.forEach((row, i) => {
                    const expiry = $('[data-k="han_dung"]', row).value;
                    if (expiry && expiry <= BO.today()) { BO.fieldError(form, `dong[${i}].han_dung`, 'Hạn sử dụng phải sau hôm nay.'); ok = false; }
                    else if (expiry && deadline && deadline >= expiry) { BO.fieldError(form, `dong[${i}].han_dung`, 'Hạn sử dụng phải sau hạn giao hàng.'); ok = false; }
                });
                const body = {
                    ncc_id: Number(form.elements.ncc_id.value),
                    hop_dong_url: form.elements.hop_dong_url.value.trim() || null,
                    han_giao: form.elements.han_giao.value || null,
                    dong: rows.map((row) => {
                        const v = Object.fromEntries($$('[data-k]', row).map((el) => [el.dataset.k, el.value.trim()]));
                        return { ...v, san_pham_id: Number(v.san_pham_id), khoi_luong_kg: Number(v.khoi_luong_kg), don_gia: Number(v.don_gia) };
                    })
                };
                if (!ok) return;
                save.disabled = true;
                try {
                    const created = await BO.send('/api/quan-tri/phieu-mua', body);
                    location.href = `${base}?id=${encodeURIComponent(created.id)}&vua_tao=1`;
                } catch (err) {
                    BO.topError(form, err);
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
            BO.app.innerHTML = `${BO.params().get('vua_tao') ? '<div class="callout">Đã lập phiếu. Nhân viên kho sẽ đối chiếu hợp đồng và kiểm chất lượng từng dòng; lô được sinh khi dòng có hàng đạt.</div>' : ''}
                <div class="card"><div class="card-body"><h3>Hợp đồng mua bán</h3>
                    <p>${contractLink(p.hop_dong_url)}${p.han_giao ? `<span class="muted small"> · Hạn giao hàng ${BO.date(p.han_giao)}</span>` : ''}</p>
                    ${BO.owner ? `<form id="contractForm" class="mt-16" novalidate>
                        <div class="field" data-field="url"><label for="f-url">Link hợp đồng (Drive)</label>
                            <input id="f-url" name="url" class="input" type="url" maxlength="500" value="${esc(p.hop_dong_url || '')}"></div>
                        <button class="btn btn-outline" type="submit">Lưu link</button></form>` : ''}</div></div>
                <div class="card"><div class="card-header"><h3>${esc(p.ma)}</h3><span class="muted">${esc(p.ten_ncc)}, ${BO.date(p.ngay)}</span></div>
                <div class="table-wrap"><table class="data-table"><thead><tr>
                    <th>Sản phẩm</th><th>Khối lượng</th><th>Đơn giá</th><th>Ngày nhập</th><th>Hạn sử dụng (phiếu)</th><th>Hạn sử dụng thật</th><th>Lô sinh ra</th><th>QR</th><th>Kiểm chất lượng</th></tr></thead>
                <tbody>${p.dong.map((d) => `<tr><td>${esc(d.ten_san_pham)}</td><td>${BO.kg(d.khoi_luong_kg)}</td><td>${money(d.don_gia)}</td>
                    <td>${BO.date(d.ngay_thu_hoach)}</td><td>${BO.date(d.han_dung)}</td>
                    <td>${d.han_dung_lo ? `${BO.date(d.han_dung_lo)}${d.han_dung_lo < d.han_dung ? ` ${BO.badge('Sớm hơn phiếu', 'warning')}` : ''}` : '<span class="muted small">Chờ kiểm</span>'}</td>
                    <td>${d.lo_id ? `<a href="${lotBase}?id=${esc(d.lo_id)}">${esc(d.ma_lo)}</a>` : '<span class="muted small">Chờ kiểm</span>'}</td>
                    <td>${d.qr_url ? `<img class="thumb-sm" src="${esc(d.qr_url)}" alt="QR của lô ${esc(d.ma_lo)}">` : '<span class="muted small">Chưa có</span>'}</td>
                    <td>${d.kg_dat == null ? (BO.owner ? '<span class="muted small">Chờ nhân viên kiểm</span>' : BO.button('check', 'Kiểm', d.id))
                        : `Đạt ${BO.kg(d.kg_dat)}, không đạt ${BO.kg(d.kg_khong_dat)}${d.ly_do ? `<div class="muted small">${esc(d.ly_do)}</div>` : ''}`}</td></tr>`).join('')}
                </tbody></table></div></div>`;
            const contractForm = $('#contractForm', BO.app);
            // Lưu link: PUT …/phieu-mua/{id}/chung-tu -> PurchaseReceiptController.saveContractLink
            //   -> PurchaseReceiptService.saveContractLink. Gửi: url. Xong: toast, tải lại chi tiết phiếu.
            // BE tự làm: làm sạch link bằng DriveLink.clean (luật chi tiết chưa xác minh).
            if (contractForm) contractForm.onsubmit = async (e) => {
                e.preventDefault();
                const form = e.target, save = $('button', form);
                if (save.disabled) return;
                BO.clearErrors(form);
                save.disabled = true;
                try {
                    await BO.send(`/api/quan-tri/phieu-mua/${encodeURIComponent(id)}/chung-tu`, { url: form.elements.url.value.trim() }, 'PUT');
                    toast('Đã lưu link hợp đồng.');
                    load();
                } catch (err) {
                    BO.serverError(form, err, save);
                    save.disabled = false;
                }
            };
        });
        BO.on(BO.app, {
            // Kiểm (staff): chỉ chạy ở JS, không gọi BE (mở form kiểm; API gọi ở nút Lưu trong form).
            check: (lineId) => {
                const d = slip.dong.find((x) => String(x.id) === lineId);
                BO.form(`Kiểm chất lượng ${d.ten_san_pham}`,
                    `<p class="muted">Khối lượng nhập: ${BO.kg(d.khoi_luong_kg)}. Chỉ lô đạt mới bán được.</p><div class="form-grid">
                     ${BO.input('kg_dat', 'Kg đạt', { type: 'number', attrs: `required min="0" max="${d.khoi_luong_kg}" step="any"` })}
                     ${BO.input('kg_khong_dat', 'Kg không đạt', { type: 'number', value: 0, attrs: `required min="0" max="${d.khoi_luong_kg}" step="any"` })}
                     ${BO.input('han_dung', 'Hạn sử dụng thật (đọc trên hàng)', { type: 'date', value: d.han_dung, attrs: 'required', cls: 'full' })}
                     ${BO.input('ly_do', 'Lý do (phần không đạt, hoặc hạn thật sớm hơn phiếu)', { attrs: 'maxlength="255"', cls: 'full' })}</div>`,
                    // Lưu kết quả kiểm: PATCH …/phieu-mua/dong/{id} -> PurchaseReceiptController.check
                    // -> PurchaseReceiptService.check. Gửi: kg_dat, kg_khong_dat, ly_do, han_dung. Xong: tải
                    // BE tự làm: kiểm một lần mỗi dòng; kg_dat > 0 thì sinh lô; bất thường thì báo chủ shop.
                    async (v) => {
                        const body = { kg_dat: Number(v.kg_dat), kg_khong_dat: Number(v.kg_khong_dat), ly_do: v.ly_do, han_dung: v.han_dung };
                        const reject = (field, message) => { throw Object.assign(new Error(message), { status: 422, data: { field } }); };
                        // Cộng theo gam để 0,1 + 0,2 không vượt 0,3 do số thực.
                        if (Math.round(body.kg_dat * 1000) + Math.round(body.kg_khong_dat * 1000) > Math.round(d.khoi_luong_kg * 1000))
                            reject('kg_khong_dat', 'Đạt cộng không đạt vượt khối lượng nhập.');
                        if (body.kg_khong_dat > 0 && !body.ly_do) reject('ly_do', 'Cần ghi lý do cho phần không đạt.');
                        if (body.kg_dat > 0 && body.han_dung <= d.ngay_thu_hoach) reject('han_dung', 'Hạn sử dụng phải sau ngày nhập.');
                        if (body.kg_dat > 0 && body.han_dung < BO.today()) reject('han_dung', 'Hạn sử dụng đã quá hạn, không thể nhận là hàng đạt.');
                        if (body.kg_dat > 0 && body.han_dung < d.han_dung && !body.ly_do) reject('ly_do', 'Hạn sử dụng thật sớm hơn hạn trên phiếu, cần ghi lý do.');
                        await BO.send(`/api/quan-tri/phieu-mua/dong/${d.id}`, body, 'PATCH');
                        toast('Đã ghi kết quả kiểm.');
                        load();
                    });
            }
        });
        load();
    }

    if (id) detailPage();
    else if (BO.owner && BO.params().get('moi')) createPage();
    else listPage();
})();
