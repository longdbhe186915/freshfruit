package com.group6.freshfruit;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.ui.AdminPageController;
import com.group6.freshfruit.ui.MockUiController;
import com.group6.freshfruit.ui.OrderPageController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/** Mỗi màn phải nằm dưới URL và thư mục của đúng actor. */
@WebMvcTest({AdminPageController.class, OrderPageController.class, MockUiController.class})
@Import(SecurityConfig.class)
@WithMockUser(roles = {"ADMIN", "SHOP_OWNER"})
class ActorRoutesTest {

    @Autowired
    MockMvc mvc;

    @Test
    void eachActorPageRendersWithItsOwnMenu() throws Exception {
        String[][] routes = {
            {"/shop-owner/tong-quan", "shop-owner/report/tong-quan", "/shop-owner/don-hang"},
            {"/shop-owner/don-hang", "shop-owner/order/don-hang", "/shop-owner/don-hang"},
            {"/shop-owner/ngoai-le-thanh-toan", "shop-owner/payment/ngoai-le-thanh-toan", "/shop-owner/don-hang"},
            {"/shop-owner/khuyen-mai", "shop-owner/voucher/khuyen-mai", "/shop-owner/don-hang"},
            {"/shop-owner/doanh-thu", "shop-owner/report/doanh-thu", "/shop-owner/don-hang"},
            {"/admin/tai-khoan", "admin/account/tai-khoan", "/admin/khach-hang"},
            {"/admin/khach-hang", "admin/account/khach-hang", "/admin/tai-khoan"},
            {"/admin/cau-hinh-ban-hang", "admin/config/cau-hinh-ban-hang", "/admin/tai-khoan"}
        };
        for (String[] route : routes) {
            mvc.perform(get(route[0]))
                    .andExpect(status().isOk())
                    .andExpect(view().name(route[1]))
                    .andExpect(content().string(containsString("href=\"" + route[2] + "\"")));
        }
    }
}
