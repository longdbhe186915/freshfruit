package com.group6.freshfruit.controller.delivery;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.inventory.StockOutService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DeliveryController.class)
@Import(SecurityConfig.class)
class DeliveryReturnToStockControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean DeliveryService delivery;
    @MockitoBean StockOutService export;

    private static final String VALID_BODY = "{\"ly_do\":\"Khách từ chối nhận nhiều lần\",\"lan_giao\":2}";

    @Test
    void warehouseRolesWithCsrfCanRequestReturn() throws Exception {
        for (String role : List.of("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")) {
            mvc.perform(post("/api/quan-tri/van-don/12/hoan-kho").with(user("staff@test").roles(role)).with(csrf())
                    .contentType("application/json").content(VALID_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ok").value(true));
        }
        verify(delivery, times(3)).requestReturn(eq(12L), eq(new ReturnToStockRequest("Khách từ chối nhận nhiều lần", 2L)), eq("staff@test"));
    }

    @Test
    void forbiddenRolesMissingCsrfAndUnauthenticatedCannotRequestReturn() throws Exception {
        for (String role : List.of("DELIVERY_STAFF", "FIELD_STAFF", "CUSTOMER", "ADMIN", "FARM_OWNER")) {
            mvc.perform(post("/api/quan-tri/van-don/12/hoan-kho").with(user("other").roles(role)).with(csrf())
                    .contentType("application/json").content(VALID_BODY))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/quan-tri/van-don/12/hoan-kho").with(user("staff").roles("STAFF"))
                .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/van-don/12/hoan-kho").with(csrf())
                .contentType("application/json").content(VALID_BODY))
                .andExpect(status().is3xxRedirection());
        verifyNoInteractions(delivery);
    }

    @Test
    void rejectsMissingBlankTooLongReasonAndInvalidSnapshot() throws Exception {
        String tooLong = "{\"ly_do\":\"" + "a".repeat(501) + "\",\"lan_giao\":1}";
        for (String body : List.of("{}", "{\"ly_do\":\"\",\"lan_giao\":1}", "{\"ly_do\":\"   \",\"lan_giao\":1}",
                tooLong, "{\"ly_do\":\"Hủy giao\",\"lan_giao\":0}", "{\"ly_do\":\"Hủy giao\",\"lan_giao\":-2}",
                "{\"ly_do\":\"Hủy giao\"}")) {
            mvc.perform(post("/api/quan-tri/van-don/12/hoan-kho").with(user("staff").roles("STAFF")).with(csrf())
                    .contentType("application/json").content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/quan-tri/van-don/12/hoan-kho").with(user("staff").roles("STAFF")).with(csrf()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(delivery);
    }

    @Test
    void mapsNotFoundAndConflictToHttpStatus() throws Exception {
        doThrow(ApiException.notFound("Không có vận đơn này.")).when(delivery).requestReturn(eq(99L), any(), eq("staff@test"));
        doThrow(ApiException.conflict(null, "Vận đơn hoặc lần giao đã thay đổi, hãy tải lại danh sách."))
                .when(delivery).requestReturn(eq(15L), any(), eq("staff@test"));

        mvc.perform(post("/api/quan-tri/van-don/99/hoan-kho").with(user("staff@test").roles("WAREHOUSE_STAFF")).with(csrf())
                .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        mvc.perform(post("/api/quan-tri/van-don/15/hoan-kho").with(user("staff@test").roles("SHOP_OWNER")).with(csrf())
                .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));
    }

    @Test
    void shopOwnerCanListViewAndAssignShipmentsWithCsrf() throws Exception {
        org.mockito.Mockito.when(delivery.all(null)).thenReturn(List.of(Map.of("id", 1L)));
        org.mockito.Mockito.when(delivery.deliveryStaff()).thenReturn(List.of(Map.of("id", 5L, "ten", "Shipper")));
        org.mockito.Mockito.when(delivery.detailForShop(1L)).thenReturn(Map.of("van_don", Map.of("id", 1L)));

        mvc.perform(get("/api/quan-tri/van-don").with(user("owner@test").roles("SHOP_OWNER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/quan-tri/nhan-vien-giao-hang").with(user("owner@test").roles("SHOP_OWNER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/quan-tri/van-don/1").with(user("owner@test").roles("SHOP_OWNER")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/van-don/1/phan-cong").with(user("owner@test").roles("SHOP_OWNER")).with(csrf())
                .contentType("application/json").content("{\"nhan_vien_id\":5}"))
                .andExpect(status().isOk());
        verify(delivery).assign(1L, 5L);
        mvc.perform(post("/api/quan-tri/van-don/1/phan-cong").with(user("owner@test").roles("SHOP_OWNER"))
                .contentType("application/json").content("{\"nhan_vien_id\":5}"))
                .andExpect(status().isForbidden());
    }
}
