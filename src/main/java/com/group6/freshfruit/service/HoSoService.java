package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.DoiMatKhauRequest;
import com.group6.freshfruit.dto.HoSoDto;
import com.group6.freshfruit.dto.HoSoRequest;
import com.group6.freshfruit.repository.NguoiDungRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hồ sơ và đổi mật khẩu của người đang đăng nhập.
 * LUỒNG: customer/ho-so.js -> HoSoController -> HoSoService -> NguoiDungRepository.
 */
@Service
@Transactional
public class HoSoService {

    private final NguoiDungRepository users;
    private final PasswordEncoder encoder;

    HoSoService(NguoiDungRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public HoSoDto get(String email) {
        var row = users.findProfile(userId(email))
                .orElseThrow(() -> LoiApiException.notFound("Không có hồ sơ này."));
        return new HoSoDto(row.id(), row.hoTen(), row.email(), row.sdt(), row.anh());
    }

    public void update(String email, HoSoRequest form) {
        long id = userId(email);
        String phone = form.sdt().trim();
        if (users.phoneTakenByOther(phone, id)) {
            throw LoiApiException.conflict("sdt", "Số điện thoại đã được dùng.");
        }
        if (users.updateProfile(id, form.ho_ten().trim(), phone) != 1) {
            throw LoiApiException.notFound("Không có hồ sơ này.");
        }
    }

    public void changePassword(String email, DoiMatKhauRequest form) {
        var account = users.findByLogin(email)
                .orElseThrow(() -> LoiApiException.notFound("Không có hồ sơ này."));
        if (!encoder.matches(form.mat_khau_cu(), account.passwordHash())) {
            throw LoiApiException.invalid("mat_khau_cu", "Mật khẩu hiện tại không đúng.");
        }
        String neu = form.mat_khau_moi() == null ? "" : form.mat_khau_moi();
        if (neu.length() < 8 || neu.length() > 72) {
            throw LoiApiException.invalid("mat_khau_moi", "Mật khẩu từ 8 đến 72 ký tự.");
        }
        if (!neu.equals(form.xac_nhan())) {
            throw LoiApiException.invalid("xac_nhan", "Mật khẩu nhập lại không khớp.");
        }
        if (encoder.matches(neu, account.passwordHash())) {
            throw LoiApiException.invalid("mat_khau_moi", "Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        if (users.changePassword(account.id(), encoder.encode(neu)) != 1) {
            throw LoiApiException.conflict(null, "Không đổi được mật khẩu, hãy thử lại.");
        }
    }

    private long userId(String email) {
        return users.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }
}
