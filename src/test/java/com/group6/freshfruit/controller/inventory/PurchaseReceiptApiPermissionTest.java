package com.group6.freshfruit.controller.inventory;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.inventory.PurchaseReceiptService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Chủ shop lập phiếu mua và ghi link hợp đồng; nhân viên kho chỉ kiểm chất lượng; vai khác không được gì. */
@WebMvcTest(PurchaseReceiptController.class)
@Import(SecurityConfig.class)
class PurchaseReceiptApiPermissionTest {

    private static final String LINK_URL = "/api/quan-tri/phieu-mua/1/chung-tu";
    private static final String LINK_BODY = "{\"url\":\"https://a.vn/x\"}";
    private static final String CHECK_URL = "/api/quan-tri/phieu-mua/dong/1";
    private static final String CHECK_BODY = "{\"dat\":true}";
    private static final String CREATE_BODY = "{\"ncc_id\":1,\"dong\":[]}";

    @Autowired MockMvc mvc;
    @MockitoBean PurchaseReceiptService service;

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopOwnerCanSaveContractLink() throws Exception {
        mvc.perform(put(LINK_URL).with(csrf()).contentType("application/json").content(LINK_BODY)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = {"STAFF", "WAREHOUSE_STAFF", "CUSTOMER"})
    void othersCannotSaveContractLink() throws Exception {
        mvc.perform(put(LINK_URL).with(csrf()).contentType("application/json").content(LINK_BODY)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotCreateReceipt() throws Exception {
        mvc.perform(post("/api/quan-tri/phieu-mua").with(csrf()).contentType("application/json").content(CREATE_BODY)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCanCheckLine() throws Exception {
        mvc.perform(patch(CHECK_URL).with(csrf()).contentType("application/json").content(CHECK_BODY)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopOwnerCannotCheckLine() throws Exception {
        mvc.perform(patch(CHECK_URL).with(csrf()).contentType("application/json").content(CHECK_BODY)).andExpect(status().isForbidden());
    }
}
