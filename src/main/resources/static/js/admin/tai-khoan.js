'use strict';
/*
 * Màn Admin "Tài khoản và phân quyền".
 * LUỒNG: GET /api/quan-tri/nguoi-dung -> bảng (lọc tại trình duyệt như các màn back-office khác)
 *        POST /api/quan-tri/nguoi-dung           tạo khách/nhân viên + gửi mật khẩu qua email
 *        POST /api/quan-tri/tai-khoan-shop       tạo chủ shop duy nhất
 *        PATCH .../{id}/trang-thai               khóa / mở khóa
 *        PATCH .../{id}/quyen                    đổi vai trò
 *        POST .../{id}/gui-loi-moi               gửi lại mật khẩu đăng nhập (không dùng OTP)
 * Mọi thay đổi xong đều tải lại bảng để thấy trạng thái thật từ DB.
 */
(() => {
    const VAI_TRO = [
        ['customer', 'Khách hàng'],
        ['staff', 'Nhân viên cửa hàng'],
        ['warehouse_staff', 'Nhân viên kho'],
        ['delivery_staff', 'Nhân viên giao hàng'],
        ['field_staff', 'Nhân viên hiện trường']
    ];
    const TRANG_THAI = {
        active: ['Đang hoạt động', 'success'],
        locked: ['Đang khóa', 'danger'],
        inactive: ['Chờ đặt mật khẩu', 'warning']
    };
    const tenVaiTro = (code) => VAI_TRO.find(([ma]) => ma === code)?.[1] || code || '—';
    const trangThai = (code) => {
        const [ten, kind] = TRANG_THAI[code] || [code, ''];
        return BO.badge(ten, kind);
    };
    const coVaiTro = (u, code) => (u.vaiTro || '').split(',').includes(code);

    const table = BO.list(BO.app, {
        heads: ['Người dùng', 'Liên hệ', 'Vai trò', 'Trạng thái', 'Thao tác'],
        size: 10,
        empty: 'Chưa có tài khoản phù hợp.',
        filters: [
            {
                name: 'tuKhoa', html: BO.search('tuKhoa', 'Tên, email hoặc số điện thoại'),
                test: (u, v) => `${u.hoTen} ${u.email} ${u.soDienThoai}`.toLowerCase().includes(v.trim().toLowerCase())
            },
            { name: 'vaiTro', html: BO.filter('vaiTro', 'Tất cả vai trò', VAI_TRO), test: (u, v) => coVaiTro(u, v) },
            { name: 'trangThai', html: BO.filter('trangThai', 'Mọi trạng thái', Object.entries(TRANG_THAI).map(([ma, [ten]]) => [ma, ten])), test: (u, v) => u.trangThai === v }
        ],
        // Lấy một trang lớn rồi lọc tại trình duyệt; API vẫn hỗ trợ trang/kichThuoc cho lúc dữ liệu đông.
        load: () => BO.get('/api/quan-tri/nguoi-dung?kichThuoc=200').then((r) => r.data),
        row: (u) => `<tr>
            <td><strong>${esc(u.hoTen)}</strong><br><small class="muted">#${u.id} · tạo ${BO.date(u.ngayTao)}</small></td>
            <td>${esc(u.email)}<br><small class="muted">${esc(u.soDienThoai)}${u.emailDaXacMinh ? '' : ' · chưa xác minh email'}</small></td>
            <td>${esc((u.vaiTro || '').split(',').filter(Boolean).map(tenVaiTro).join(', ') || '—')}</td>
            <td>${trangThai(u.trangThai)}</td>
            <td class="cell-actions">
                ${u.trangThai !== 'locked' ? BO.button('resend', 'Gửi lại mật khẩu', u.id) : ''}
                ${u.trangThai === 'active' ? BO.button('lock', 'Khóa', u.id, 'danger') : ''}
                ${u.trangThai === 'locked' ? BO.button('unlock', 'Mở khóa', u.id) : ''}
                ${u.trangThai === 'inactive' ? '' : BO.button('role', 'Đổi quyền', u.id)}
            </td></tr>`
    });

    /* ---------------- Tạo tài khoản ---------------- */
    function createForm() {
        BO.form('Tạo tài khoản nhân viên hoặc khách',
            `<div class="form-grid">
                ${BO.input('hoTen', 'Họ và tên', { attrs: 'required maxlength="150"' })}
                ${BO.input('soDienThoai', 'Số điện thoại', { attrs: 'required inputmode="tel" maxlength="11"', hint: '10 hoặc 11 chữ số, bắt đầu bằng 0.' })}
                ${BO.input('email', 'Email', { type: 'email', attrs: 'required maxlength="255"', cls: 'full' })}
                ${BO.select('vaiTro', 'Vai trò', VAI_TRO, 'customer', { attrs: 'required' })}
            </div>
            <p class="small muted">Hệ thống sinh mật khẩu ngẫu nhiên, lưu dưới dạng BCrypt và gửi mật khẩu qua email. Người dùng đăng nhập ngay, không cần OTP.</p>`,
            async (v) => {
                const kq = await BO.send('/api/quan-tri/nguoi-dung', v);
                if (kq.daGuiLoiMoi) toast('Đã tạo tài khoản và gửi mật khẩu qua email.');
                else BO.modal('Tạo tài khoản nhưng chưa gửi được email',
                    `<p>Tài khoản đã được tạo và có thể đăng nhập, nhưng email chưa gửi được.</p>
                     <p class="small muted">Kiểm tra cấu hình SMTP rồi bấm "Gửi lại mật khẩu" trên dòng tài khoản này.</p>
                     <div class="modal-footer"><button class="btn btn-primary" type="button" data-modal-close>Đã hiểu</button></div>`);
                table.reload();
            });
    }

    function shopForm() {
        BO.form('Tạo tài khoản chủ shop',
            `<div class="form-grid">
                ${BO.input('hoTen', 'Họ và tên chủ cửa hàng', { attrs: 'required maxlength="150"' })}
                ${BO.input('soDienThoai', 'Số điện thoại', { attrs: 'required inputmode="tel" maxlength="11"' })}
                ${BO.input('email', 'Email', { type: 'email', attrs: 'required maxlength="255"', cls: 'full' })}
            </div>
            <p class="small muted">Hệ thống chỉ có một chủ shop. Tài khoản được gắn vào cửa hàng hiện tại và nhận vai trò Shop Owner.</p>`,
            async (v) => {
                const kq = await BO.send('/api/quan-tri/tai-khoan-shop', v);
                if (kq.daGuiLoiMoi) toast('Đã tạo tài khoản chủ shop và gửi mật khẩu qua email.');
                else BO.modal('Tạo tài khoản nhưng chưa gửi được email',
                    `<p>Tài khoản chủ shop đã được tạo nhưng email chưa gửi được.</p>
                     <p class="small muted">Kiểm tra cấu hình SMTP rồi bấm "Gửi lại mật khẩu" trên dòng tài khoản này.</p>
                     <div class="modal-footer"><button class="btn btn-primary" type="button" data-modal-close>Đã hiểu</button></div>`);
                table.reload();
            });
    }

    /* ---------------- Đổi quyền ---------------- */
    function roleForm(user) {
        const hienTai = (user.vaiTro || '').split(',')[0];
        BO.form(`Đổi quyền cho ${user.hoTen}`,
            `<div class="form-grid">${BO.select('vaiTro', 'Vai trò mới', VAI_TRO, hienTai, { attrs: 'required', cls: 'full' })}</div>
             <p class="small muted">Thay toàn bộ vai trò hiện tại bằng đúng vai trò được chọn. Phiên đang mở của người này bị đăng xuất ngay.</p>`,
            async (v) => {
                await BO.send(`/api/quan-tri/nguoi-dung/${user.id}/quyen`, v, 'PATCH');
                toast('Đã đổi quyền.');
                table.reload();
            });
    }

    BO.actions.innerHTML = `<button class="btn btn-outline" type="button" data-act="create">Tạo tài khoản</button>
        <button class="btn btn-primary" type="button" data-act="shop">Tạo tài khoản Shop</button>`;

    BO.on(BO.app, {
        lock: async (id) => {
            await BO.send(`/api/quan-tri/nguoi-dung/${id}/trang-thai`, { trangThai: 'locked' }, 'PATCH');
            toast('Đã khóa tài khoản.');
            table.reload();
        },
        unlock: async (id) => {
            await BO.send(`/api/quan-tri/nguoi-dung/${id}/trang-thai`, { trangThai: 'active' }, 'PATCH');
            toast('Đã mở khóa tài khoản.');
            table.reload();
        },
        resend: async (id) => {
            const kq = await BO.send(`/api/quan-tri/nguoi-dung/${id}/gui-loi-moi`, undefined);
            if (kq.daGuiLoiMoi) toast('Đã gửi mật khẩu mới qua email.');
            else BO.modal('Chưa gửi được email',
                `<p>Email chưa gửi được do lỗi SMTP/xác thực email.</p>
                 <p class="small muted">Kiểm tra cấu hình email của hệ thống rồi bấm lại "Gửi lại mật khẩu".</p>
                 <div class="modal-footer"><button class="btn btn-primary" type="button" data-modal-close>Đã hiểu</button></div>`);
            table.reload();
        },
        role: (id) => roleForm(table.find(id))
    });

    // Hai nút ở đầu trang dùng chung bộ xử lý data-act.
    BO.on(BO.actions, { create: () => createForm(), shop: () => shopForm() });
})();
