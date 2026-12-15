package com.group6.freshfruit.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.group6.freshfruit.config.BaoMatConfig;
import com.group6.freshfruit.service.GiaoHangService;
import com.group6.freshfruit.service.XuatKhoService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(GiaoHangController.class)
@Import(BaoMatConfig.class)
class GiaoHangCodControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GiaoHangService delivery;
    @MockitoBean XuatKhoService export;
    final String url = "/api/giao-hang/1/hoan-tat";
    String body(String amount) {
        return "{\"ket_qua\":\"success\",\"anh\":[\"/uploads/proof.webp\"],\"cod_thu\":" + amount + "}";
    }
    @Test void acceptsExactAmountWithoutLosingDecimals() throws Exception {
        mvc.perform(post(url).with(user("driver@test").roles("DELIVERY_STAFF")).with(csrf())
                .contentType("application/json").content(body("100000.25"))).andExpect(status().isOk());
        verify(delivery).finish(eq(1L), argThat(f -> f.cod_thu().compareTo(new BigDecimal("100000.25")) == 0), eq("driver@test"));
    }
    @Test void invalidAmountsAreRejectedBeforeService() throws Exception {
        for (String amount : List.of("-1", "0.001", "10000000000000", "\"not-money\""))
            mvc.perform(post(url).with(user("driver@test").roles("DELIVERY_STAFF")).with(csrf())
                    .contentType("application/json").content(body(amount))).andExpect(status().isBadRequest());
        verifyNoInteractions(delivery);
    }
    @Test void csrfAndDeliveryRoleAreRequired() throws Exception {
        mvc.perform(post(url).with(user("driver").roles("DELIVERY_STAFF"))
                .contentType("application/json").content(body("100000"))).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user("customer").roles("CUSTOMER")).with(csrf())
                .contentType("application/json").content(body("100000"))).andExpect(status().isForbidden());
        verifyNoInteractions(delivery);
    }
}
