'use strict';
/*
 * Màn nhà cung cấp: GET /api/quan-tri/nha-cung-cap và GET /nha-cung-cap/san-pham -> bảng có tìm, lọc theo trạng thái và theo sản phẩm (lọc ở trình duyệt).

 * Nút Sản phẩm: GET /nha-cung-cap/san-pham -> hộp chọn sản phẩm; Lưu: PUT /nha-cung-cap/{id}/san-pham {san_pham_ids} -> tải lại bảng.
 * Thêm / sửa / ngừng hợp tác: POST hoặc PATCH -> tải lại bảng. Nút Lịch sử mua: GET /nha-cung-cap/{id}/phieu-mua -> hộp thoại.
 */
(async () => {
    // Danh sách sản phẩm cho bộ lọc; mỗi lần tải bảng gắn thêm san_pham_ids (sản phẩm nhà cung cấp đó cung cấp).
    const catalog = await BO.get('/api/quan-tri/nha-cung-cap/san-pham');
    const table = BO.list(BO.app, {
        heads: ['Tên', 'Số điện thoại', 'Địa chỉ', 'Số phiếu mua', 'Lần mua cuối', 'Hợp đồng', 'Trạng thái', 'Thao tác'],
        load: async () => {
            const [suppliers, assigned] = await Promise.all([BO.get('/api/quan-tri/nha-cung-cap'), BO.get('/api/quan-tri/nha-cung-cap/san-pham')]);
            return suppliers.map((s) => ({ ...s, san_pham_ids: assigned.filter((p) => p.ncc_ids.includes(s.id)).map((p) => p.id) }));
        },
        empty: 'Không có nhà cung cấp phù hợp.',
        filters: [
            { name: 'san_pham', html: BO.filter('san_pham', 'Mọi sản phẩm', catalog.map((p) => [p.id, p.ten])), test: (s, v) => s.san_pham_ids.includes(Number(v)) },
            { name: 'q', html: BO.search('q', 'Tìm theo tên, số điện thoại hoặc địa chỉ'), test: (s, v) => khopTuKhoa(`${s.ten} ${s.sdt} ${s.dia_chi}`, v) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', [['hop_tac', 'Đang hợp tác'], ['ngung', 'Đã ngừng']]), test: (s, v) => s.hoat_dong === (v === 'hop_tac') }
        ],
        row: (s) => `<tr><td>${esc(s.ten)}</td><td>${esc(s.sdt)}</td><td>${esc(s.dia_chi)}</td>
            <td>${BO.num(s.so_phieu)}</td><td>${s.lan_mua_cuoi ? BO.date(s.lan_mua_cuoi) : '<span class="muted">Chưa mua</span>'}</td>
            <td>${contract(s)}</td>
            <td>${s.hoat_dong ? BO.badge('Đang hợp tác', 'success') : BO.badge('Đã ngừng', 'warning')}</td>
            <td class="cell-actions">${BO.button('edit', 'Sửa', s.id)}${BO.button('products', 'Sản phẩm', s.id)}${BO.button('history', 'Lịch sử mua', s.id)}${s.hoat_dong ? BO.button('stop', 'Ngừng hợp tác', s.id, 'danger') : BO.button('resume', 'Hợp tác lại', s.id)}</td></tr>`
    });

    // Ô Hợp đồng: link Drive + hiệu lực; quá het_han thì gắn nhãn Hết hạn (so chuỗi yyyy-MM-dd).
    function contract(s) {
        if (!s.hop_dong_url) return '<span class="muted">Chưa có</span>';
        const range = s.ngay_ky || s.het_han ? `<div class="muted small">${s.ngay_ky ? BO.date(s.ngay_ky) : '...'} - ${s.het_han ? BO.date(s.het_han) : 'không thời hạn'}</div>` : '';
        const expired = s.het_han && s.het_han < BO.today() ? ` ${BO.badge('Hết hạn', 'warning')}` : '';
        return `<a href="${esc(s.hop_dong_url)}" target="_blank" rel="noopener noreferrer">Xem hợp đồng</a>${expired}${range}`;
    }

    function edit(s) {
        const f = BO.form(s ? 'Sửa nhà cung cấp' : 'Thêm nhà cung cấp',
            `<div class="form-grid">${BO.input('ten', 'Tên', { value: s?.ten, attrs: 'required maxlength="150"' })}
             ${BO.input('sdt', 'Số điện thoại', { type: 'tel', value: s?.sdt, attrs: 'required maxlength="11" pattern="0[0-9]{9,10}" title="Bắt đầu bằng 0, có 10 hoặc 11 chữ số"' })}
             ${BO.input('dia_chi', 'Địa chỉ', { value: s?.dia_chi, attrs: 'required maxlength="255"', cls: 'full' })}
             ${BO.input('hop_dong_url', 'Link hợp đồng (Drive)', { type: 'url', value: s?.hop_dong_url || '', attrs: 'maxlength="500" pattern="https://.+" title="Link phải bắt đầu bằng https://"', cls: 'full' })}
             ${BO.input('ngay_ky', 'Ngày ký', { type: 'date', value: s?.ngay_ky || '', attrs: s ? '' : 'required' })}
             ${BO.input('het_han', 'Hiệu lực đến', { type: 'date', value: s?.het_han || '', attrs: s ? '' : 'required' })}</div>`,
            // Lưu: POST …/nha-cung-cap | PATCH …/nha-cung-cap/{id} -> SupplierController.create | update
            //   -> SupplierService.create | update. Gửi: ten, sdt, dia_chi, hợp đồng (url, ngày). Xong: tải.
            // BE tự làm: nhà cung cấp mới mặc định đang hợp tác; link hợp đồng làm sạch qua DriveLink.
            async (v) => {
                if (table.all().some((x) => x.id !== s?.id && x.ten.trim().toLowerCase() === v.ten.trim().toLowerCase()))
                    throw Object.assign(new Error('Đã có nhà cung cấp cùng tên.'), { status: 409, data: { field: 'ten' } });
                if (table.all().some((x) => x.id !== s?.id && x.sdt === v.sdt))
                    throw Object.assign(new Error('Số điện thoại đã thuộc nhà cung cấp khác.'), { status: 409, data: { field: 'sdt' } });
                await BO.send(s ? `/api/quan-tri/nha-cung-cap/${s.id}` : '/api/quan-tri/nha-cung-cap', v, s ? 'PATCH' : 'POST');
                toast('Đã lưu nhà cung cấp.');
                table.reload();
            });
        BO.liveCheck(f, ['sdt'], (x) => x.sdt.trim() && table.all().some((o) => o.id !== s?.id && o.sdt === x.sdt.trim())
            ? { field: 'sdt', message: 'Số điện thoại đã thuộc nhà cung cấp khác.' } : null);
    }

    // Gắn sản phẩm: một sản phẩm có thể có nhiều nhà cung cấp, tích hoặc bỏ tích không ảnh hưởng nhà cung cấp khác.
    async function products(s) {
        const rows = await BO.get('/api/quan-tri/nha-cung-cap/san-pham');
        const line = (p) => `<label class="check-row"><input type="checkbox" name="sp" value="${p.id}" ${p.ncc_ids.includes(s.id) ? 'checked' : ''}> ${esc(p.ten)}</label>`;
        BO.form(`Sản phẩm của ${s.ten}`,
            rows.length ? `<div style="max-height:50vh;overflow:auto">${rows.map(line).join('')}</div>` : '<div class="empty-state">Chưa có sản phẩm.</div>',
            // Lưu (hộp Sản phẩm): PUT …/nha-cung-cap/{id}/san-pham -> SupplierController.setProducts
            //   -> SupplierService.setProducts. Gửi: san_pham_ids (cả danh sách tích). Xong: tải lại.
            // BE tự làm: thay cả tập sản phẩm (thêm mới, gỡ bỏ tích); nhà cung cấp ngừng thì không gắn thêm.
            async (v, f) => {
                const ids = [...f.querySelectorAll('input[name="sp"]:checked')].map((x) => Number(x.value));
                await BO.send(`/api/quan-tri/nha-cung-cap/${s.id}/san-pham`, { san_pham_ids: ids }, 'PUT');
                toast('Đã lưu sản phẩm của nhà cung cấp.');
                table.reload();
            });
    }

    function history(s) {
        const m = BO.modal(`Lịch sử mua của ${s.ten}`, '<div></div>');
        const host = $('.modal-body > div', m);
        BO.view(host, () => BO.get(`/api/quan-tri/nha-cung-cap/${s.id}/phieu-mua`), (rows) => {
            host.innerHTML = rows.length
                ? `<p class="muted small">${rows.length} phiếu, tổng ${money(rows.reduce((t, r) => t + Number(r.tong_tien), 0))}.</p>
                   <div class="table-wrap"><table class="data-table"><thead><tr><th>Mã phiếu</th><th>Ngày</th><th>Số dòng</th><th>Tổng kg</th><th>Tổng tiền</th><th>Ngày giao</th><th>Kiểm chất lượng</th><th>Hợp đồng</th></tr></thead><tbody>
                   ${rows.map((r) => `<tr><td>${esc(r.ma)}</td><td>${BO.date(r.ngay)}</td><td>${BO.num(r.so_dong)}</td><td>${BO.kg(r.tong_kg)}</td><td>${money(r.tong_tien)}</td>
                       <td>${r.han_giao ? BO.date(r.han_giao) : '<span class="muted small">Chưa ghi</span>'}</td>
                       <td>${Number(r.chua_kiem) ? BO.badge(`Còn ${r.chua_kiem} dòng chưa kiểm`, 'warning') : BO.badge('Đã kiểm xong', 'success')}</td>
                       <td>${r.hop_dong_url ? `<a href="${esc(r.hop_dong_url)}" target="_blank" rel="noopener noreferrer">Xem hợp đồng</a>` : '<span class="muted small">Chưa có</span>'}</td></tr>`).join('')}
                   </tbody></table></div>`
                : '<div class="empty-state">Chưa mua hàng của nhà cung cấp này.</div>';
        });
    }

    BO.actions.innerHTML = '<button class="btn btn-primary" type="button">Thêm nhà cung cấp</button>';
    // Thêm nhà cung cấp: chỉ chạy ở JS, không gọi BE (mở form; API gọi ở nút Lưu).
    BO.actions.onclick = (e) => { if (e.target.closest('button')) edit(); };
    BO.on(BO.app, {
        // Sửa: chỉ chạy ở JS, không gọi BE (mở form có sẵn dữ liệu; API gọi ở nút Lưu).
        edit: (id) => edit(table.find(id)),
        // Sản phẩm: GET …/nha-cung-cap/san-pham -> SupplierController.productAssignments
        //   -> SupplierService.productAssignments. Gửi: không có body. Xong: mở hộp tích chọn sản phẩm.
        products: (id) => products(table.find(id)),
        // Lịch sử mua: GET …/nha-cung-cap/{id}/phieu-mua -> SupplierController.receipts
        //   -> SupplierService.receiptsOf. Gửi: không có body. Xong: hộp thoại liệt kê phiếu mua.
        history: (id) => history(table.find(id)),
        // Hợp đồng hết hạn thì máy chủ từ chối (409): gia hạn ở nút Sửa trước.
        // Hợp tác lại: PATCH …/nha-cung-cap/{id} -> SupplierController.update
        //   -> SupplierService.update. Gửi: hoat_dong = true. Xong: toast, tải lại bảng.
        // BE tự làm: từ chối nếu hợp đồng của nhà cung cấp đã hết hạn.
        resume: async (id) => {
            await BO.send(`/api/quan-tri/nha-cung-cap/${id}`, { hoat_dong: true }, 'PATCH');
            toast('Đã hợp tác lại.');
            table.reload();
        },
        // Ngừng hợp tác: PATCH …/nha-cung-cap/{id} -> SupplierController.update
        //   -> SupplierService.update. Gửi: hoat_dong = false (có hộp xác nhận). Xong: tải lại bảng.
        // BE tự làm: chỉ ngừng được khi không còn dòng phiếu mua nào chờ kiểm chất lượng.
        stop: (id) => BO.confirm('Ngừng hợp tác', `Ngừng hợp tác với "${table.find(id).ten}"? Nhà cung cấp này sẽ không chọn được ở phiếu mua mới.`, 'Ngừng hợp tác', async () => {
            await BO.send(`/api/quan-tri/nha-cung-cap/${id}
            
            
            `, { hoat_dong: false }, 'PATCH');
            table.reload();
        })
    });
})();
