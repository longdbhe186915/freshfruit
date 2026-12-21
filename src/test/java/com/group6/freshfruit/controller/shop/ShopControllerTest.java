package com.group6.freshfruit.controller.shop;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.dto.common.HomePageDto.CategorySummary;
import com.group6.freshfruit.dto.promotion.Promotion;
import com.group6.freshfruit.dto.shop.ShopProductDto;
import com.group6.freshfruit.dto.shop.ShopProductDto.VariantDto;
import com.group6.freshfruit.service.catalog.ProductService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ShopController.class)
@Import(SecurityConfig.class)
class ShopControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean ProductService products;

    @Test
    void guestCanLoadHomeCategoriesAndFeaturedProductsWithoutStoreHours() throws Exception {
        var featured = new ShopProductDto(
                1L, "Dâu tây", "Tươi", 2L, "Trái cây", "/images/dau.jpg",
                new BigDecimal("150000"), "500 g", 9L, List.of("spring"), 8L,
                List.of(new VariantDto(9L, "500 g", new BigDecimal("150000"), 8L, java.time.LocalDate.of(2027, 1, 3),
                        new BigDecimal("180000"), java.time.Instant.parse("2030-01-01T00:00:00Z"), null),
                        new VariantDto(10L, "1 kg", new BigDecimal("280000"), 0L, null, null, null,
                                new Promotion(BigDecimal.valueOf(20000), LocalDateTime.parse("2030-01-01T09:00"),
                                        LocalDateTime.parse("2030-01-01T11:00"), 12L))));
        when(products.storefront(null)).thenReturn(List.of(featured));
        when(products.homepageCategories(any())).thenReturn(List.of(new CategorySummary(2L, "Trái cây", "/images/dau.jpg", 1)));
        when(products.featuredProducts(any(), any(), anyInt())).thenReturn(List.of(featured));

        mvc.perform(get("/api/trang-chu")).andExpect(status().isOk())
                .andExpect(jsonPath("$.cua_hang").doesNotExist())
                .andExpect(jsonPath("$.khuyen_mai_sap_dien_ra.length()").value(1))
                .andExpect(jsonPath("$.khuyen_mai_sap_dien_ra[0].sku_id").value(10))
                .andExpect(jsonPath("$.khuyen_mai_sap_dien_ra[0].gia").value(280000))
                .andExpect(jsonPath("$.khuyen_mai_sap_dien_ra[0].gia_du_kien").value(260000))
                .andExpect(jsonPath("$.khuyen_mai_sap_dien_ra[0].bat_dau").value("2030-01-01T02:00:00Z"))
                .andExpect(jsonPath("$.khuyen_mai_sap_dien_ra[0].han_gan_nhat").doesNotExist())
                .andExpect(jsonPath("$.san_pham[0].bien_the[1].upcoming").doesNotExist())
                .andExpect(jsonPath("$.khuyen_mai[0].bien_the[0].gia_goc").value(180000))
                .andExpect(jsonPath("$.khuyen_mai[0].bien_the[0].gia").value(150000))
                .andExpect(jsonPath("$.khuyen_mai[0].bien_the[0].ket_thuc_khuyen_mai").value("2030-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.danh_muc[0].ten").value("Trái cây"))
                .andExpect(jsonPath("$.san_pham[0].ton_kha_dung").value(8))
                .andExpect(jsonPath("$.san_pham[0].het_hang").value(false))
                .andExpect(jsonPath("$.san_pham[0].bien_the[0].so_luong_con_ban").value(8))
                .andExpect(jsonPath("$.san_pham[0].bien_the[0].han_gan_nhat").value("2027-01-03"))
                .andExpect(jsonPath("$.san_pham[0].bien_the[1].ton_kha_dung").value(0));

        when(products.featuredProducts(any(), any(), org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.isNull(), anyInt())).thenReturn(List.of(featured));
        mvc.perform(get("/api/trang-chu").param("danhMucId", "2")).andExpect(status().isOk())
                .andExpect(jsonPath("$.san_pham[0].id").value(1));
    }

    @Test
    void guestCanSearchStorefrontProducts() throws Exception {
        when(products.storefront("tao")).thenReturn(List.of(new ShopProductDto(
                1L, "Táo", "Táo giòn", 2L, "Trái cây", "/images/tao.jpg",
                new BigDecimal("35000"), "1 kg", 9L, List.of("autumn"))));
        mvc.perform(get("/api/san-pham").param("tuKhoa", "tao")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ten").value("Táo"));
    }

    @Test
    void guestCanReadStorefrontProduct() throws Exception {
        when(products.storefrontProduct(1L)).thenReturn(new ShopProductDto(
                1L, "Táo", "Táo giòn", 2L, "Trái cây", "/images/tao.jpg",
                new BigDecimal("35000"), "1 kg", 9L, List.of("autumn")));
        mvc.perform(get("/api/san-pham/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ten").value("Táo"))
                .andExpect(jsonPath("$.mo_ta").value("Táo giòn"))
                .andExpect(jsonPath("$.anh").value("/images/tao.jpg"))
                .andExpect(jsonPath("$.sku_id").value(9));
    }
}
