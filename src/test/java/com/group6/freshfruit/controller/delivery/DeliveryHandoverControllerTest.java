package com.group6.freshfruit.controller.delivery;

import java.time.Instant;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.inventory.StockOutService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DeliveryController.class)
@Import(SecurityConfig.class)
class DeliveryHandoverControllerTest {
    private static final Instant ASSIGNED = Instant.parse("2026-12-15T00:00:00Z");

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder handOver(long id) {
        return post("/api/quan-tri/van-don/" + id + "/ban-giao").contentType("application/json")
                .content("{\"nhan_vien_id\":5,\"phan_cong_luc\":\"2026-12-15T00:00:00Z\"}");
    }
    @Autowired MockMvc mvc;
    @MockitoBean DeliveryService delivery;
    @MockitoBean StockOutService export;

    @Test
    void rescheduleRequiresWarehouseRoleCsrfAndValidBody() throws Exception {
        String body = "{\"hen_lai_luc\":\"2099-01-01T01:00:00Z\",\"ly_do\":\"Khách hẹn lại\",\"lan_giao\":2}";
        for (String role : List.of("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")) {
            mvc.perform(post("/api/quan-tri/van-don/12/giao-lai").with(user("staff@test").roles(role)).with(csrf())
                    .contentType("application/json").content(body)).andExpect(status().isOk());
        }
        verify(delivery, times(3)).reschedule(eq(12L), any(), eq("staff@test"));
        clearInvocations(delivery);
        for (String role : List.of("DELIVERY_STAFF", "FIELD_STAFF", "CUSTOMER", "ADMIN")) {
            mvc.perform(post("/api/quan-tri/van-don/12/giao-lai").with(user("other").roles(role)).with(csrf())
                    .contentType("application/json").content(body)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/quan-tri/van-don/12/giao-lai").with(user("staff").roles("STAFF"))
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        for (String invalid : List.of("{}", body.replace("Khách hẹn lại", " "), body.replace("2099-01-01T01:00:00Z", "bad-time"),
                body.replace("\"lan_giao\":2", "\"lan_giao\":0"))) {
            mvc.perform(post("/api/quan-tri/van-don/12/giao-lai").with(user("staff").roles("STAFF")).with(csrf())
                    .contentType("application/json").content(invalid)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(delivery);
    }

    @Test
    void warehouseRolesWithCsrfCanHandOver() throws Exception {
        for (String role : List.of("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")) {
            mvc.perform(handOver(12L).with(user("staff").roles(role)).with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ok").value(true));
        }
        verify(delivery, times(3)).handOver(12L, 5L, ASSIGNED);
    }

    @Test
    void forbiddenRolesAndMissingCsrfCannotHandOver() throws Exception {
        for (String role : List.of("CUSTOMER", "DELIVERY_STAFF", "FIELD_STAFF", "ADMIN", "FARM_OWNER")) {
            mvc.perform(handOver(12L).with(user("other").roles(role)).with(csrf()))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(handOver(12L).with(user("staff").roles("STAFF")))
                .andExpect(status().isForbidden());
        mvc.perform(handOver(12L).with(csrf()))
                .andExpect(status().is3xxRedirection());
        verifyNoInteractions(delivery);
    }

    @Test
    void confirmationRequiresValidAssigneeAndTimestamp() throws Exception {
        for (String body : List.of("{}", "{\"nhan_vien_id\":5}",
                "{\"nhan_vien_id\":0,\"phan_cong_luc\":\"2026-12-15T00:00:00Z\"}",
                "{\"nhan_vien_id\":5,\"phan_cong_luc\":\"not-a-time\"}")) {
            mvc.perform(post("/api/quan-tri/van-don/12/ban-giao").with(user("staff").roles("STAFF"))
                    .with(csrf()).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/quan-tri/van-don/12/ban-giao").with(user("staff").roles("STAFF"))
                .with(csrf())).andExpect(status().isBadRequest());
        verifyNoInteractions(delivery);
    }

    @Test
    void confirmationPreservesFractionalTimestampFromDialog() throws Exception {
        mvc.perform(post("/api/quan-tri/van-don/12/ban-giao").with(user("staff").roles("STAFF"))
                .with(csrf()).contentType("application/json")
                .content("{\"nhan_vien_id\":5,\"phan_cong_luc\":\"2026-12-15T00:00:00.123000Z\"}"))
                .andExpect(status().isOk());
        verify(delivery).handOver(12L, 5L, Instant.parse("2026-12-15T00:00:00.123Z"));
    }

    @Test
    void handOverMapsNotFoundAndConflictToHttpStatus() throws Exception {
        doThrow(ApiException.notFound("Không có vận đơn này.")).when(delivery).handOver(99L, 5L, ASSIGNED);
        doThrow(ApiException.conflict(null, "Vận đơn đã được bàn giao trước đó.")).when(delivery).handOver(15L, 5L, ASSIGNED);

        mvc.perform(handOver(99L).with(user("staff").roles("WAREHOUSE_STAFF")).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        mvc.perform(handOver(15L).with(user("staff").roles("SHOP_OWNER")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));
    }

    @Test
    void startRequiresDeliveryRoleCsrfAndMapsConflict() throws Exception {
        doThrow(ApiException.conflict(null, "Vận đơn chưa được kho xác nhận bàn giao."))
                .when(delivery).start(7L, "driver@test");

        mvc.perform(post("/api/giao-hang/7/bat-dau").with(user("driver@test").roles("DELIVERY_STAFF")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Vận đơn chưa được kho xác nhận bàn giao."));
        mvc.perform(post("/api/giao-hang/7/bat-dau").with(user("driver@test").roles("FIELD_STAFF")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/giao-hang/7/bat-dau").with(user("staff@test").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
    }
}
