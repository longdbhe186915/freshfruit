package com.group6.freshfruit.controller.promotion;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.promotion.VoucherService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CustomerVoucherController.class)
@Import(SecurityConfig.class)
class CustomerVoucherControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean VoucherService service;

    @Test
    void guestXemDuocVoucherCongKhaiNhungKhongVaoKhoRieng() throws Exception {
        when(service.dangPhatCongKhai()).thenReturn(List.of(Map.of("id", 7L, "code", "FRESH10")));
        mvc.perform(get("/api/voucher/cong-khai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("FRESH10"));

        mvc.perform(get("/api/voucher"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?required"));
    }

    @Test
    @WithMockUser(username = "khach@freshfruit.test", roles = "CUSTOMER")
    void khachDangNhapXemVaLuuDuocVoucherCongKhai() throws Exception {
        when(service.userId("khach@freshfruit.test")).thenReturn(5L);
        when(service.dangPhat(5L)).thenReturn(List.of(Map.of("id", 7L, "code", "FRESH10", "da_luu", 1)));

        mvc.perform(get("/api/voucher"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("FRESH10"))
                .andExpect(jsonPath("$[0].da_luu").value(1));

        mvc.perform(post("/api/voucher/7/luu").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        verify(service).luu(5L, 7L);
    }
}
