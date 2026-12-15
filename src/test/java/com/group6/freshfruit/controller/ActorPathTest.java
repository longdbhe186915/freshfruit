package com.group6.freshfruit.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/** Mỗi màn phải nằm dưới URL và thư mục của đúng actor. */
@WebMvcTest({AdminPageController.class, OrderPageController.class, SampleUiController.class,
        ManagementPageController.class})
@Import(SecurityConfig.class)
@WithMockUser(roles = {"ADMIN", "SHOP_OWNER", "STAFF", "DELIVERY_STAFF"})
class ActorPathTest {

    @Autowired
    MockMvc mvc;

    @Test
    void eachActorPageRendersWithItsOwnMenu() throws Exception {
        String[][] routes = {
            {"/shop-owner/tong-quan", "shop-owner/report/tong-quan", "/shop-owner/don-hang"},
            {"/shop-owner/don-hang", "shop-owner/order/don-hang", "/shop-owner/don-hang"},
            {"/shop-owner/khuyen-mai", "shop-owner/voucher/khuyen-mai", "/shop-owner/don-hang"},
            {"/shop-owner/combo", "shop-owner/catalog/combo", "/shop-owner/khuyen-mai"},
            {"/shop-owner/chien-dich", "shop-owner/catalog/chien-dich", "/shop-owner/khuyen-mai"},
            {"/shop-owner/doanh-thu", "shop-owner/report/doanh-thu", "/shop-owner/don-hang"},
            {"/admin/tai-khoan", "admin/account/tai-khoan", "/admin/khach-hang"},
            {"/admin/khach-hang", "admin/account/khach-hang", "/admin/tai-khoan"},
            {"/shop-owner/cau-hinh-ban-hang", "shop-owner/config/cau-hinh-ban-hang", "/shop-owner/khuyen-mai"},
            {"/shop-owner/cau-hinh-diem", "shop-owner/catalog/cau-hinh-diem", "/shop-owner/khuyen-mai"},
            {"/admin/thong-bao", "admin/notification/danh-sach", "/admin/thong-bao"},
            {"/shop-owner/thong-bao", "shop-owner/notification/danh-sach", "/shop-owner/thong-bao"},
            {"/staff/thong-bao", "staff/notification/danh-sach", "/staff/thong-bao"},
            {"/field-staff/thong-bao", "field-staff/notification/danh-sach", "/field-staff/thong-bao"}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0]))
                    .andExpect(status().isOk())
                    .andExpect(view().name(route[1]))
                    .andExpect(content().string(containsString("href=\"" + route[2] + "\"")));
        }
        // Màn ngoại lệ thanh toán đã bỏ: menu chủ shop không còn link, URL cũ không còn trang.
        mvc.perform(get("/shop-owner/don-hang"))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("ngoai-le-thanh-toan"))));
        mvc.perform(get("/shop-owner/ngoai-le-thanh-toan")).andExpect(status().isNotFound());
        mvc.perform(get("/shop-owner/diem-thuong")).andExpect(status().isNotFound());
    }

    @Test
    void backLinksRenderOnStandaloneAndNotificationPages() throws Exception {
        String[][] routes = {
            {"/dat-hang/thanh-cong", "href=\"/don-hang-cua-toi\""},
            {"/thanh-toan/ket-qua", "href=\"/don-hang-cua-toi\""},
            {"/tai-khoan/ho-so", "href=\"/\""},
            {"/diem-thuong", "href=\"/tai-khoan/ho-so\""},
            {"/kho-voucher", "href=\"/\""},
            {"/thong-bao", "href=\"/\""},
            {"/thong-bao/chi-tiet", "href=\"/thong-bao\""},
            {"/admin/thong-bao", "href=\"/admin/tai-khoan\""},
            {"/shop-owner/thong-bao", "href=\"/shop-owner/tong-quan\""},
            {"/shop-owner/doanh-thu", "href=\"/shop-owner/tong-quan\""},
            {"/shop-owner/don-hang", "href=\"?\""},
            {"/staff/thong-bao", "href=\"/staff/tong-quan\""},
            {"/field-staff/thong-bao", "href=\"/field-staff/giao-hang\""}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0]))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(route[1])));
        }
    }
}
