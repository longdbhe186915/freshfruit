package com.group6.freshfruit.controller.auth;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.config.ApiExceptionHandler;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.service.auth.OtpService;
import com.group6.freshfruit.service.auth.AuthService;
import java.util.Optional;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ForgotPasswordController.class)
@Import({SecurityConfig.class, AuthService.class, OtpService.class, ApiExceptionHandler.class})
class ForgotPasswordControllerTest {

    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;
    @MockitoBean UserRepository users;
    @MockitoBean JavaMailSender mail;

    @Test
    void guiOtpSendsMailForActiveAccount() throws Exception {
        when(users.findByLogin("a@b.vn"))
                .thenReturn(Optional.of(new UserRepository.Account(3, "a@b.vn", encoder.encode("cu123456"), "active")));
        when(users.otpSentWithin60s(3, "otp_reset")).thenReturn(false);

        mvc.perform(post("/api/quen-mat-khau/gui-otp").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.vn\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(message.capture());
        verify(users).insertOtp(eq(3L), anyString(), eq("otp_reset"));
        Assertions.assertTrue(message.getValue().getText().matches("(?s).*\\d{6}.*"));
    }

    @Test
    void guiOtpDoesNotRevealMissingAccount() throws Exception {
        when(users.findByLogin("khongco@b.vn")).thenReturn(Optional.empty());
        mvc.perform(post("/api/quen-mat-khau/gui-otp").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"khongco@b.vn\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        verify(mail, never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
        verify(users, never()).insertOtp(anyLong(), anyString(), anyString());
    }

    @Test
    void guiOtpRejectsInvalidEmail() throws Exception {
        mvc.perform(post("/api/quen-mat-khau/gui-otp").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"khong-phai-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email không hợp lệ."));
    }

    @Test
    void datLaiChangesPasswordWhenOtpMatches() throws Exception {
        when(users.findByLogin("a@b.vn"))
                .thenReturn(Optional.of(new UserRepository.Account(3, "a@b.vn", encoder.encode("cu123456"), "active")));
        when(users.otpSentWithin60s(3, "otp_reset")).thenReturn(false);
        when(users.takeAttempt(9)).thenReturn(true);
        when(users.consumeOtp(9)).thenReturn(true);
        when(users.changePassword(eq(3L), anyString())).thenReturn(1);

        mvc.perform(post("/api/quen-mat-khau/gui-otp").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.vn\"}"))
                .andExpect(status().isOk());

        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(message.capture());
        String code = message.getValue().getText().replaceAll("(?s)^.*?(\\d{6}).*$", "$1");
        var stored = ArgumentCaptor.forClass(String.class);
        verify(users).insertOtp(eq(3L), stored.capture(), eq("otp_reset"));
        when(users.liveOtp(3, "otp_reset")).thenReturn(Optional.of(new UserRepository.Otp(9, stored.getValue())));

        mvc.perform(post("/api/quen-mat-khau/dat-lai").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@b.vn","ma_otp":"%s","mat_khau_moi":"matkhaumoi1","xac_nhan":"matkhaumoi1"}
                                """.formatted(code)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        verify(users).changePassword(eq(3L), anyString());
    }
}
