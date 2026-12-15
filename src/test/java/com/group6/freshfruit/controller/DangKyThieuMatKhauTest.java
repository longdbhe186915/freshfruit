package com.group6.freshfruit.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.BaoMatConfig;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.service.OtpService;
import com.group6.freshfruit.service.XacThucService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** POST /dang-ky thiếu trường mật khẩu (gọi thẳng, không qua form): báo lỗi trên form, không 500, không tạo tài khoản. */
@WebMvcTest(XacThucController.class)
@Import({BaoMatConfig.class, XacThucService.class, OtpService.class})
class DangKyThieuMatKhauTest {

    @Autowired MockMvc mvc;
    @MockitoBean NguoiDungRepository users;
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
