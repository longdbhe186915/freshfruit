'use strict';
/*
 * Màn hồ sơ (templates/customer/account/ho-so.html).
 * LUỒNG: GET /api/ho-so -> điền họ tên, SĐT, email.
 *        PATCH /api/ho-so {ho_ten, sdt} -> lưu thông tin (email không gửi).
 *        POST /api/mat-khau/doi {mat_khau_cu, mat_khau_moi, xac_nhan} -> đổi mật khẩu.
 */
(() => {
    const get = (url) => fetch(url).then((r) => (r.ok ? r.json() : Promise.reject(new Error('Không tải được hồ sơ.'))));

    async function fill() {
        const p = await get('/api/ho-so');
        $('#profileName').value = p.ho_ten || '';
        $('#profilePhone').value = p.sdt || '';
        $('#profileEmail').value = p.email || '';
    }

    $('#profileSave').addEventListener('click', async () => {
        try {
            await postJson('/api/ho-so', { ho_ten: $('#profileName').value.trim(), sdt: $('#profilePhone').value.trim() }, 'PATCH');
            toast('Đã lưu thông tin cá nhân', 'success');
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    $('#passwordSave').addEventListener('click', async () => {
        try {
            await postJson('/api/mat-khau/doi', {
                mat_khau_cu: $('#currentPassword').value,
                mat_khau_moi: $('#profileNewPassword').value,
                xac_nhan: $('#profileConfirmPassword').value
            });
            $('#currentPassword').value = '';
            $('#profileNewPassword').value = '';
            $('#profileConfirmPassword').value = '';
            toast('Đã đổi mật khẩu', 'success');
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    fill().catch((err) => toast(err.message, 'error'));
})();
