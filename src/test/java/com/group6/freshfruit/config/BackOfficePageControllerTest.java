package com.group6.freshfruit.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BackOfficePageController.class)
@Import(SecurityConfig.class)
class BackOfficePageControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void knownPageRendersSharedTemplateWithItsMeta() throws Exception {
        mvc.perform(get("/admin/van-hanh/ton-kho"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/van-hanh/trang"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-page=\"bo-ton-kho\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/js/bo-warehouse.js")));
    }

    @Test
    void unknownPageIs404() throws Exception {
        mvc.perform(get("/admin/van-hanh/khong-co")).andExpect(status().isNotFound());
    }
}
