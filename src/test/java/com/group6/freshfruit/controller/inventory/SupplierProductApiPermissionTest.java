package com.group6.freshfruit.controller.inventory;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.inventory.SupplierService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Chỉ chủ shop gắn sản phẩm với nhà cung cấp; nhân viên kho chỉ xem danh sách. */
@WebMvcTest(SupplierController.class)
@Import(SecurityConfig.class)
class SupplierProductApiPermissionTest {

    private static final String LIST_URL = "/api/quan-tri/nha-cung-cap/san-pham";
    private static final String SAVE_URL = "/api/quan-tri/nha-cung-cap/1/san-pham";
    private static final String SAVE_BODY = "{\"san_pham_ids\":[1]}";

    @Autowired MockMvc mvc;
    @MockitoBean SupplierService service;

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopOwnerCanAssignProducts() throws Exception {
        mvc.perform(put(SAVE_URL).with(csrf()).contentType("application/json").content(SAVE_BODY)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = {"STAFF", "WAREHOUSE_STAFF", "CUSTOMER"})
    void othersCannotAssignProducts() throws Exception {
        mvc.perform(put(SAVE_URL).with(csrf()).contentType("application/json").content(SAVE_BODY)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = {"SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF"})
    void shopAndStaffCanListAssignments() throws Exception {
        mvc.perform(get(LIST_URL)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotListAssignments() throws Exception {
        mvc.perform(get(LIST_URL)).andExpect(status().isForbidden());
    }
}
