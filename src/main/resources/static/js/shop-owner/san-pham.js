'use strict';
/*
 * Màn sản phẩm: tải danh mục, loại cây, mùa -> GET /api/quan-tri/san-pham -> bảng.
 * Thêm / sửa: POST hoặc PUT; bật tắt bán: PATCH trang-thai.
 * Ảnh nằm trong form thêm / sửa: chọn file rồi lưu thì POST san-pham/{id}/anh từng file;
 * khi sửa, ảnh đã có đặt đại diện (PATCH) hoặc xóa (DELETE) ngay trong form.
 */
(() => {
    let categories = [], seasons = [], table;

    const missing = (p) => [!p.so_bien_the_dang_ban && 'biến thể đang bán'].filter(Boolean);

    function start() {
        const detailId = BO.params().get('xem');
        if (detailId) return detail(detailId);
        table = BO.list(BO.app, {
            heads: ['ID', 'Ảnh', 'Tên', 'Danh mục', 'Trạng thái', 'Thao tác'],
            load: () => BO.get('/api/quan-tri/san-pham'),
            empty: 'Không có sản phẩm phù hợp.',
            filters: [
                { name: 'q', html: BO.search('q', 'Tìm theo tên'), test: (p, v) => khopTuKhoa(p.ten, v) },
                { name: 'danh_muc', html: BO.filter('danh_muc', 'Mọi danh mục', categories.map((c) => [c.id, c.ten])), test: (p, v) => String(p.danh_muc_id) === v },
                { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', [['ban', 'Đang bán'], ['tat', 'Đã tắt bán']]), test: (p, v) => p.dang_ban === (v === 'ban') }
            ],
            row: (p) => `<tr><td class="muted">#${esc(p.id)}</td><td>${p.anh_dai_dien ? `<img class="thumb-sm" src="${esc(p.anh_dai_dien)}" alt="${esc(p.ten)}">` : '<span class="muted small">Chưa có</span>'}</td>
                <td>${esc(p.ten)}</td><td>${esc(p.ten_danh_muc)}</td>
                <td>${p.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Đã tắt bán', 'warning')}</td>
                <td class="cell-actions"><a class="btn btn-outline btn-sm" href="?xem=${esc(p.id)}">Chi tiết</a>${BO.button('edit', 'Sửa', p.id)}
                    ${BO.button('toggle', p.dang_ban ? 'Tắt bán' : 'Bật bán', p.id)}${BO.button('remove', 'Xóa', p.id, 'danger')}</td></tr>`
        });
        // Thêm sản phẩm: chỉ chạy ở JS, không gọi BE (mở form; API gọi ở nút Lưu).
        BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm sản phẩm</button>';
        BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
        BO.on(BO.app, {
            // Sửa: GET …/san-pham/{id} -> ProductController.get
            //   -> ProductService.get. Gửi: không có body. Xong: mở form có sẵn dữ liệu.
            edit: async (id) => edit(await BO.get(`/api/quan-tri/san-pham/${id}`)),
            // Xóa: DELETE …/san-pham/{id} -> ProductController.delete
            //   -> ProductService.delete. Gửi: không có body (có hộp xác nhận). Xong: toast, tải lại bảng.
            // BE tự làm: chỉ xóa khi chưa có biến thể; không xóa file ảnh trong uploads/.
            remove: (id) => BO.confirm('Xóa sản phẩm', `Xóa sản phẩm "${table.find(id).ten}"? Chỉ xóa được khi chưa có biến thể. Không hoàn tác được.`, 'Xóa', async () => {
                await BO.send(`/api/quan-tri/san-pham/${id}`, undefined, 'DELETE');
                toast('Đã xóa sản phẩm.');
                table.reload();
            }),
            // Bật bán / Tắt bán: PATCH …/san-pham/{id}/trang-thai -> ProductController.setSelling
            //   -> ProductService.setSelling. Gửi: dang_ban. Xong: toast, tải lại bảng.
            // BE tự làm: bật bán cần ít nhất một biến thể đang bán; sản phẩm nháp mà tắt bán thì giữ nháp.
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
        const f = BO.form(p ? 'Sửa sản phẩm' : 'Thêm sản phẩm',
            `<div class="form-grid">
             ${BO.input('ten', 'Tên sản phẩm', { value: p?.ten, attrs: 'required maxlength="150"', cls: 'full' })}
             ${BO.select('danh_muc_id', 'Danh mục', categories.filter((c) => c.hien_thi || c.id === p?.danh_muc_id).map((c) => [c.id, c.ten]), p?.danh_muc_id, { attrs: 'required' })}
             ${BO.field('mo_ta', 'Mô tả', `<textarea class="textarea" id="f-mo_ta" name="mo_ta">${esc(p?.mo_ta)}</textarea>`, '', 'full')}
             <fieldset class="field full" data-field="mua"><legend>Mùa</legend><div class="check-row">${checks}</div></fieldset>
             ${BO.field('anh', 'Ảnh sản phẩm',
                 `${p?.anh_dai_dien ? `<img class="thumb-lg" src="${esc(p.anh_dai_dien)}" alt="${esc(p.ten)}">` : ''}
                  <input class="input" id="f-anh" name="anh" type="file" accept="image/*">`,
                 p?.anh_dai_dien ? 'Chọn ảnh mới để thay ảnh hiện tại.' : 'Mỗi sản phẩm một ảnh.', 'full')}</div>`,
            // Lưu: POST …/san-pham | PUT …/san-pham/{id} -> ProductController.create | update
            //   -> ProductService.save. Gửi: ten, mo_ta, danh_muc_id, mua[] (+ POST …/anh). Xong: tải lại.
            // BE tự làm: mới là nháp, tự gán loại cây; ảnh mới thay ảnh cũ; Nhà vườn tạo giống.
            async (v, form) => {
                const body = { ten: v.ten, mo_ta: v.mo_ta, danh_muc_id: Number(v.danh_muc_id), mua: new FormData(form).getAll('mua') };
                const same = table.all().some((x) => x.id !== p?.id && x.ten.trim().toLowerCase() === v.ten.toLowerCase());
                if (same) throw Object.assign(new Error('Đã có sản phẩm cùng tên.'), { status: 409, data: { field: 'ten' } });
                const saved = await BO.send(p ? `/api/quan-tri/san-pham/${p.id}` : '/api/quan-tri/san-pham', body, p ? 'PUT' : 'POST');
                // Sản phẩm phải có id mới tải ảnh được. Ảnh lỗi không hoàn tác việc lưu: báo rõ và để người dùng sửa lại.
                const file = new FormData(form).get('anh');
                let failed = false;
                if (file && file.size > 0) {
                    const data = new FormData();
                    data.append('file', file);
                    try { await BO.upload(`/api/quan-tri/san-pham/${p ? p.id : saved.id}/anh`, data); } catch (err) { failed = true; }
                }
                toast(failed ? 'Đã lưu sản phẩm nhưng ảnh tải lên lỗi. Mở Sửa để thử lại.' : 'Đã lưu sản phẩm.', failed ? 'error' : 'success');
                table.reload();
            });
        BO.liveCheck(f, ['ten'], (v) => {
            const ten = v.ten.trim().toLowerCase();
            return ten && table.all().some((x) => x.id !== p?.id && x.ten.trim().toLowerCase() === ten) ? { field: 'ten', message: 'Đã có sản phẩm cùng tên.' } : null;
        });
    }

    // Màn chi tiết ?xem=<id>: gom thông tin sản phẩm, ảnh, biến thể, tồn theo lô và lịch sử giá từ các API có sẵn.
    async function detail(id) {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="?">Về danh sách</a>
            <a class="btn btn-outline" href="/shop-owner/bien-the">Quản lý biến thể và giá</a>`;
        const load = async () => {
            const [p, variants, sales, allLots] = await Promise.all([
                BO.get(`/api/quan-tri/san-pham/${id}`),
                BO.get(`/api/quan-tri/bien-the?san_pham_id=${encodeURIComponent(id)}`),
                BO.get(`/api/quan-tri/san-pham/${encodeURIComponent(id)}/don-mua`),
                BO.get('/api/quan-tri/lo')
            ]);
            return { p, variants, sales, lots: allLots.filter((l) => String(l.product_id) === String(id)) };
        };
        const kv = (k, v) => `<div><dt class="muted small">${k}</dt><dd>${v}</dd></div>`;
        const table = (heads, rows, empty) => rows.length
            ? `<div class="table-wrap"><table class="data-table"><thead><tr>${heads.map((h) => `<th>${h}</th>`).join('')}</tr></thead>
               <tbody>${rows.join('')}</tbody></table></div>`
            : `<div class="empty-state">${empty}</div>`;
        BO.view(BO.app, load, ({ p, variants, sales, lots }) => {
                        const seasonNames = (p.mua || []).map((m) => seasons.find((s) => s.ma === m)?.ten || m).join(', ') || 'Chưa chọn';
            const missingNow = missing(p);
            BO.app.innerHTML = `<div class="stack">
              <div class="card"><div class="card-body detail-head">
                ${p.anh_dai_dien ? `<img class="thumb-lg" src="${esc(p.anh_dai_dien)}" alt="${esc(p.ten)}">` : '<div class="thumb-lg detail-noimg muted small">Chưa có ảnh</div>'}
                <div>
                  <h2>${esc(p.ten)} <span class="muted small">#${esc(p.id)}</span></h2>
                  <p>${p.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Đã tắt bán', 'warning')}
                     ${missingNow.length ? BO.badge('Thiếu ' + missingNow.join(' và '), 'danger') : ''}</p>
                  <dl class="detail-kv">
                    ${kv('Danh mục', esc(p.ten_danh_muc))}${kv('Mùa', esc(seasonNames))}
                    ${kv('Biến thể', `${variants.length} (đang bán ${p.so_bien_the_dang_ban})`)}
                  </dl>
                  <p class="mt-16">${esc(p.mo_ta) || '<span class="muted">Chưa có mô tả.</span>'}</p>
                </div></div></div>

              <div class="card"><div class="card-body"><h3>Biến thể (${variants.length})</h3></div>
                ${table(['ID', 'SKU', 'Biến thể', 'Giá bán', 'Còn bán được', 'Trạng thái', 'Đã phát sinh'],
                    variants.map((v) => `<tr><td class="muted">#${esc(v.id)}</td><td>${esc(v.sku)}</td><td>${BO.num(v.so_luong)} ${esc(v.don_vi)}</td>
                        <td>${v.gia == null ? '<span class="muted">Chưa đặt giá</span>' : money(v.gia)}</td>
                        <td>${BO.num(v.ton)}</td>
                        <td>${v.dang_ban ? BO.badge('Đang bán', 'success') : BO.badge('Ngừng', 'warning')}</td>
                        <td>${v.co_phat_sinh ? 'Có' : 'Chưa'}</td></tr>`), 'Sản phẩm chưa có biến thể.')}</div>

              <div class="card"><div class="card-body"><h3>Lô hàng của sản phẩm</h3>
                <p class="muted small">Gói được đóng tự động từ kg còn lại của lô khi khách đặt đơn. Các biến thể cùng dùng chung kg này.</p></div>
                ${table(['Mã lô', 'Hạn dùng', 'Nhập (kg)', 'Đã đóng gói (kg)', 'Còn lại (kg)', 'Giá nhập/kg', 'Trạng thái'],
                    lots.map((l) => `<tr><td>${esc(l.ma_lo)}</td><td>${BO.date(l.han_dung)}</td><td>${BO.num(l.kg_dat)}</td>
                        <td>${BO.num(l.kg_da_dong)}</td><td>${BO.num(l.kg_con)}</td>
                        <td>${l.gia_nhap_kg == null ? '<span class="muted">Chưa nhập</span>' : money(l.gia_nhap_kg)}</td>
                        <td>${l.bi_khoa ? BO.badge('Đã khóa', 'danger') : l.dat ? BO.badge('Đạt', 'success') : BO.badge('Chờ kiểm', 'warning')}</td></tr>`), 'Sản phẩm chưa có lô hàng nào.')}</div>

              <div class="card"><div class="card-body"><h3>Lịch sử đơn mua (${sales.length})</h3>
                <p class="muted small">Đơn khách đặt đã giao hoặc hoàn tất, mới nhất trước. Chưa tính hàng mua qua combo.</p></div>
                ${table(['Ngày đặt', 'Mã đơn', 'Khách hàng', 'SKU', 'Số lượng', 'Đơn giá', 'Thực trả', 'Trạng thái'],
                    sales.map((o) => `<tr><td>${BO.date(o.ngay_dat)}</td><td>${esc(o.ma_don)}</td><td>${esc(o.khach)}</td><td>${esc(o.sku)}</td>
                        <td>${BO.num(o.so_luong)}</td><td>${money(o.don_gia)}</td><td>${money(o.thuc_tra)}</td>
                        <td>${o.trang_thai === 'completed' ? BO.badge('Hoàn tất', 'success') : BO.badge('Đã giao', 'info')}</td></tr>`),
                    'Chưa có đơn mua thành công nào.')}</div>
            </div>`;
        });
    }


    BO.view(BO.app, () => Promise.all([BO.get('/api/quan-tri/danh-muc'), BO.get('/api/mua')]),
        (data) => { [categories, seasons] = data; start(); });
})();
