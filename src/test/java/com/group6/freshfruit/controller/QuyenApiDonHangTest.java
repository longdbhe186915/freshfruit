package com.group6.freshfruit.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.BaoMatConfig;
import com.group6.freshfruit.service.DonHangService;
import com.group6.freshfruit.service.GiaoHangService;
import com.group6.freshfruit.service.XuatKhoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Mỗi vai chỉ gọi được API của mình: khách không vào API quản trị và giao hàng, nhân viên giao không vào API kho. */
@WebMvcTest({DonHangController.class, GiaoHangController.class})
@Import(BaoMatConfig.class)
class QuyenApiDonHangTest {

    @Autowired MockMvc mvc;
    @MockitoBean DonHangService orders;
    @MockitoBean XuatKhoService export;
    @MockitoBean GiaoHangService delivery;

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

}
