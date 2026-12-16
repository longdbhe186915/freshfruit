package com.group6.freshfruit.controller;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.HarvestService;
import com.group6.freshfruit.service.TraceabilityService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({HarvestController.class, TraceabilityController.class})
@Import(SecurityConfig.class)
class TraceabilityTest {
    @Autowired MockMvc mvc;
    @MockitoBean HarvestService harvest;
    @MockitoBean TraceabilityService trace;
    static final String RECEIVE = "/api/quan-tri/ban-giao/5/nhan-kho";

    @Test
    @WithMockUser(roles = "FARM_OWNER")
    void chuVuonKhongNhanKho() throws Exception {
        mvc.perform(post(RECEIVE).with(csrf()).contentType("application/json").content("{\"received_kg\":5}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(harvest);
    }

    @Test
    @WithMockUser(roles = "FIELD_STAFF", username = "field")
    void nhanVienXacNhanKgDat() throws Exception {
        mvc.perform(post(RECEIVE).with(csrf()).contentType("application/json").content("{\"received_kg\":5}"))
                .andExpect(status().isOk());
        verify(harvest).receive(5, new BigDecimal("5"), "field", null);
        mvc.perform(post(RECEIVE).with(csrf()).contentType("application/json").content("{\"received_kg\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/quan-tri/lo/1/qr").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "buyer", roles = "CUSTOMER")
    void chiChuDonThayMinhChungGiao() throws Exception {
        when(trace.find("abc")).thenReturn(Optional.of(Map.of("handed", LocalDate.now(), "journal", List.of(),
                "received", LocalDate.now(), "harvested_on", LocalDate.now(), "harvest_photos", List.of("/uploads/fruit.jpg"))));
        when(trace.deliveries("abc", "buyer")).thenReturn(List.of(Map.of("order_no", "ORDER-1", "delivered", true,
                "dispatched", true, "photos", List.of("/uploads/proof.jpg"))));
        mvc.perform(get("/truy-xuat/abc")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/uploads/fruit.jpg")))
                .andExpect(content().string(containsString("/uploads/proof.jpg")));
        mvc.perform(get("/api/truy-xuat/abc")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("proof.jpg"))));
    }

    @Test
    void khachQuetMa() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 10);
        when(trace.find("abc")).thenReturn(Optional.of(Map.of("variety_name", "Dưa lưới", "seed_source", new com.group6.freshfruit.dto.FarmRequest.NguonGiong("Vườn A", "Đà Lạt", "LG-01", day), "handed", day,
                "harvested_on", day, "expires_on", day.plusDays(5),
                "journal", List.of(Map.of("day", day, "stage", "Nuôi quả", "activities", "Tưới nước")))));
        mvc.perform(get("/truy-xuat/abc")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tưới nước")))
                .andExpect(content().string(containsString("LG-01")))
                .andExpect(content().string(containsString("Dưa lưới")));
        mvc.perform(get("/truy-xuat/hidden")).andExpect(status().isNotFound());
        verify(trace, never()).deliveries(anyString(), anyString());
    }
}
