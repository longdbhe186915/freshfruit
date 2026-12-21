package com.group6.freshfruit.service.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.review.CreateReviewRequest;
import com.group6.freshfruit.dto.inventory.ReasonRequest;
import com.group6.freshfruit.repository.review.ReviewRepository;
import com.group6.freshfruit.repository.review.ReviewRepository.OrderItemEligibility;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

class ReviewServiceTest {

    private static final String CUSTOMER_EMAIL = "khach@freshfruit.vn";
    private static final String OWNER_EMAIL = "shop@freshfruit.vn";

    private ReviewRepository repo;
    private UserRepository people;
    private ReviewService service;

    @BeforeEach
    void setUp() {
        repo = mock(ReviewRepository.class);
        people = mock(UserRepository.class);
        service = new ReviewService(repo, people);
        when(people.userId(CUSTOMER_EMAIL)).thenReturn(Optional.of(7L));
        when(people.userId(OWNER_EMAIL)).thenReturn(Optional.of(1L));
    }

    @Test
    void completedOwnerCanSubmitValidReviewAndTrimsContent() {
        when(repo.findOrderItem(100L)).thenReturn(Optional.of(
                new OrderItemEligibility(100L, 50L, 10L, null, 20L, 7L, "completed")));
        when(repo.existsForOrderProduct(50L, 20L)).thenReturn(false);
        when(repo.insertReview(100L, 50L, 20L, 7L, 5, "Táo giòn ngọt"))
                .thenReturn(Map.of("id", 900L, "dong_don_id", 100L, "product_id", 20L, "so_sao", 5,
                        "noi_dung", "Táo giòn ngọt", "tao_luc", "2026-12-16T10:00:00.000000Z"));

        var res = service.submitReview(CUSTOMER_EMAIL,
                new CreateReviewRequest(100L, BigDecimal.valueOf(5), "   Táo giòn ngọt   "));

        assertEquals(900L, res.get("id"));
        assertEquals("Táo giòn ngọt", res.get("noi_dung"));
        verify(repo).insertReview(100L, 50L, 20L, 7L, 5, "Táo giòn ngọt");
    }

    @Test
    void blankOptionalContentIsStoredAsEmptyString() {
        when(repo.findOrderItem(101L)).thenReturn(Optional.of(
                new OrderItemEligibility(101L, 50L, 10L, null, 20L, 7L, "completed")));
        when(repo.existsForOrderProduct(50L, 20L)).thenReturn(false);
        when(repo.insertReview(101L, 50L, 20L, 7L, 4, ""))
                .thenReturn(Map.of("id", 901L, "so_sao", 4, "noi_dung", ""));

        var res = service.submitReview(CUSTOMER_EMAIL,
                new CreateReviewRequest(101L, BigDecimal.valueOf(4), "   "));

        assertEquals("", res.get("noi_dung"));
        verify(repo).insertReview(101L, 50L, 20L, 7L, 4, "");
    }

    @Test
    void nonCompletedWrongOwnerAndComboItemsAreRejected() {
        when(repo.findOrderItem(10L)).thenReturn(Optional.of(
                new OrderItemEligibility(10L, 50L, 10L, null, 20L, 7L, "delivered")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.submitReview(CUSTOMER_EMAIL, new CreateReviewRequest(10L, BigDecimal.valueOf(5), "Ok"))).status());

        when(repo.findOrderItem(11L)).thenReturn(Optional.of(
                new OrderItemEligibility(11L, 51L, 10L, null, 20L, 99L, "completed")));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> service.submitReview(CUSTOMER_EMAIL, new CreateReviewRequest(11L, BigDecimal.valueOf(5), "Ok"))).status());

        when(repo.findOrderItem(12L)).thenReturn(Optional.of(
                new OrderItemEligibility(12L, 52L, null, 3L, null, 7L, "completed")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.submitReview(CUSTOMER_EMAIL, new CreateReviewRequest(12L, BigDecimal.valueOf(5), "Ok"))).status());

        verify(repo, never()).insertReview(anyLong(), anyLong(), anyLong(), anyLong(), anyInt(), anyString());
    }

    @Test
    void invalidRatingsAndOver500TrimmedCharsAreRejected() {
        for (BigDecimal bad : List.of(BigDecimal.ZERO, BigDecimal.valueOf(6), new BigDecimal("4.5"), new BigDecimal("3.2"))) {
            ApiException ex = assertThrows(ApiException.class,
                    () -> service.submitReview(CUSTOMER_EMAIL, new CreateReviewRequest(100L, bad, "Ok")));
            assertEquals(HttpStatus.BAD_REQUEST, ex.status());
            assertEquals("so_sao", ex.field());
        }

        String tooLong = "a".repeat(501);
        ApiException lenEx = assertThrows(ApiException.class,
                () -> service.submitReview(CUSTOMER_EMAIL, new CreateReviewRequest(100L, BigDecimal.valueOf(5), tooLong)));
        assertEquals(HttpStatus.BAD_REQUEST, lenEx.status());
        assertEquals("noi_dung", lenEx.field());

        String exact500WithSpaces = "   " + "a".repeat(500) + "   ";
        when(repo.findOrderItem(100L)).thenReturn(Optional.of(
                new OrderItemEligibility(100L, 50L, 10L, null, 20L, 7L, "completed")));
        when(repo.existsForOrderProduct(50L, 20L)).thenReturn(false);
        when(repo.insertReview(100L, 50L, 20L, 7L, 5, "a".repeat(500))).thenReturn(Map.of("id", 902L));
        assertEquals(902L, service.submitReview(CUSTOMER_EMAIL,
                new CreateReviewRequest(100L, BigDecimal.valueOf(5), exact500WithSpaces)).get("id"));
    }

    @Test
    void duplicateSameProductInOrderBlockedEvenAcrossVariantsWhileDifferentOrderAllowed() {
        when(repo.findOrderItem(102L)).thenReturn(Optional.of(
                new OrderItemEligibility(102L, 50L, 11L, null, 20L, 7L, "completed")));
        when(repo.existsForOrderProduct(50L, 20L)).thenReturn(true);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.submitReview(CUSTOMER_EMAIL, new CreateReviewRequest(102L, BigDecimal.valueOf(5), "Lần 2 cùng đơn"))).status());

        // Đánh giá đồng thời vượt qua existsForOrderProduct -> DB UNIQUE ném DuplicateKeyException -> trả 409.
        when(repo.existsForOrderProduct(50L, 20L)).thenReturn(false);
        when(repo.insertReview(102L, 50L, 20L, 7L, 5, "Đua"))
                .thenThrow(new DuplicateKeyException("uq_reviews_order_product"));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.submitReview(CUSTOMER_EMAIL, new CreateReviewRequest(102L, BigDecimal.valueOf(5), "Đua"))).status());

        // Mua lại chính sản phẩm 20 ở đơn 60 hoàn tất -> được phép đánh giá.
        when(repo.findOrderItem(200L)).thenReturn(Optional.of(
                new OrderItemEligibility(200L, 60L, 10L, null, 20L, 7L, "completed")));
        when(repo.existsForOrderProduct(60L, 20L)).thenReturn(false);
        when(repo.insertReview(200L, 60L, 20L, 7L, 4, "Mua lại vẫn ngon"))
                .thenReturn(Map.of("id", 903L));
        assertEquals(903L, service.submitReview(CUSTOMER_EMAIL,
                new CreateReviewRequest(200L, BigDecimal.valueOf(4), "Mua lại vẫn ngon")).get("id"));
    }

    @Test
    void hideRequiresTrimmedReasonAndUpdatesVisibilityWithUnhide() {
        for (String blank : new String[]{null, "", "   "}) {
            ApiException ex = assertThrows(ApiException.class,
                    () -> service.hideReview(5L, new ReasonRequest(blank), OWNER_EMAIL));
            assertEquals(HttpStatus.BAD_REQUEST, ex.status());
            assertEquals("ly_do", ex.field());
        }
        ApiException longEx = assertThrows(ApiException.class,
                () -> service.hideReview(5L, new ReasonRequest("x".repeat(501)), OWNER_EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, longEx.status());

        when(repo.findHiddenState(5L)).thenReturn(Optional.of(false));
        when(repo.hide(5L, "Từ ngữ không phù hợp", 1L)).thenReturn(1);
        var hidden = service.hideReview(5L, new ReasonRequest("  Từ ngữ không phù hợp  "), OWNER_EMAIL);
        assertEquals(true, hidden.get("bi_an"));
        verify(repo).hide(5L, "Từ ngữ không phù hợp", 1L);

        when(repo.findHiddenState(5L)).thenReturn(Optional.of(true));
        when(repo.unhide(5L, 1L)).thenReturn(1);
        var visible = service.unhideReview(5L, OWNER_EMAIL);
        assertEquals(false, visible.get("bi_an"));
        verify(repo).unhide(5L, 1L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void publicSummaryHandlesEmptyZeroAndRoundsVisibleAverageWithPagination() {
        when(repo.productExists(20L)).thenReturn(true);

        when(repo.publicSummary(20L)).thenReturn(Map.of("tong_danh_gia", 0L));
        var empty = service.publicReviews(20L, 1);
        assertNull(empty.get("diem_trung_binh"));
        assertEquals(0L, empty.get("tong_danh_gia"));
        assertEquals(List.of(), empty.get("danh_gia"));

        Map<String, Object> avgRow = new HashMap<>();
        avgRow.put("tong_danh_gia", 12L);
        avgRow.put("diem_trung_binh", new BigDecimal("4.35"));
        when(repo.publicSummary(20L)).thenReturn(avgRow);
        when(repo.publicPage(20L, 10, 10)).thenReturn(List.of(Map.of("id", 1L, "so_sao", 5)));

        var page2 = service.publicReviews(20L, 2);
        assertEquals(new BigDecimal("4.4"), page2.get("diem_trung_binh"));
        assertEquals(12L, page2.get("tong_danh_gia"));
        var meta = (Map<String, Object>) page2.get("meta");
        assertEquals(2, meta.get("trang"));
        assertEquals(10, meta.get("kich_thuoc"));
        assertEquals(2L, meta.get("tong_trang"));
    }

    @Test
    void orderDetailAnnotatesMultipleVariantsOfReviewedProductAndSkipsComboOrDelivered() {
        Map<String, Object> retailReviewedA = new HashMap<>(Map.of("id", 1L, "variant_id", 10L, "product_id", 20L));
        Map<String, Object> retailReviewedB = new HashMap<>(Map.of("id", 2L, "variant_id", 11L, "product_id", 20L));
        Map<String, Object> retailOpen = new HashMap<>(Map.of("id", 3L, "variant_id", 12L, "product_id", 30L));
        Map<String, Object> comboRow = new HashMap<>(Map.of("id", 4L, "combo_id", 9L));
        when(repo.reviewedProductIdsByOrder(50L)).thenReturn(Set.of(20L));

        service.ganTrangThaiChoDonHang(50L, "completed", List.of(retailReviewedA, retailReviewedB, retailOpen, comboRow));

        assertTrue((Boolean) retailReviewedA.get("da_danh_gia"));
        assertFalse((Boolean) retailReviewedA.get("co_the_danh_gia"));
        assertTrue((Boolean) retailReviewedB.get("da_danh_gia"));
        assertFalse((Boolean) retailReviewedB.get("co_the_danh_gia"));
        assertFalse((Boolean) retailOpen.get("da_danh_gia"));
        assertTrue((Boolean) retailOpen.get("co_the_danh_gia"));
        assertFalse((Boolean) comboRow.get("da_danh_gia"));
        assertFalse((Boolean) comboRow.get("co_the_danh_gia"));

        service.ganTrangThaiChoDonHang(50L, "delivered", List.of(retailOpen));
        assertFalse((Boolean) retailOpen.get("co_the_danh_gia"));
    }
}
