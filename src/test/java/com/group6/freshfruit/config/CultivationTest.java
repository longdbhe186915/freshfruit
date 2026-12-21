package com.group6.freshfruit.config;

import com.group6.freshfruit.controller.farm.CultivationPageController;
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

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void shopCannotSetFarmCost() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/quan-tri/lo/1").with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/giong-cay/loai-cay").with(csrf())).andExpect(status().isForbidden());
    }

    private void checkHome(String url) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertEquals(url, SecurityConfig.home(auth));
    }

    @Test
    @WithMockUser(roles = "FARM_OWNER")
    void chuVuon() throws Exception {
        checkHome("/farm-owner/mua-vu");
        pages("farm-owner", "field-staff", "mua-vu", "nha-kinh", "giong-cay", "quy-trinh", "su-co", "de-xuat", "lo-thu-hoach");
        mvc.perform(post("/api/quan-tri/mua-vu/1/nhat-ky").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/mua-vu/1/giai-doan/1").with(csrf())).andExpect(status().isForbidden());
        forbidden("/field-staff/mua-vu", "/api/giao-hang");
    }

    @Test
    @WithMockUser(roles = "FIELD_STAFF")
    void nhanVienVuon() throws Exception {
        checkHome("/field-staff/mua-vu");
        mvc.perform(post("/api/quan-tri/giong-cay/loai-cay").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/farm-owner/lo/1/xem-truoc")).andExpect(status().isForbidden());
        forbidden("/api/quan-tri/excel-canh-tac/mua-vu", "/api/quan-tri/giong-cay/san-pham");
        for (String route : java.util.List.of("excel-canh-tac/mua-vu","mua-vu/duyet-nhieu", "su-co/1/xac-nhan", "mua-vu/1/ket-thuc")) {
            mvc.perform(post("/api/quan-tri/" + route).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(get("/field-staff/tinh-trang")).andExpect(status().is3xxRedirection());
        pages("field-staff", "farm-owner", "mua-vu", "nhat-ky", "su-co", "de-xuat", "lo-thu-hoach");
        mvc.perform(post("/api/quan-tri/mua-vu/1/duyet").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/mua-vu/1/nhat-ky")).andExpect(status().isForbidden());
        forbidden("/farm-owner/mua-vu", "/field-staff/giao-hang", "/api/giao-hang", "/api/quan-tri/nha-kinh");
    }

    @Test
    @WithMockUser(roles = "DELIVERY_STAFF")
    void giaoHang() throws Exception {
        checkHome("/field-staff/giao-hang");
        forbidden("/farm-owner/mua-vu", "/field-staff/mua-vu", "/api/quan-tri/mua-vu");
    }

    private void pages(String actor, String other, String... pages) throws Exception {
        mvc.perform(get("/" + actor + "/tien-do")).andExpect(redirectedUrl("/" + actor + "/mua-vu"));
        for (String page : pages) {
            mvc.perform(get("/" + actor + "/" + page)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("/js/" + actor + "/" + page + ".js")))
                    .andExpect(content().string(not(containsString("/" + other + "/mua-vu"))));
        }
    }

    private void forbidden(String... paths) throws Exception {
        for (String path : paths) mvc.perform(get(path)).andExpect(status().isForbidden());
    }
}
