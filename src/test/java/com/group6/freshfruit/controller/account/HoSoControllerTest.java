package com.group6.freshfruit.controller.account;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.dto.account.HoSoDto;
import com.group6.freshfruit.service.account.HoSoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HoSoController.class)
@Import(SecurityConfig.class)
class HoSoControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean HoSoService service;

    @Test
    void guestMustLogInToReadProfile() throws Exception {
        mvc.perform(get("/api/ho-so")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?required"));
    }

    @Test
    void signedInUserReadsOwnProfile() throws Exception {
        when(service.get("a@b.vn")).thenReturn(new HoSoDto(3L, "Nguyễn Văn A", "a@b.vn", "0900000002", null));
        mvc.perform(get("/api/ho-so").with(user("a@b.vn").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ho_ten").value("Nguyễn Văn A"))
                .andExpect(jsonPath("$.email").value("a@b.vn"))
                .andExpect(jsonPath("$.sdt").value("0900000002"));
    }

    @Test
    void signedInUserCanUpdateProfileAndPassword() throws Exception {
        mvc.perform(patch("/api/ho-so").with(user("a@b.vn").roles("CUSTOMER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ho_ten\":\"Nguyễn Văn B\",\"sdt\":\"0900000003\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/mat-khau/doi").with(user("a@b.vn").roles("CUSTOMER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mat_khau_cu\":\"matkhau123\",\"mat_khau_moi\":\"matkhau456\",\"xac_nhan\":\"matkhau456\"}"))
                .andExpect(status().isOk());
    }
}
