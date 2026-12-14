'use strict';
/*
 * Màn quên mật khẩu (templates/guest/auth/quen-mat-khau.html).
 * LUỒNG: POST /api/quen-mat-khau/gui-otp {email}
 *        POST /api/quen-mat-khau/dat-lai {email, ma_otp, mat_khau_moi, xac_nhan}
 */
(() => {
    async function guiOtp() {
        const email = $('#recoveryEmail').value.trim();
        if (!email) return toast('Nhập email.', 'error');
        try {
            const res = await postJson('/api/quen-mat-khau/gui-otp', { email });
            toast(res.message || 'Đã gửi mã OTP.', 'success');
        } catch (err) {
            toast(err.message, 'error');
        }
    }

    $('#sendOtpBtn').addEventListener('click', guiOtp);
    $('#resendOtpLink').addEventListener('click', (e) => {
        e.preventDefault();
        guiOtp();
    });

    $('#forgotForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
            const res = await postJson('/api/quen-mat-khau/dat-lai', {
                email: $('#recoveryEmail').value.trim(),
                ma_otp: $('#recoveryOtp').value.trim(),
                mat_khau_moi: $('#newPassword').value,
                xac_nhan: $('#confirmNewPassword').value
            });
            toast(res.message || 'Đã đặt mật khẩu mới.', 'success');
            setTimeout(() => { location.href = '/dang-nhap?dat-lai'; }, 800);
        } catch (err) {
            toast(err.message, 'error');
        }
    });
})();
