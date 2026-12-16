package com.group6.freshfruit.controller;

import com.group6.freshfruit.config.SecurityConfig;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DeliveryDemoController.class)
@Import(SecurityConfig.class)
class DeliveryDemoControllerTest {
    @Autowired MockMvc mvc;

    @Test
    @WithMockUser(roles = "STAFF")
    void legacyExportLinkOpensUnifiedDeliveryPageAndKeepsOrder() throws Exception {
        mvc.perform(get("/staff/xuat-kho")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/staff/giao-hang"));
        mvc.perform(get("/staff/xuat-kho?don=507")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/staff/giao-hang?don=507"));
        mvc.perform(get("/staff/giao-hang")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"ngocStages\"")))
                .andExpect(content().string(containsString("Xuất kho và giao hàng")))
                .andExpect(content().string(not(containsString("href=\"/staff/xuat-kho\""))));
    }

    @Test
    @WithMockUser(roles = {"ADMIN", "SHOP_OWNER", "STAFF", "DELIVERY_STAFF", "CUSTOMER"})
    void demoPagesRenderWithSharedStyleAndFeatureScript() throws Exception {
        String[][] routes = {
            {"/field-staff/giao-hang", "field-staff/delivery/giao-hang", "/js/field-staff/giao-hang.js"},
            {"/khieu-nai", "customer/complaint/khieu-nai", "/js/shared/khieu-nai.js"},
            {"/staff/giao-hang", "staff/delivery/giao-hang", "/js/shared/giao-hang-quan-ly.js"},
            {"/shop-owner/giao-hang", "shop-owner/delivery/giao-hang", "/js/shared/giao-hang-quan-ly.js"},
            {"/shop-owner/khieu-nai", "shop-owner/complaint/khieu-nai", "/js/shared/khieu-nai.js"}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0]))
                .andExpect(status().isOk())
                .andExpect(view().name(route[1]))
                .andExpect(content().string(containsString("/css/main.css")))
                .andExpect(content().string(containsString(route[2])))
                .andExpect(content().string(containsString("id=\"ngocContent\"")));
        }
        mvc.perform(get("/khieu-nai")).andExpect(content().string(containsString("href=\"/don-hang-cua-toi\"")));
        mvc.perform(get("/field-staff/giao-hang"))
                .andExpect(content().string(containsString("href=\"/field-staff/thong-bao\"")))
                .andExpect(content().string(containsString("action=\"/dang-xuat\"")))
                .andExpect(content().string(not(containsString("href=\"/gio-hang\""))));
    }

    @Test
    void removedProductReviewsAreUnavailableWhileComplaintsStillRender() throws Exception {
        mvc.perform(get("/danh-gia").with(user("customer@test").roles("CUSTOMER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/shop-owner/danh-gia").with(user("owner@test").roles("SHOP_OWNER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/shop-owner/khieu-nai").with(user("owner@test").roles("SHOP_OWNER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/danh-gia"))))
                .andExpect(content().string(containsString("/js/shared/khieu-nai.js")));
        mvc.perform(get("/khieu-nai").with(user("customer@test").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("khieu-nai-danh-gia.js"))));
    }

    @Test
    void shopOwnerAndStaffDeliveryRoutesKeepStrictActorSeparation() throws Exception {
        mvc.perform(get("/shop-owner/giao-hang").with(user("owner@test").roles("SHOP_OWNER")))
                .andExpect(status().isOk())
                .andExpect(view().name("shop-owner/delivery/giao-hang"))
                .andExpect(content().string(containsString("href=\"/shop-owner/giao-hang\"")))
                .andExpect(content().string(containsString("href=\"/shop-owner/don-hang\"")))
                .andExpect(content().string(containsString("/js/shared/giao-hang-quan-ly.js")))
                .andExpect(content().string(containsString("/js/shared/giao-hang-chi-tiet.js")))
                .andExpect(content().string(not(containsString("/staff/"))));
        mvc.perform(get("/staff/giao-hang").with(user("owner@test").roles("SHOP_OWNER")))
                .andExpect(status().isForbidden());

        for (String role : List.of("STAFF", "WAREHOUSE_STAFF")) {
            mvc.perform(get("/staff/giao-hang").with(user("staff@test").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("href=\"/staff/giao-hang\"")))
                    .andExpect(content().string(not(containsString("/shop-owner/"))));
            mvc.perform(get("/shop-owner/giao-hang").with(user("staff@test").roles(role)))
                    .andExpect(status().isForbidden());
        }

        for (String role : List.of("DELIVERY_STAFF", "FIELD_STAFF", "CUSTOMER", "ADMIN", "FARM_OWNER")) {
            mvc.perform(get("/shop-owner/giao-hang").with(user("other@test").roles(role)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/shop-owner/giao-hang")).andExpect(status().is3xxRedirection());
    }
}
