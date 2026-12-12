package com.group6.freshfruit.service;

import com.group6.freshfruit.dto.DangKyForm;
import com.group6.freshfruit.repository.NguoiDungRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUỒNG ĐĂNG NHẬP: form POST /dang-nhap -> Spring Security -> loadUserByUsername() -> NguoiDungRepository
 *   -> so BCrypt -> tạo phiên -> BaoMatConfig chuyển tới trang theo vai trò.
 * LUỒNG ĐĂNG KÝ: form POST /dang-ky -> XacThucController -> register() -> NguoiDungRepository (users + user_roles).
 */
@Service
public class XacThucService implements UserDetailsService {

    private final NguoiDungRepository users;
    private final OtpService otp;
    private final PasswordEncoder encoder;

    XacThucService(NguoiDungRepository users, PasswordEncoder encoder, OtpService otp) {
        this.otp = otp;
        this.users = users;
        this.encoder = encoder;
    }

    // shortcut: chưa giới hạn số lần đăng nhập sai, cần thêm trước khi đưa lên mạng.
    @Override
    public UserDetails loadUserByUsername(String login) {
        var account = users.findByLogin(login.trim())
                .orElseThrow(() -> new UsernameNotFoundException("Không có tài khoản"));
        return User.withUsername(account.email())
                .password(account.passwordHash())
                // Mã vai trò trong DB (shop_owner) -> quyền Spring (ROLE_SHOP_OWNER).
                .roles(users.roleCodes(account.id()).stream().map(String::toUpperCase).toArray(String[]::new))
                .disabled(!"active".equals(account.status()))
                .build();
    }

    /**
     * Tạo (hoặc ghi đè) tài khoản khách chờ xác nhận rồi sinh mã OTP.
     * Trả mã để controller gửi mail sau khi commit; null nếu chưa đủ 60 giây từ lần gửi trước.
     * Trùng do đua nhau thì ràng buộc UNIQUE chặn.
     */
    @Transactional
    public String register(DangKyForm form) {
        String email = form.email().trim();
        var pending = users.pendingId(email);
        long id;
        if (pending.isPresent()) {
            id = pending.get();
            users.overwritePending(id, form.fullName().trim(), form.phone(), encoder.encode(form.password()));
        } else {
            id = create(null, form.fullName().trim(), email, form.phone(), form.password(), "customer");
            users.markPending(id);
        }
        return otp.newCode(id);
    }

    /** Gửi lại mã cho email đang chờ; null nếu phải đợi hoặc không còn tài khoản chờ. */
    @Transactional
    public String resend(String email) {
        return users.pendingId(email).map(otp::newCode).orElse(null);
    }

    public boolean phoneTaken(String phone, String email) {
        return users.phoneUsed(phone, email.trim());
    }

    public boolean emailTaken(String email) {
        return users.emailUsed(email.trim());
    }

    /** Dùng chung cho đăng ký và tạo tài khoản mẫu. Thiếu vai trò thì ném lỗi để rollback cả tài khoản. */
    @Transactional
    public long create(Long shopId, String fullName, String email, String phone, String rawPassword, String role) {
        long id = users.insertUser(shopId, fullName, email, phone, encoder.encode(rawPassword));
        if (users.addRole(id, role) != 1) throw new IllegalStateException("Thiếu vai trò trong bảng roles: " + role);
        return id;
    }
}
