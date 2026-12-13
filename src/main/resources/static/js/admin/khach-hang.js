'use strict';
/*
 * Màn Admin "Khách hàng": cùng API với màn tài khoản nhưng luôn lọc vai trò customer.
 * LUỒNG: GET /api/quan-tri/nguoi-dung -> bảng; khóa / mở khóa -> PATCH .../{id}/trang-thai.
 * Dùng chung shared/bo.js; không có nút tạo vì tài khoản khách tạo ở màn "Tài khoản và phân quyền".
 */
(() => {
    const TRANG_THAI = {
        active: ['Đang hoạt động', 'success'],
        locked: ['Đang khóa', 'danger'],
        inactive: ['Chờ đặt mật khẩu', 'warning']
    };
    const trangThai = (code) => {
        const [ten, kind] = TRANG_THAI[code] || [code, ''];
        return BO.badge(ten, kind);
    };

    const table = BO.list(BO.app, {
        heads: ['Khách hàng', 'Liên hệ', 'Email xác minh', 'Trạng thái', 'Thao tác'],
        size: 10,
        empty: 'Chưa có khách hàng phù hợp.',
        filters: [
            {
                name: 'q', html: BO.search('q', 'Tên, email hoặc số điện thoại'),
                test: (u, v) => `${u.hoTen} ${u.email} ${u.soDienThoai}`.toLowerCase().includes(v.trim().toLowerCase())
            },
            { name: 'trangThai', html: BO.filter('trangThai', 'Mọi trạng thái', Object.entries(TRANG_THAI).map(([ma, [ten]]) => [ma, ten])), test: (u, v) => u.trangThai === v }
        ],
        load: () => BO.get('/api/quan-tri/nguoi-dung?vaiTro=customer&kichThuoc=200').then((r) => r.data),
        row: (u) => `<tr>
            <td><strong>${esc(u.hoTen)}</strong><br><small class="muted">#${u.id} · tham gia ${BO.date(u.ngayTao)}</small></td>
            <td>${esc(u.email)}<br><small class="muted">${esc(u.soDienThoai)}</small></td>
            <td>${u.emailDaXacMinh ? BO.badge('Đã xác minh', 'success') : BO.badge('Chưa xác minh', 'warning')}</td>
            <td>${trangThai(u.trangThai)}</td>
            <td class="cell-actions">
                ${u.trangThai === 'active' ? BO.button('lock', 'Khóa', u.id, 'danger') : ''}
                ${u.trangThai === 'locked' ? BO.button('unlock', 'Mở khóa', u.id) : ''}
                ${u.trangThai !== 'locked' ? BO.button('resend', 'Gửi lại mật khẩu', u.id) : ''}
            </td></tr>`
    });

    BO.on(BO.app, {
        lock: async (id) => {
            await BO.send(`/api/quan-tri/nguoi-dung/${id}/trang-thai`, { trangThai: 'locked' }, 'PATCH');
            toast('Đã khóa khách hàng.');
            table.reload();
        },
        unlock: async (id) => {
            await BO.send(`/api/quan-tri/nguoi-dung/${id}/trang-thai`, { trangThai: 'active' }, 'PATCH');
            toast('Đã mở khóa khách hàng.');
            table.reload();
        },
        resend: async (id) => {
            const kq = await BO.send(`/api/quan-tri/nguoi-dung/${id}/gui-loi-moi`, undefined);
            toast(kq.daGuiLoiMoi ? 'Đã gửi mật khẩu mới qua email.' : 'Chưa gửi được email, thử lại.',
                kq.daGuiLoiMoi ? 'success' : 'warning');
        }
    });
})();
