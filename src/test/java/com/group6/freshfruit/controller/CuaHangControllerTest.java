package com.group6.freshfruit.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.BaoMatConfig;
import com.group6.freshfruit.dto.SanPhamCuaHangDto;
import com.group6.freshfruit.service.SanPhamService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CuaHangController.class)
@Import(BaoMatConfig.class)
class CuaHangControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean SanPhamService products;

    @Test
    void guestCanSearchStorefrontProducts() throws Exception {
        when(products.storefront("tao")).thenReturn(List.of(new SanPhamCuaHangDto(
                1L, "Táo", "Táo giòn", 2L, "Trái cây", "/images/tao.jpg",
                new BigDecimal("35000"), "1 kg", 9L, List.of("autumn"))));
        mvc.perform(get("/api/san-pham").param("tuKhoa", "tao")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ten").value("Táo"));
    }

    @Test
    void guestCanReadStorefrontProduct() throws Exception {
        when(products.storefrontProduct(1L)).thenReturn(new SanPhamCuaHangDto(
                1L, "Táo", "Táo giòn", 2L, "Trái cây", "/images/tao.jpg",
                new BigDecimal("35000"), "1 kg", 9L, List.of("autumn")));
        mvc.perform(get("/api/san-pham/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ten").value("Táo"))
                .andExpect(jsonPath("$.sku_id").value(9));
    }
}
