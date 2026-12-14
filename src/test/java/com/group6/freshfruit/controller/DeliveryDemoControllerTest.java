package com.group6.freshfruit.controller;

import com.group6.freshfruit.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DeliveryDemoController.class)
@Import(SecurityConfig.class)
class DeliveryDemoControllerTest {
    @Autowired MockMvc mvc;

    @Test
    @org.springframework.security.test.context.support.WithMockUser(roles = {"ADMIN", "SHOP_OWNER", "STAFF", "DELIVERY_STAFF"})
    void demoPagesRenderWithSharedStyleAndFeatureScript() throws Exception {
        String[][] routes = {
            {"/field-staff/giao-hang", "field-staff/delivery/giao-hang", "/js/field-staff/giao-hang.js"},
            {"/khieu-nai", "customer/complaint/khieu-nai", "/js/demo/khieu-nai-danh-gia.js"},
            {"/danh-gia", "customer/review/danh-gia", "/js/demo/khieu-nai-danh-gia.js"},
            {"/staff/giao-hang", "staff/delivery/giao-hang", "/js/staff/giao-hang.js"},
            {"/shop-owner/khieu-nai", "shop-owner/complaint/khieu-nai", "/js/demo/khieu-nai-danh-gia.js"},
            {"/shop-owner/danh-gia", "shop-owner/review/danh-gia", "/js/demo/khieu-nai-danh-gia.js"}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0]))
                .andExpect(status().isOk())
                .andExpect(view().name(route[1]))
                .andExpect(content().string(containsString("/css/main.css")))
                .andExpect(content().string(containsString(route[2])))
                .andExpect(content().string(containsString("id=\"ngocContent\"")));
        }
    }
}
