package com.group6.freshfruit.service.complaint;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

/** Unit tests for complaint window evaluation branches shared with customer order detail. */
class KhieuNaiWindowTest {

    private static Map<String, Object> orderRow(String status, Integer hours, String deliveredAt, String deadline, Object inWindow) {
        var row = new LinkedHashMap<String, Object>();
        row.put("trang_thai", status);
        row.put("so_gio", hours);
        row.put("giao_thanh_cong_luc", deliveredAt);
        row.put("han_khieu_nai", deadline);
        row.put("hien_tai_luc", "2026-12-16T06:15:00.000000Z");
        row.put("du_dieu_kien", inWindow);
        return row;
    }

    @Test
    void undeliveredOrderShowsConfiguredHoursWithoutDeadline() {
        var out = KhieuNaiService.buildOrderComplaintInfo(
                orderRow("pending_confirm", 48, null, null, 0),
                List.of(Map.of("da_khieu_nai", 0)),
                List.of());

        assertEquals("CHUA_GIAO", out.get("trang_thai_thoi_han"));
        assertEquals(false, out.get("du_dieu_kien"));
        assertEquals(false, out.get("trong_thoi_han"));
        assertEquals(48, out.get("so_gio"));
        assertNull(out.get("giao_thanh_cong_luc"));
        assertNull(out.get("han_khieu_nai"));
        assertEquals("Bạn có thể gửi khiếu nại trong vòng 48 giờ kể từ khi đơn được giao thành công.", out.get("ly_do"));
    }

    @Test
    void cancelledRejectedOrFailedNeverBecomesEligible() {
        for (String status : List.of("cancelled", "rejected", "delivery_failed")) {
            var out = KhieuNaiService.buildOrderComplaintInfo(
                    orderRow(status, 24, null, null, 0),
                    List.of(),
                    List.of());
            assertEquals("KHONG_AP_DUNG", out.get("trang_thai_thoi_han"));
            assertEquals(false, out.get("du_dieu_kien"));
            assertNull(out.get("han_khieu_nai"));
            assertTrue(out.get("ly_do").toString().contains("chưa đủ điều kiện khiếu nại sau nhận hàng"));
        }
    }

    @Test
    void deliveredWithoutHistoryNeverGuessesDeadline() {
        for (String status : List.of("delivered", "completed")) {
            var out = KhieuNaiService.buildOrderComplaintInfo(
                    orderRow(status, 24, null, null, null),
                    List.of(Map.of("da_khieu_nai", 0)),
                    List.of());
            assertEquals("CHUA_XAC_DINH", out.get("trang_thai_thoi_han"));
            assertEquals(false, out.get("du_dieu_kien"));
            assertNull(out.get("giao_thanh_cong_luc"));
            assertNull(out.get("han_khieu_nai"));
        }
    }

    @Test
    void deliveredAndCompletedKeepExactDeliveredWindowAndCheckClaimedLines() {
        var eligibleCompleted = KhieuNaiService.buildOrderComplaintInfo(
                orderRow("completed", 24, "2026-12-16T06:10:21.000000Z", "2026-12-17T06:10:21.000000Z", 1),
                List.of(Map.of("da_khieu_nai", 1), Map.of("da_khieu_nai", 0)),
                List.of(Map.of("id", 5L, "trang_thai", "reviewing")));
        assertEquals("CON_HAN", eligibleCompleted.get("trang_thai_thoi_han"));
        assertEquals(true, eligibleCompleted.get("du_dieu_kien"));
        assertEquals("2026-12-16T06:10:21.000000Z", eligibleCompleted.get("giao_thanh_cong_luc"));
        assertEquals("2026-12-17T06:10:21.000000Z", eligibleCompleted.get("han_khieu_nai"));
        assertEquals(1, ((List<?>) eligibleCompleted.get("da_gui")).size());

        var blockedAllItems = KhieuNaiService.buildOrderComplaintInfo(
                orderRow("delivered", 24, "2026-12-16T06:10:21.000000Z", "2026-12-17T06:10:21.000000Z", 1),
                List.of(Map.of("da_khieu_nai", 1)),
                List.of(Map.of("id", 6L, "trang_thai", "compensating")));
        assertEquals("DA_CO_KHIEU_NAI", blockedAllItems.get("trang_thai_thoi_han"));
        assertEquals(false, blockedAllItems.get("du_dieu_kien"));
        assertEquals(true, blockedAllItems.get("trong_thoi_han"));

        var expired = KhieuNaiService.buildOrderComplaintInfo(
                orderRow("completed", 24, "2026-12-15T06:10:21.000000Z", "2026-12-16T06:10:21.000000Z", 0),
                List.of(Map.of("da_khieu_nai", 1)),
                List.of(Map.of("id", 7L, "trang_thai", "submitted")));
        assertEquals("HET_HAN", expired.get("trang_thai_thoi_han"));
        assertEquals(false, expired.get("du_dieu_kien"));
        assertEquals(false, expired.get("trong_thoi_han"));
        assertEquals(1, ((List<?>) expired.get("da_gui")).size());
    }
}
