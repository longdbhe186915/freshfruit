package com.group6.freshfruit.config;

import com.group6.freshfruit.controller.CultivationPageController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CultivationPageController.class)
@Import(SecurityConfig.class)
class CultivationTest {
    @Autowired MockMvc mvc;

    private void checkHome(String url) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertEquals(url, SecurityConfig.home(auth));
    }

    @Test
    @WithMockUser(roles = "FARM_OWNER")
    void chuVuon() throws Exception {
        checkHome("/farm-owner/tien-do");
        pages("farm-owner", "field-staff", "tien-do", "mua-vu", "nha-kinh", "giong-cay", "quy-trinh", "su-co", "de-xuat", "lo-thu-hoach");
        mvc.perform(post("/api/quan-tri/mua-vu/1/nhat-ky").with(csrf())).andExpect(status().isForbidden());
        forbidden("/field-staff/tien-do", "/api/giao-hang");
    }

    @Test
    @WithMockUser(roles = "FIELD_STAFF")
    void nhanVienVuon() throws Exception {
        checkHome("/field-staff/tien-do");
        pages("field-staff", "farm-owner", "tien-do", "mua-vu", "nhat-ky", "tinh-trang", "su-co", "de-xuat", "lo-thu-hoach");
        mvc.perform(post("/api/quan-tri/mua-vu/1/duyet").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/mua-vu/1/nhat-ky")).andExpect(status().isForbidden());
        forbidden("/farm-owner/mua-vu", "/field-staff/giao-hang", "/api/giao-hang", "/api/quan-tri/nha-kinh");
    }

    @Test
    @WithMockUser(roles = "DELIVERY_STAFF")
    void giaoHang() throws Exception {
        checkHome("/field-staff/giao-hang");
        forbidden("/farm-owner/tien-do", "/field-staff/tien-do", "/api/quan-tri/mua-vu");
    }

    private void pages(String actor, String other, String... pages) throws Exception {
        for (String page : pages) {
            mvc.perform(get("/" + actor + "/" + page)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("/js/" + actor + "/" + page + ".js")))
                    .andExpect(content().string(not(containsString("/" + other + "/tien-do"))));
        }
    }

    private void forbidden(String... paths) throws Exception {
        for (String path : paths) mvc.perform(get(path)).andExpect(status().isForbidden());
    }
}
