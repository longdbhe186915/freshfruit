package com.group6.freshfruit.controller.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.service.auth.OtpService;
import com.group6.freshfruit.service.auth.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** POST /dang-ky thiếu trường mật khẩu (gọi thẳng, không qua form): báo lỗi trên form, không 500, không tạo tài khoản. */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthService.class, OtpService.class})
class RegisterMissingPasswordTest {

    @Autowired MockMvc mvc;
    @MockitoBean UserRepository users;
    @MockitoBean JavaMailSender mail;

    @Test
    void thieuMatKhauTraLoiForm() throws Exception {
        mvc.perform(post("/dang-ky").with(csrf()).param("fullName", "Khách Mới").param("phone", "0912345678")
                        .param("email", "moi@b.vn"))
                .andExpect(status().isOk())
                .andExpect(view().name("guest/auth/dang-ky"))
                .andExpect(model().attributeHasFieldErrors("form", "password", "confirmPassword"));
        verify(users, never()).insertUser(any(), anyString(), anyString(), anyString(), anyString());
    }
}
