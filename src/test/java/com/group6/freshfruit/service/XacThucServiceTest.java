package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.NguoiDungRepository.TaiKhoanQuanTri;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Lời mời Admin: mật khẩu ngẫu nhiên, hash BCrypt, không dùng OTP. */
@ExtendWith(MockitoExtension.class)
class XacThucServiceTest {

    @Mock NguoiDungRepository users;
    @Mock OtpService otp;
    @Mock PasswordEncoder encoder;
    @InjectMocks XacThucService service;

    @Test
    void taoLoiMoiLuuBcryptVaTraMatKhauDeGuiEmail() {
        when(users.emailUsed("moi@a.vn")).thenReturn(false);
        when(users.existsByPhone("0912345678")).thenReturn(false);
        when(users.activeRole("staff")).thenReturn(Optional.of("staff"));
        when(encoder.encode(anyString())).thenReturn("bcrypt-hash");
        when(users.insertUser(eq(7L), eq("Người Mới"), eq("moi@a.vn"), eq("0912345678"), eq("bcrypt-hash")))
                .thenReturn(11L);
        when(users.addRole(11L, "staff")).thenReturn(1);

        var kq = service.createAdminInvitation(7L, "Người Mới", "moi@a.vn", "0912345678", "staff");

        assertEquals(11L, kq.userId());
        assertNotEquals("", kq.matKhau());
        verify(users).insertUser(eq(7L), eq("Người Mới"), eq("moi@a.vn"), eq("0912345678"), eq("bcrypt-hash"));
        verify(users, never()).insertOtp(anyLong(), anyString(), anyString());
    }

    @Test
    void guiLaiMatKhauLuuBcryptMoiKhongDungOtp() {
        var account = new TaiKhoanQuanTri(11L, "Người Mới", "moi@a.vn", "0912345678", "staff", "active", true, "2026-12-13");
        when(users.findForAdmin(11L)).thenReturn(Optional.of(account));
        when(encoder.encode(anyString())).thenReturn("bcrypt-hash-moi");
        when(users.changePassword(11L, "bcrypt-hash-moi")).thenReturn(1);

        var kq = service.resendAdminInvitation(11L);

        assertEquals(11L, kq.userId());
        assertNotEquals("", kq.matKhau());
        verify(users).changePassword(11L, "bcrypt-hash-moi");
        verify(otp, never()).newCode(anyLong(), anyString());
    }

    @Test
    void khongGuiLaiMatKhauChoAiDangBiKhoa() {
        var account = new TaiKhoanQuanTri(11L, "Người Mới", "moi@a.vn", "0912345678", "staff", "locked", true, "2026-12-13");
        when(users.findForAdmin(11L)).thenReturn(Optional.of(account));
        var error = assertThrows(LoiApiException.class, () -> service.resendAdminInvitation(11L));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(users, never()).changePassword(anyLong(), anyString());
    }
}
