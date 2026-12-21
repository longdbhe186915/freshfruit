package com.group6.freshfruit.controller.auth;

import com.group6.freshfruit.dto.auth.RegisterForm;
import com.group6.freshfruit.service.auth.AuthService;
import com.group6.freshfruit.service.auth.OtpService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Màn đăng nhập, đăng ký.
 * POST /dang-nhap và POST /dang-xuat do Spring Security xử lý (xem SecurityConfig), không viết ở đây.
 */
@Controller
public class AuthController {

    /** Email đang chờ nhập mã, giữ trong session để không lộ trên URL. */
    static final String PENDING_EMAIL = "pendingEmail";

    private final AuthService auth;
    private final OtpService otp;

    AuthController(AuthService auth, OtpService otp) {
        this.auth = auth;
        this.otp = otp;
    }

    @GetMapping("/dang-nhap")
    String login() {
        return "guest/auth/dang-nhap";
    }

    @GetMapping("/quen-mat-khau")
    String forgotPassword() {
        return "guest/auth/quen-mat-khau";
    }

    @GetMapping("/dang-ky")
    String registerPage(Model model) {
        model.addAttribute("form", new RegisterForm("", "", "", "", ""));
        return "guest/auth/dang-ky";
    }

    // PUBLIC ENDPOINT: người chưa có tài khoản phải đăng ký được; vẫn bắt buộc CSRF.
    @PostMapping("/dang-ky")
    String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult errors,
                    HttpSession session) {
        if (form.password() != null && !form.password().equals(form.confirmPassword())) {
            errors.rejectValue("confirmPassword", "mismatch", "Mật khẩu nhập lại không khớp.");
        }
        if (!errors.hasFieldErrors("phone") && auth.phoneTaken(form.phone(), String.valueOf(form.email()))) {
            errors.rejectValue("phone", "taken", "Số điện thoại đã được đăng ký.");
        }
        if (!errors.hasFieldErrors("email") && auth.emailTaken(form.email())) {
            errors.rejectValue("email", "taken", "Email đã được đăng ký.");
        }
        if (errors.hasErrors()) return "guest/auth/dang-ky";
        String code;
        try {
            code = auth.register(form);
        } catch (DuplicateKeyException e) {
            // Hai người đăng ký cùng lúc: kiểm tra ở trên qua nhưng DB chặn.
            errors.reject("taken", "Số điện thoại hoặc email vừa được đăng ký.");
            return "guest/auth/dang-ky";
        }
        session.setAttribute(PENDING_EMAIL, form.email().trim());
        return sendAndShow(form.email().trim(), code);
    }

    @GetMapping("/xac-nhan-otp")
    String otpPage(HttpSession session) {
        return session.getAttribute(PENDING_EMAIL) == null ? "redirect:/dang-ky" : "guest/auth/xac-nhan-otp";
    }

    // PUBLIC ENDPOINT: người chưa kích hoạt chưa đăng nhập được; vẫn bắt buộc CSRF.
    @PostMapping("/xac-nhan-otp")
    String verify(@RequestParam String code, HttpSession session, Model model) {
        if (!(session.getAttribute(PENDING_EMAIL) instanceof String email)) return "redirect:/dang-ky";
        if (!otp.verify(email, code.trim())) {
            model.addAttribute("error", "Mã không đúng hoặc đã hết hiệu lực. Sau 5 lần sai, hãy gửi lại mã mới.");
            return "guest/auth/xac-nhan-otp";
        }
        session.removeAttribute(PENDING_EMAIL);
        return "redirect:/dang-nhap?registered";
    }

    // PUBLIC ENDPOINT: chỉ gửi tới email đã lưu trong session, cách nhau ít nhất 60 giây; vẫn bắt buộc CSRF.
    @PostMapping("/xac-nhan-otp/gui-lai")
    String resend(HttpSession session) {
        if (!(session.getAttribute(PENDING_EMAIL) instanceof String email)) return "redirect:/dang-ky";
        return sendAndShow(email, auth.resend(email));
    }

    private String sendAndShow(String email, String code) {
        if (code == null) return "redirect:/xac-nhan-otp?wait";
        return "redirect:/xac-nhan-otp?" + (otp.send(email, code) ? "sent" : "sendFailed");
    }
}
