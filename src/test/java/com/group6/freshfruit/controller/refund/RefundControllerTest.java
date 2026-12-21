package com.group6.freshfruit.controller.refund;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import com.group6.freshfruit.config.SecurityConfig;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.group6.freshfruit.controller.delivery.DeliveryDemoController;
import com.group6.freshfruit.service.inventory.ReturnToStockService;
import com.group6.freshfruit.service.refund.RefundService;

@WebMvcTest({RefundController.class,DeliveryDemoController.class}) @Import(SecurityConfig.class)
class RefundControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean RefundService refunds; @MockitoBean ReturnToStockService returns;
    @Test void ownerPageAndFinancialEndpointsAreOwnerOnly()throws Exception{
        mvc.perform(get("/shop-owner/hoan-tien").with(user("owner").roles("SHOP_OWNER"))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("/js/shop-owner/hoan-tien.js")));
        mvc.perform(get("/api/quan-tri/hoan-tien").with(user("owner").roles("SHOP_OWNER"))).andExpect(status().isOk());
        for(String role:List.of("STAFF","WAREHOUSE_STAFF","CUSTOMER","ADMIN","DELIVERY_STAFF")){
            mvc.perform(get("/api/quan-tri/hoan-tien").with(user("other").roles(role))).andExpect(status().isForbidden());
            mvc.perform(post("/api/quan-tri/hoan-tien").with(user("other").roles(role)).with(csrf()).contentType("application/json").content("{\"don_id\":1,\"ly_do\":\"Hoàn đơn\"}")).andExpect(status().isForbidden());
        }
    }
    @Test void refundWritesRequireCsrfAndValidInputs()throws Exception{
        String body="{\"don_id\":1,\"ly_do\":\"Hoàn đơn\"}";
        mvc.perform(post("/api/quan-tri/hoan-tien").with(user("owner").roles("SHOP_OWNER")).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/hoan-tien").with(user("owner").roles("SHOP_OWNER")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isOk());
        for(String invalid:List.of("{}","{\"don_id\":1,\"ly_do\":\" \"}","{\"don_id\":1,\"ly_do\":\"Hoàn\",\"so_tien\":-1}"))mvc.perform(post("/api/quan-tri/hoan-tien").with(user("owner").roles("SHOP_OWNER")).with(csrf()).contentType("application/json").content(invalid)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/quan-tri/hoan-tien/1/xac-nhan").with(user("owner").roles("SHOP_OWNER")).with(csrf()).contentType("application/json").content("{}")).andExpect(status().isBadRequest());
    }
    @Test void warehouseCanReceiveButCannotSeeRefundLedger()throws Exception{
        String body="{\"dong\":[{\"lo_id\":1,\"sku_id\":2,\"thuc_nhan\":1,\"dat\":1}],\"ghi_chu\":\"Đủ hàng\"}";
        for(String role:List.of("STAFF","WAREHOUSE_STAFF","SHOP_OWNER"))mvc.perform(post("/api/quan-tri/van-don/1/nhan-hoan").with(user("staff").roles(role)).with(csrf()).contentType("application/json").content(body)).andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/van-don/1/nhan-hoan").with(user("staff").roles("STAFF")).with(csrf()).contentType("application/json").content(body.replace("\"thuc_nhan\":1","\"thuc_nhan\":1.5"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/quan-tri/van-don/1/nhan-hoan").with(user("driver").roles("DELIVERY_STAFF")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(get("/api/don-hang/1/hoan-tien").with(user("customer").roles("CUSTOMER"))).andExpect(status().isOk());
        verify(refunds).forCustomer(1,"customer");
    }
}
