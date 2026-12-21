package com.group6.freshfruit.controller.account;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.account.AdminAccountService;
import com.group6.freshfruit.service.auth.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.group6.freshfruit.controller.common.SampleUiController;

/** Quyền của nhóm API quản trị tài khoản: chỉ Admin, và màn quản lý tài khoản render được. */
@WebMvcTest({AdminAccountController.class,
        SampleUiController.class, AdminPageController.class})
@Import(SecurityConfig.class)
class AccountApiPermissionTest {

    @Autowired MockMvc mvc;
    @MockitoBean AdminAccountService service;
    @MockitoBean AuthService auth;

    private static final String BODY = "{\"hoTen\":\"Người Mới\",\"email\":\"moi@a.vn\",\"soDienThoai\":\"0912345678\",\"vaiTro\":\"staff\"}";

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminVaoDuocApiNguoiDung() throws Exception {
        org.mockito.Mockito.when(service.list(null, null, null, 1, 10)).thenReturn(
                new AdminAccountService.TrangTaiKhoan(java.util.List.of(), 0, 1, 10));
        mvc.perform(get("/api/quan-tri/nguoi-dung")).andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/nguoi-dung").with(csrf()).contentType("application/json").content(BODY))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void chuShopKhongVaoDuocApiNguoiDung() throws Exception {
        mvc.perform(get("/api/quan-tri/nguoi-dung")).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/tai-khoan-shop").with(csrf()).contentType("application/json")
                .content("{\"hoTen\":\"Chủ\",\"email\":\"c@a.vn\",\"soDienThoai\":\"0912345678\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void khachKhongVaoDuocApiNguoiDung() throws Exception {
        mvc.perform(get("/api/quan-tri/nguoi-dung")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/quan-tri/nguoi-dung/2/trang-thai").with(csrf())
                .contentType("application/json").content("{\"trangThai\":\"locked\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminMoDuocHaiManQuanLyTaiKhoan() throws Exception {
        mvc.perform(get("/admin/tai-khoan")).andExpect(status().isOk())
                .andExpect(view().name("admin/account/tai-khoan"))
                .andExpect(content().string(containsString("/js/admin/tai-khoan.js")));
        mvc.perform(get("/admin/khach-hang")).andExpect(status().isOk())
                .andExpect(view().name("admin/account/khach-hang"))
                .andExpect(content().string(containsString("/js/admin/khach-hang.js")));
    }
}
