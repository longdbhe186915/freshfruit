package com.group6.freshfruit;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.ui.NgocDemoController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(NgocDemoController.class)
@Import(SecurityConfig.class)
class NgocDemoControllerTest {
    @Autowired MockMvc mvc;

    @Test
    @org.springframework.security.test.context.support.WithMockUser(roles = {"ADMIN", "SHOP_OWNER", "STAFF", "DELIVERY_STAFF"})
    void demoPagesRenderWithSharedStyleAndFeatureScript() throws Exception {
        String[][] routes = {
            {"/field-staff/giao-hang", "field-staff/delivery/giao-hang"},
            {"/khieu-nai", "customer/complaint/khieu-nai"},
            {"/danh-gia", "customer/review/danh-gia"},
            {"/staff/giao-hang", "staff/delivery/giao-hang"},
            {"/shop-owner/khieu-nai", "shop-owner/complaint/khieu-nai"},
            {"/shop-owner/danh-gia", "shop-owner/review/danh-gia"}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0]))
                .andExpect(status().isOk())
                .andExpect(view().name(route[1]))
                .andExpect(content().string(containsString("/css/main.css")))
                .andExpect(content().string(containsString("/js/demo/ngoc.js")))
                .andExpect(content().string(containsString("id=\"ngocContent\"")));
        }
    }
}
