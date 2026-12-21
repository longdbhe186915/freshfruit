package com.group6.freshfruit.controller.order;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.order.OrderService;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.inventory.StockOutService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.group6.freshfruit.controller.delivery.DeliveryController;

/** Mỗi vai chỉ gọi được API của mình: khách không vào API quản trị và giao hàng, nhân viên giao không vào API kho. */
@WebMvcTest({OrderController.class, DeliveryController.class})
@Import(SecurityConfig.class)
class OrderApiPermissionTest {

    @Autowired MockMvc mvc;
    @MockitoBean OrderService orders;
    @MockitoBean StockOutService export;
    @MockitoBean DeliveryService delivery;

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotUseShopOrDeliveryApis() throws Exception {
        mvc.perform(get("/api/quan-tri/don-hang")).andExpect(status().isForbidden());
        mvc.perform(get("/api/giao-hang")).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/don-hang/1/duyet").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/don-hang/1/xuat-kho").with(csrf()).contentType("application/json").content("{}")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "DELIVERY_STAFF")
    void deliveryStaffCannotUseWarehouseApis() throws Exception {
        mvc.perform(get("/api/quan-tri/van-don")).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/van-don/1/phan-cong").with(csrf()).contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/giao-hang")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void warehouseStaffCanShipButNotApprove() throws Exception {
        mvc.perform(get("/api/quan-tri/hang-doi-xuat")).andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/don-hang/1/duyet").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/giao-hang")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotPlaceOrSeeCustomerOrders() throws Exception {
        String don = "{\"dia_chi_id\":1,\"phuong_thuc\":\"cod\",\"khoa_chong_trung\":\"k1\"}";
        mvc.perform(post("/api/don-hang").with(csrf()).contentType("application/json").content(don)).andExpect(status().isForbidden());
        mvc.perform(post("/api/dat-hang/tinh-tam").with(csrf()).contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/don-hang")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCanStillPlaceOrders() throws Exception {
        String don = "{\"dia_chi_id\":1,\"phuong_thuc\":\"cod\",\"khoa_chong_trung\":\"k1\"}";
        mvc.perform(post("/api/don-hang").with(csrf()).contentType("application/json").content(don)).andExpect(status().isOk());
        mvc.perform(get("/api/don-hang")).andExpect(status().isOk());
    }

}
