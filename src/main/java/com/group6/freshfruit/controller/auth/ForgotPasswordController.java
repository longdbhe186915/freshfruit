package com.group6.freshfruit.controller.auth;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.auth.ResetPasswordRequest;
import com.group6.freshfruit.dto.auth.SendForgotPasswordOtpRequest;
import com.group6.freshfruit.service.auth.OtpService;
import com.group6.freshfruit.service.auth.AuthService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Quên mật khẩu: gửi OTP qua email rồi đặt mật khẩu mới.
 * JS: static/js/guest/quen-mat-khau.js.
 */
@RestController
@RequestMapping("/api/quen-mat-khau")
class ForgotPasswordController {

    private final AuthService auth;
    private final OtpService otp;

    ForgotPasswordController(AuthService auth, OtpService otp) {
        this.auth = auth;
        this.otp = otp;
    }

    // PUBLIC ENDPOINT: khách chưa đăng nhập; CSRF vẫn bắt buộc.
    @PostMapping("/gui-otp")
    Object guiOtp(@Valid @RequestBody SendForgotPasswordOtpRequest form) {
        String email = form.email().trim();
        String code = auth.startPasswordReset(email);
        if (code == null) {
            throw ApiException.invalid(null, "Vui lòng đợi 60 giây rồi gửi lại mã.");
        }
        if (!code.isEmpty()) {
            boolean sent = otp.send(email, code, "Mã đặt lại mật khẩu FreshFruit",
                    "Mã đặt lại mật khẩu của bạn là " + code + ". Mã có hiệu lực trong 5 phút.");
            if (!sent) {
                throw ApiException.conflict(null, "Không gửi được email. Kiểm tra cấu hình thư hoặc thử lại sau.");
            }
        }
        // Không tiết lộ email có tồn tại hay không.
        return Map.of("ok", true, "message", "Nếu email tồn tại trong hệ thống, mã OTP đã được gửi.");
    }

    // PUBLIC ENDPOINT: đặt lại mật khẩu bằng OTP; CSRF vẫn bắt buộc.
    @PostMapping("/dat-lai")
    Object datLai(@Valid @RequestBody ResetPasswordRequest form) {
        auth.resetPassword(form.email().trim(), form.ma_otp(), form.mat_khau_moi(), form.xac_nhan());
        return Map.of("ok", true, "message", "Đã đặt mật khẩu mới. Mời bạn đăng nhập.");
    }
}
