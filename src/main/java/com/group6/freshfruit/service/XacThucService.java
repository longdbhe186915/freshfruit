package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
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

    /**
     * Bắt đầu quên mật khẩu cho tài khoản đang active.
     * Trả mã 6 số để gửi email; null nếu chưa đủ 60 giây; chuỗi rỗng nếu không gửi (email không tồn tại / không active).
     */
    @Transactional
    public String startPasswordReset(String email) {
        var account = users.findByLogin(email.trim());
        if (account.isEmpty() || !"active".equals(account.get().status())) return "";
        return otp.newCode(account.get().id(), OtpService.DAT_LAI);
    }

    /** Xác nhận OTP quên mật khẩu rồi đổi mật khẩu. */
    @Transactional
    public void resetPassword(String email, String code, String newPassword, String confirm) {
        String neu = newPassword == null ? "" : newPassword;
        if (neu.length() < 8 || neu.length() > 72) {
            throw LoiApiException.invalid("mat_khau_moi", "Mật khẩu từ 8 đến 72 ký tự.");
        }
        if (!neu.equals(confirm)) {
            throw LoiApiException.invalid("xac_nhan", "Mật khẩu nhập lại không khớp.");
        }
        var account = users.findByLogin(email.trim())
                .orElseThrow(() -> LoiApiException.invalid("ma_otp", "Mã không đúng hoặc đã hết hiệu lực."));
        if (!"active".equals(account.status())) {
            throw LoiApiException.invalid("ma_otp", "Mã không đúng hoặc đã hết hiệu lực.");
        }
        if (!otp.verifyReset(account.id(), code.trim())) {
            throw LoiApiException.invalid("ma_otp", "Mã không đúng hoặc đã hết hiệu lực. Sau 5 lần sai, hãy gửi lại mã mới.");
        }
        if (users.changePassword(account.id(), encoder.encode(neu)) != 1) {
            throw LoiApiException.conflict(null, "Không đổi được mật khẩu, hãy thử lại.");
        }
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

    // ---------- Lời mời đặt mật khẩu lần đầu (màn Admin) ----------

    /**
     * Kết quả tạo lời mời. `matKhau` chỉ tồn tại trong bộ nhớ để controller gửi email NGAY SAU
     * khi transaction commit; DB chỉ lưu BCrypt. Không trả ra JSON và không ghi log (SEC-01).
     */
    public record LoiMoi(long userId, String matKhau) {}

    /**
     * Tạo tài khoản do Admin mời. Sinh mật khẩu ngẫu nhiên an toàn, lưu BCrypt, gán role và đặt
     * tài khoản `active` ngay để người dùng đăng nhập bằng mật khẩu trong email, không cần OTP.
     * Kiểm tra trùng email/SĐT và role hợp lệ TRƯỚC khi ghi, ràng buộc UNIQUE của DB là chốt cuối.
     */
    @Transactional
    public LoiMoi createAdminInvitation(Long shopId, String fullName, String email, String phone, String roleCode) {
        if (users.emailUsed(email)) throw LoiApiException.conflict("email", "Email đã được dùng cho tài khoản khác.");
        if (users.existsByPhone(phone)) throw LoiApiException.conflict("soDienThoai", "Số điện thoại đã được dùng.");
        String role = users.activeRole(roleCode)
                .orElseThrow(() -> LoiApiException.invalid("vaiTro", "Vai trò không hợp lệ hoặc đã bị tắt."));
        String password = randomPassword();
        long id = users.insertUser(shopId, fullName, email, phone, encoder.encode(password));
        if (users.addRole(id, role) != 1) throw new IllegalStateException("Thiếu vai trò trong bảng roles: " + role);
        return new LoiMoi(id, password);
    }

    /** Gửi lại mật khẩu lời mời: sinh mật khẩu mới, lưu BCrypt, trả plain chỉ để gửi email. */
    @Transactional
    public LoiMoi resendAdminInvitation(long userId) {
        var account = users.findForAdmin(userId)
                .orElseThrow(() -> LoiApiException.notFound("Không có tài khoản này."));
        if ("locked".equals(account.trangThai())) {
            throw LoiApiException.conflict(null, "Tài khoản đang bị khóa, hãy mở khóa trước.");
        }
        String password = randomPassword();
        if (users.changePassword(userId, encoder.encode(password)) != 1) {
            throw LoiApiException.conflict(null, "Tài khoản vừa đổi, hãy tải lại.");
        }
        return new LoiMoi(userId, password);
    }

    /** Mật khẩu ngẫu nhiên cho lời mời Admin. Không lưu plain, không ghi log. */
    private String randomPassword() {
        final String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%";
        var sb = new StringBuilder(16);
        var random = new java.security.SecureRandom();
        for (int i = 0; i < 16; i++) sb.append(chars.charAt(random.nextInt(chars.length())));
        return sb.toString();
    }
}
