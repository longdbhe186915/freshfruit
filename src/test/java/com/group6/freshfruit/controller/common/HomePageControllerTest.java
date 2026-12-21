package com.group6.freshfruit.controller.common;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HomePageController.class)
@Import(SecurityConfig.class)
class HomePageControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void signedInUserSeesHomePage() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("guest/home/index"))
                .andExpect(content().string(containsString("href=\"/thong-bao\"")))
                .andExpect(content().string(stringContainsInOrder("header-notifications", "admin-icons.svg#bell",
                        "data-noti-count", "dropdown header-account")))
                .andExpect(content().string(not(containsString("role=\"menuitem\">Thông báo"))))
                .andExpect(content().string(not(containsString("Giờ nhận đơn"))))
                .andExpect(content().string(containsString("data-combo-list")))
                .andExpect(content().string(containsString("/js/customer/combo-cong-khai.js")));
        mvc.perform(get("/combo/19")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-combo-detail=\"19\"")))
                .andExpect(content().string(containsString("/js/customer/combo-cong-khai.js")));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void checkoutUsesAddressPicker() throws Exception {
        mvc.perform(get("/thanh-toan")).andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("id=\"addrProvince\"", "id=\"addrWard\"", "id=\"addrLine\"")))
                .andExpect(content().string(containsString("placeholder=\"Số nhà- đường\"")))
                .andExpect(content().string(not(containsString("addrLineHint"))))
                .andExpect(content().string(containsString("/js/customer/dia-chi.js")))
                .andExpect(content().string(not(containsString("id=\"addrZone\""))));
    }

    @Test
    void guestSeesProductsWithLoginLink() throws Exception {
        for (String url : new String[] {"/", "/san-pham", "/san-pham/1", "/combo/19"}) {
            mvc.perform(get(url)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("href=\"/dang-nhap\"")))
                    .andExpect(content().string(containsString("id=\"loginModal\"")))
                    .andExpect(content().string(not(containsString("header-notifications"))))
                    .andExpect(content().string(not(containsString("/dang-xuat"))));
        }
        mvc.perform(get("/san-pham/1")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-product-id=\"1\"")))
                .andExpect(content().string(stringContainsInOrder("id=\"detailName\"", "id=\"detailDesc\" class=\"product-description\">", "id=\"detailPrice\"")))
                .andExpect(content().string(containsString("/js/demo/cua-hang.js")));
    }

    @Test
    void anonymousMustLogInFirst() throws Exception {
        for (String url : new String[] {"/thanh-toan", "/admin/tai-khoan", "/field-staff/giao-hang"}) {
            mvc.perform(get(url)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/?required"));
        }
    }

    /** SPEC feat-dat-hang 2.2: khách chưa đăng nhập dùng giỏ tạm, nên mở được trang giỏ. */
    @Test
    void anonymousCanOpenCart() throws Exception {
        mvc.perform(get("/gio-hang")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerPagesRenderBackLinks() throws Exception {
        String[][] routes = {
            {"/san-pham", "href=\"/\""},
            {"/san-pham/1", "href=\"/san-pham\""},
            {"/gio-hang", "href=\"/san-pham\""},
            {"/thanh-toan", "href=\"/gio-hang\""},
            {"/don-hang-cua-toi", "href=\"/\""}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0])).andExpect(status().isOk())
                    .andExpect(content().string(containsString(route[1])));
        }
    }

    @Test
    void homeAndSharedPagesRenderUpdatedHeroAndFooter() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tươi ngon mỗi ngày.")))
                .andExpect(content().string(containsString("Chọn vị bạn yêu.")))
                .andExpect(content().string(containsString("href=\"#home-categories\"")))
                .andExpect(content().string(not(containsString("data-hero-spotlight"))))
                .andExpect(content().string(not(containsString("data-home-metric-products"))));

        for (String url : new String[] {"/", "/san-pham", "/gio-hang"}) {
            mvc.perform(get(url)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Hỗ trợ mua hàng")))
                    .andExpect(content().string(containsString("Thông tin cửa hàng")))
                    .andExpect(content().string(not(containsString("Giờ nhận đơn"))))
                    .andExpect(content().string(not(containsString("data-footer-store-hours"))))
                    .andExpect(content().string(containsString("/images/catalog/credits.html")))
                    .andExpect(content().string(not(containsString("href=\"#\""))))
                    .andExpect(content().string(not(containsString("<h4>Tài khoản</h4>"))));
        }
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotOpenStaffAreas() throws Exception {
        for (String url : new String[] {"/admin/tai-khoan", "/shop-owner/don-hang", "/staff/ton-kho", "/field-staff/giao-hang"}) {
            mvc.perform(get(url)).andExpect(status().isForbidden());
        }
    }
}
