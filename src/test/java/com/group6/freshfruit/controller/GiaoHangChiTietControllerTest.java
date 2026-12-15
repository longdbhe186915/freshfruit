package com.group6.freshfruit.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.group6.freshfruit.config.BaoMatConfig;
import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.service.GiaoHangService;
import com.group6.freshfruit.service.XuatKhoService;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(GiaoHangController.class)
@Import(BaoMatConfig.class)
class GiaoHangChiTietControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GiaoHangService delivery;
    @MockitoBean XuatKhoService export;

    @Test void onlyWarehouseRolesCanReadManagementDetail() throws Exception {
        when(delivery.detailForShop(1L)).thenReturn(Map.of("van_don", Map.of("id", 1L), "lich_su", List.of()));
        for (String role : List.of("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF"))
            mvc.perform(get("/api/quan-tri/van-don/1").with(user("manager").roles(role)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.van_don.id").value(1));
        for (String role : List.of("CUSTOMER", "DELIVERY_STAFF", "FIELD_STAFF", "ADMIN"))
            mvc.perform(get("/api/quan-tri/van-don/1").with(user("other").roles(role))).andExpect(status().isForbidden());
    }

    @Test void deliveryEndpointUsesAuthenticatedIdentityAndReturnsNotFound() throws Exception {
        when(delivery.detailForStaff(2L, "driver@test")).thenThrow(LoiApiException.notFound("Không có vận đơn này."));
        for (String role : List.of("DELIVERY_STAFF", "FIELD_STAFF"))
            mvc.perform(get("/api/giao-hang/2").with(user("driver@test").roles(role)))
                    .andExpect(status().isNotFound());
        verify(delivery, times(2)).detailForStaff(2L, "driver@test");
    }

    @Test void unauthorizedRolesCannotReachDeliveryService() throws Exception {
        for (String role : List.of("CUSTOMER", "SHOP_OWNER", "STAFF", "ADMIN"))
            mvc.perform(get("/api/giao-hang/1").with(user("other").roles(role))).andExpect(status().isForbidden());
        mvc.perform(get("/api/giao-hang/1")).andExpect(status().is3xxRedirection());
        verifyNoInteractions(delivery);
    }
}
