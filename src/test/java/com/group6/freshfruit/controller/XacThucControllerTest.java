package com.group6.freshfruit.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.BaoMatConfig;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.service.XacThucService;
import com.group6.freshfruit.service.OtpService;
import java.util.List;
import java.util.Optional;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Đi qua BaoMatConfig, XacThucController, XacThucService thật; chỉ giả lập tầng DB. */
@WebMvcTest(XacThucController.class)
@Import({BaoMatConfig.class, XacThucService.class, OtpService.class})
class XacThucControllerTest {

    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;
    @MockitoBean NguoiDungRepository users;
    @MockitoBean JavaMailSender mail;

    private void account(String status, String role) {
        when(users.findByLogin("0900000002"))
                .thenReturn(Optional.of(new NguoiDungRepository.Account(1, "a@b.vn", encoder.encode("matkhau123"), status)));
        when(users.roleCodes(1)).thenReturn(List.of(role));
    }

    @Test
    void loginGoesToThePageOfTheRole() throws Exception {
        account("active", "shop_owner");
        mvc.perform(formLogin("/dang-nhap").user("0900000002").password("matkhau123"))
                .andExpect(authenticated().withRoles("SHOP_OWNER"))
                .andExpect(redirectedUrl("/shop-owner/tong-quan"));
    }

    @Test
    void wrongPasswordOrLockedAccountIsRejected() throws Exception {
        account("active", "customer");
        mvc.perform(formLogin("/dang-nhap").user("0900000002").password("sai-mat-khau")).andExpect(unauthenticated());
        account("locked", "customer");
        mvc.perform(formLogin("/dang-nhap").user("0900000002").password("matkhau123")).andExpect(unauthenticated());
    }

    private MockHttpServletRequestBuilder register(String phone, String confirm) {
        return post("/dang-ky").with(csrf()).param("fullName", "Khách Mới").param("phone", phone)
                .param("email", "moi@b.vn").param("password", "matkhau123").param("confirmPassword", confirm);
    }

    @Test
    void pagesAreOpenToGuests() throws Exception {
        mvc.perform(get("/dang-nhap")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/\"")));
        mvc.perform(get("/dang-ky")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/\"")));
        mvc.perform(get("/xac-nhan-otp").sessionAttr(XacThucController.PENDING_EMAIL, "moi@b.vn"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/dang-ky\"")));
    }

    @Test
    void registerStoresInactiveCustomerAndMailsCode() throws Exception {
        when(users.addRole(anyLong(), anyString())).thenReturn(1);
        mvc.perform(register("0912345678", "matkhau123")).andExpect(redirectedUrl("/xac-nhan-otp?sent"));
        var hash = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(users).insertUser(any(), anyString(), anyString(), anyString(), hash.capture());
        org.junit.jupiter.api.Assertions.assertTrue(encoder.matches("matkhau123", hash.getValue()));
        verify(users).addRole(0, "customer");
        verify(users).markPending(0);
        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(message.capture());
        var code = message.getValue().getText().replaceAll("^\\D*(\\d{6}).*$", "$1");
        var stored = ArgumentCaptor.forClass(String.class);
        verify(users).insertOtp(anyLong(), stored.capture(), org.mockito.ArgumentMatchers.eq("otp_activate"));
        assertTrue(code.matches("\\d{6}") && stored.getValue().length() == 64 && !stored.getValue().contains(code));

        // Mã nhận được kích hoạt tài khoản; mã khác chỉ tốn một lượt thử.
        when(users.pendingId("moi@b.vn")).thenReturn(Optional.of(0L));
        when(users.liveOtp(0, "otp_activate")).thenReturn(Optional.of(new NguoiDungRepository.Otp(9, stored.getValue())));
        when(users.takeAttempt(9)).thenReturn(true);
        when(users.consumeOtp(9)).thenReturn(true);
        var wrong = code.equals("000000") ? "000001" : "000000";
        mvc.perform(verifyCode(wrong)).andExpect(status().isOk()).andExpect(model().attributeExists("error"));
        verify(users, never()).activate(anyLong());
        mvc.perform(verifyCode(code)).andExpect(redirectedUrl("/dang-nhap?registered"));
        verify(users).activate(0);
    }

    private MockHttpServletRequestBuilder verifyCode(String code) {
        return post("/xac-nhan-otp").with(csrf()).sessionAttr(XacThucController.PENDING_EMAIL, "moi@b.vn").param("code", code);
    }

    @Test
    void usedUpOrExpiredCodeIsRejected() throws Exception {
        when(users.pendingId("moi@b.vn")).thenReturn(Optional.of(1L));
        when(users.liveOtp(1, "otp_activate")).thenReturn(Optional.empty(), Optional.of(new NguoiDungRepository.Otp(9, "x")));
        mvc.perform(verifyCode("123456")).andExpect(model().attributeExists("error"));
        mvc.perform(verifyCode("123456")).andExpect(model().attributeExists("error")); // takeAttempt = false: đủ 5 lần
        verify(users, never()).consumeOtp(anyLong());
        verify(users, never()).activate(anyLong());
    }

    @Test
    void pendingEmailIsOverwrittenAndResendWaitsSixtySeconds() throws Exception {
        when(users.pendingId("moi@b.vn")).thenReturn(Optional.of(7L));
        when(users.otpSentWithin60s(7, "otp_activate")).thenReturn(true);
        mvc.perform(register("0912345678", "matkhau123")).andExpect(redirectedUrl("/xac-nhan-otp?wait"));
        verify(users).overwritePending(anyLong(), anyString(), anyString(), anyString());
        // Còn trong 60 giây: không sinh mã mới nên không thu hồi mã cũ (mã cũ vẫn còn dùng được).
        verify(users, never()).revokeOtps(anyLong(), anyString());
        verify(users, never()).insertUser(any(), anyString(), anyString(), anyString(), anyString());
        verify(users, never()).insertOtp(anyLong(), anyString(), anyString());
    }

    @Test
    void mailFailureKeepsAccountPending() throws Exception {
        when(users.addRole(anyLong(), anyString())).thenReturn(1);
        doThrow(new MailSendException("lỗi")).when(mail).send(any(SimpleMailMessage.class));
        mvc.perform(register("0912345678", "matkhau123")).andExpect(redirectedUrl("/xac-nhan-otp?sendFailed"));
        verify(users, never()).activate(anyLong());
    }

    @Test
    void registerRejectsDuplicatePhoneAndMismatchedPassword() throws Exception {
        when(users.phoneUsed("0912345678", "moi@b.vn")).thenReturn(true);
        mvc.perform(register("0912345678", "khac-nhau")).andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "phone", "confirmPassword"));
        verify(users, never()).insertUser(any(), anyString(), anyString(), anyString(), anyString());
    }
}
