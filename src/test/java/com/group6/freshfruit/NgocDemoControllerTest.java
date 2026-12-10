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
    void demoPagesRenderWithSharedStyleAndFeatureScript() throws Exception {
        String[][] routes = {
            {"/giao-hang", "shop/giao-hang"},
            {"/khieu-nai", "shop/khieu-nai"},
            {"/danh-gia", "shop/danh-gia"},
            {"/admin/giao-hang", "admin/giao-hang"},
            {"/admin/khieu-nai", "admin/khieu-nai"},
            {"/admin/danh-gia", "admin/danh-gia"}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0]))
                .andExpect(status().isOk())
                .andExpect(view().name(route[1]))
                .andExpect(content().string(containsString("/css/main.css")))
                .andExpect(content().string(containsString("/js/ngoc.js")))
                .andExpect(content().string(containsString("id=\"ngocContent\"")));
        }
    }
}
