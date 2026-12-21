package com.group6.freshfruit.controller.inventory;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.inventory.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Chủ shop đặt ngưỡng cảnh báo tồn thấp nhưng không lập phiếu kho; nhân viên ngược lại. */
@WebMvcTest(InventoryController.class)
@Import(SecurityConfig.class)
class InventoryApiPermissionTest {

    private static final String THRESHOLD_URL = "/api/quan-tri/ton-kho/san-pham/1/nguong";

    @Autowired MockMvc mvc;
    @MockitoBean InventoryService service;

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopOwnerSetsThresholdAndGetsJson() throws Exception {
        mvc.perform(put(THRESHOLD_URL).with(csrf()).contentType("application/json").content("{\"nguong_kg\":0.5}"))
                .andExpect(status().isOk()).andExpect(content().json("{\"ok\":true}"));
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopOwnerCanClearThreshold() throws Exception {
        mvc.perform(put(THRESHOLD_URL).with(csrf()).contentType("application/json").content("{\"nguong_kg\":null}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void thresholdBelowOneGramIsRejected() throws Exception {
        mvc.perform(put(THRESHOLD_URL).with(csrf()).contentType("application/json").content("{\"nguong_kg\":0.0001}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = {"STAFF", "WAREHOUSE_STAFF"})
    void staffCannotSetThreshold() throws Exception {
        mvc.perform(put(THRESHOLD_URL).with(csrf()).contentType("application/json").content("{\"nguong_kg\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopOwnerCannotCreateStockSlip() throws Exception {
        mvc.perform(post("/api/quan-tri/phieu-kho").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopOwnerGetsProductDetailWithMoney() throws Exception {
        mvc.perform(get("/api/quan-tri/ton-kho/san-pham/1/chi-tiet")).andExpect(status().isOk());
        verify(service).productDetail(1L, true);
    }

    @Test
    @WithMockUser(roles = {"STAFF", "WAREHOUSE_STAFF"})
    void staffGetsProductDetailWithoutMoney() throws Exception {
        mvc.perform(get("/api/quan-tri/ton-kho/san-pham/1/chi-tiet")).andExpect(status().isOk());
        verify(service).productDetail(1L, false);
    }
}
