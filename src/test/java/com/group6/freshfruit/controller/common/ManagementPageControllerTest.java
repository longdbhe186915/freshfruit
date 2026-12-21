package com.group6.freshfruit.controller.common;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.SecurityConfig;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ManagementPageController.class)
@Import(SecurityConfig.class)
class ManagementPageControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    @WithMockUser(roles = {"SHOP_OWNER", "STAFF"})
    void everyPageRendersWithItsScript() throws Exception {
        var all = new ArrayList<Map.Entry<String, String>>();
        ManagementPageController.SHOP_OWNER.forEach((p, v) -> all.add(Map.entry("/shop-owner/" + p, v)));
        ManagementPageController.STAFF.forEach((p, v) -> all.add(Map.entry("/staff/" + p, v)));
        for (var page : all) {
            mvc.perform(get(page.getKey()))
                    .andExpect(status().isOk())
                    .andExpect(view().name(page.getValue()))
                    .andExpect(content().string(containsString("/js/shared/bo.js")));
        }
    }

    @Test
    @WithMockUser(roles = {"SHOP_OWNER", "STAFF"})
    void menuShowsOnlyTheRoleOfTheArea() throws Exception {
        mvc.perform(get("/staff/ton-kho"))
                .andExpect(content().string(containsString("/staff/giao-hang")))
                .andExpect(content().string(not(containsString("/staff/xuat-kho"))))
                .andExpect(content().string(not(containsString("/shop-owner/"))));
    }

    @Test
    @WithMockUser(roles = {"SHOP_OWNER", "STAFF"})
    void unknownPageIs404() throws Exception {
        mvc.perform(get("/staff/khong-co")).andExpect(status().isNotFound());
    }

    @Test
    void anonymousIsNotServed() throws Exception {
        mvc.perform(get("/shop-owner/bao-cao")).andExpect(status().is3xxRedirection());
    }
}
