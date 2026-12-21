package com.group6.freshfruit.service.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.auth.DoiMatKhauRequest;
import com.group6.freshfruit.dto.account.HoSoRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.auth.UserRepository.Account;
import com.group6.freshfruit.repository.auth.UserRepository.HoSo;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class HoSoServiceTest {

    @Mock UserRepository users;
    @Mock PasswordEncoder encoder;
    @InjectMocks HoSoService service;

    @Test
    void getReturnsProfileWithoutPassword() {
        when(users.userId("a@b.vn")).thenReturn(Optional.of(3L));
        when(users.findProfile(3L)).thenReturn(Optional.of(new HoSo(3L, "Nguyễn Văn A", "a@b.vn", "0900000002", null)));

        var dto = service.get("a@b.vn");

        assertEquals(3L, dto.id());
        assertEquals("Nguyễn Văn A", dto.ho_ten());
        assertEquals("a@b.vn", dto.email());
        assertEquals("0900000002", dto.sdt());
    }

    @Test
    void updateRejectsPhoneUsedBySomeoneElse() {
        when(users.userId("a@b.vn")).thenReturn(Optional.of(3L));
        when(users.phoneTakenByOther("0911111111", 3L)).thenReturn(true);

        var error = assertThrows(ApiException.class,
                () -> service.update("a@b.vn", new HoSoRequest("Nguyễn Văn A", "0911111111")));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(users, never()).updateProfile(anyLong(), anyString(), anyString());
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        when(users.findByLogin("a@b.vn")).thenReturn(Optional.of(new Account(3L, "a@b.vn", "hash-cu", "active")));
        when(encoder.matches("sai", "hash-cu")).thenReturn(false);

        var error = assertThrows(ApiException.class,
                () -> service.changePassword("a@b.vn", new DoiMatKhauRequest("sai", "matkhau123", "matkhau123")));
        assertEquals("mat_khau_cu", error.field());
        verify(users, never()).changePassword(anyLong(), anyString());
    }

    @Test
    void changePasswordSavesBcryptWhenCurrentMatches() {
        when(users.findByLogin("a@b.vn")).thenReturn(Optional.of(new Account(3L, "a@b.vn", "hash-cu", "active")));
        when(encoder.matches("matkhau123", "hash-cu")).thenReturn(true);
        when(encoder.matches("matkhau456", "hash-cu")).thenReturn(false);
        when(encoder.encode("matkhau456")).thenReturn("hash-moi");
        when(users.changePassword(3L, "hash-moi")).thenReturn(1);

        service.changePassword("a@b.vn", new DoiMatKhauRequest("matkhau123", "matkhau456", "matkhau456"));

        verify(users).changePassword(3L, "hash-moi");
    }
}
