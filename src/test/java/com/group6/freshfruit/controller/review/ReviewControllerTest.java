package com.group6.freshfruit.controller.review;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.review.ReviewService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.group6.freshfruit.controller.common.ManagementPageController;

@WebMvcTest({ReviewController.class, ManagementPageController.class})
@Import(SecurityConfig.class)
class ReviewControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean ReviewService reviews;

    @Test
    void publicEndpointAllowsGuestAndReturnsNoContactPii() throws Exception {
        when(reviews.publicReviews(20L, 1)).thenReturn(Map.of(
                "diem_trung_binh", new BigDecimal("4.5"),
                "tong_danh_gia", 1L,
                "danh_gia", List.of(Map.of(
                        "id", 1L,
                        "nguoi_danh_gia", "Nguyễn Văn A",
                        "so_sao", 5,
                        "noi_dung", "Tươi ngon",
                        "tao_luc", "2026-12-16T08:00:00.000000Z")),
                "meta", Map.of("trang", 1, "kich_thuoc", 10, "tong", 1L, "tong_trang", 1L)));

        mvc.perform(get("/api/san-pham/20/danh-gia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diem_trung_binh").value(4.5))
                .andExpect(jsonPath("$.danh_gia[0].nguoi_danh_gia").value("Nguyễn Văn A"))
                .andExpect(content().string(not(containsString("email"))))
                .andExpect(content().string(not(containsString("sdt"))));
    }

    @Test
    void guestAndCustomerAreBlockedFromManagementEndpointsAndPage() throws Exception {
        mvc.perform(get("/api/quan-tri/danh-gia"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/quan-tri/danh-gia").with(user("khach@x.vn").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/quan-tri/danh-gia").with(user("staff@x.vn").roles("STAFF")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/danh-gia/5/an").with(csrf())
                .with(user("khach@x.vn").roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ly_do\":\"Spam\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/danh-gia/5/hien").with(csrf())
                .with(user("khach@x.vn").roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/shop-owner/danh-gia").with(user("khach@x.vn").roles("CUSTOMER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(reviews);
    }

    @Test
    void customerRequiresCsrfAndValidPayloadToSubmitReview() throws Exception {
        mvc.perform(post("/api/danh-gia")
                .with(user("khach@x.vn").roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dong_don_id\":10,\"so_sao\":5}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/danh-gia")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dong_don_id\":10,\"so_sao\":5}"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?required"));

        mvc.perform(post("/api/danh-gia")
                .with(csrf())
                .with(user("khach@x.vn").roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dong_don_id\":10,\"so_sao\":\"abc\"}"))
                .andExpect(status().isBadRequest());

        when(reviews.submitReview(eq("khach@x.vn"), any())).thenReturn(Map.of("id", 77L, "so_sao", 5));
        mvc.perform(post("/api/danh-gia")
                .with(csrf())
                .with(user("khach@x.vn").roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dong_don_id\":10,\"so_sao\":5,\"noi_dung\":\"Tươi\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(77));
    }

    @Test
    void shopOwnerCanOpenPageListHideAndUnhideReviews() throws Exception {
        when(reviews.adminReviews(1, 10, "an")).thenReturn(Map.of(
                "danh_gia", List.of(),
                "meta", Map.of("trang", 1, "kich_thuoc", 10, "tong", 0L, "tong_trang", 0L)));
        when(reviews.hideReview(eq(9L), any(), eq("shop@x.vn"))).thenReturn(Map.of("ok", true, "bi_an", true));
        when(reviews.unhideReview(9L, "shop@x.vn")).thenReturn(Map.of("ok", true, "bi_an", false));

        mvc.perform(get("/shop-owner/danh-gia").with(user("shop@x.vn").roles("SHOP_OWNER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đánh giá sản phẩm")))
                .andExpect(content().string(containsString("/js/shop-owner/danh-gia.js")));

        mvc.perform(get("/api/quan-tri/danh-gia?trang=1&kichThuoc=10&trangThai=an")
                .with(user("shop@x.vn").roles("SHOP_OWNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.trang").value(1));

        mvc.perform(post("/api/quan-tri/danh-gia/9/an").with(csrf())
                .with(user("shop@x.vn").roles("SHOP_OWNER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ly_do\":\"Nội dung không hợp lệ\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bi_an").value(true));

        mvc.perform(post("/api/quan-tri/danh-gia/9/hien").with(csrf())
                .with(user("shop@x.vn").roles("SHOP_OWNER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bi_an").value(false));
    }
}
