package com.group6.freshfruit.service.account;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.auth.DoiMatKhauRequest;
import com.group6.freshfruit.dto.account.HoSoDto;
import com.group6.freshfruit.dto.account.HoSoRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hồ sơ và đổi mật khẩu của người đang đăng nhập.
 * LUỒNG: customer/ho-so.js -> HoSoController -> HoSoService -> UserRepository.
 */
@Service
@Transactional
public class HoSoService {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    HoSoService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public HoSoDto get(String email) {
        var row = users.findProfile(userId(email))
                .orElseThrow(() -> ApiException.notFound("Không có hồ sơ này."));
        return new HoSoDto(row.id(), row.hoTen(), row.email(), row.sdt(), row.anh());
    }

    public void update(String email, HoSoRequest form) {
        long id = userId(email);
        String phone = form.sdt().trim();
        if (users.phoneTakenByOther(phone, id)) {
            throw ApiException.conflict("sdt", "Số điện thoại đã được dùng.");
        }
        if (users.updateProfile(id, form.ho_ten().trim(), phone) != 1) {
            throw ApiException.notFound("Không có hồ sơ này.");
        }
    }

    public void changePassword(String email, DoiMatKhauRequest form) {
        var account = users.findByLogin(email)
                .orElseThrow(() -> ApiException.notFound("Không có hồ sơ này."));
        if (!encoder.matches(form.mat_khau_cu(), account.passwordHash())) {
            throw ApiException.invalid("mat_khau_cu", "Mật khẩu hiện tại không đúng.");
        }
        String neu = form.mat_khau_moi() == null ? "" : form.mat_khau_moi();
        if (neu.length() < 8 || neu.length() > 72) {
            throw ApiException.invalid("mat_khau_moi", "Mật khẩu từ 8 đến 72 ký tự.");
        }
        if (!neu.equals(form.xac_nhan())) {
            throw ApiException.invalid("xac_nhan", "Mật khẩu nhập lại không khớp.");
        }
        if (encoder.matches(neu, account.passwordHash())) {
            throw ApiException.invalid("mat_khau_moi", "Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        if (users.changePassword(account.id(), encoder.encode(neu)) != 1) {
            throw ApiException.conflict(null, "Không đổi được mật khẩu, hãy thử lại.");
        }
    }

    private long userId(String email) {
        return users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
