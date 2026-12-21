package com.group6.freshfruit.controller.notification;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.repository.notification.NotificationRepository.ThongBao;
import com.group6.freshfruit.service.notification.NotificationService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
class NotificationControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean NotificationService service;

    @Test
    void guestCannotReadNotifications() throws Exception {
        mvc.perform(get("/api/thong-bao"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?required"));
    }

    @Test
    @WithMockUser(username = "khach@freshfruit.test", roles = "CUSTOMER")
    void signedInUserCanReadAndMarkNotifications() throws Exception {
        var tb = new ThongBao(5L, "order_status", "Đơn đã xác nhận", "Đơn DH001 đã xác nhận.",
                "{\"order_id\":1}", false, null, Instant.parse("2026-12-15T01:00:00Z"));
        when(service.list("khach@freshfruit.test")).thenReturn(List.of(tb));
        when(service.unreadCount("khach@freshfruit.test")).thenReturn(1L);
        when(service.detail(5L, "khach@freshfruit.test")).thenReturn(tb);

        mvc.perform(get("/api/thong-bao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].tieu_de").value("Đơn đã xác nhận"));

        mvc.perform(get("/api/thong-bao/so-chua-doc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.so_chua_doc").value(1));

        mvc.perform(get("/api/thong-bao/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.da_doc").value(false));

        mvc.perform(patch("/api/thong-bao/5/da-doc").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        verify(service).markRead(5L, "khach@freshfruit.test");

        mvc.perform(patch("/api/thong-bao/doc-tat-ca").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        verify(service).markAllRead("khach@freshfruit.test");
    }
}
