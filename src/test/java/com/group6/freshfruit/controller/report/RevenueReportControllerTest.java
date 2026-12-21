package com.group6.freshfruit.controller.report;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.dto.report.RevenueReportDto;
import com.group6.freshfruit.service.report.RevenueReportService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(RevenueReportController.class)
@Import(SecurityConfig.class)
class RevenueReportControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean RevenueReportService service;

    @Test
    void anonymousIsRedirectedToLogin() throws Exception {
        mvc.perform(get("/api/quan-tri/doanh-thu")).andExpect(status().is3xxRedirection());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerIsForbidden() throws Exception {
        mvc.perform(get("/api/quan-tri/doanh-thu")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffIsForbidden() throws Exception {
        mvc.perform(get("/api/quan-tri/doanh-thu")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "WAREHOUSE_STAFF")
    void warehouseStaffIsForbidden() throws Exception {
        mvc.perform(get("/api/quan-tri/doanh-thu")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "DELIVERY_STAFF")
    void deliveryStaffIsForbidden() throws Exception {
        mvc.perform(get("/api/quan-tri/doanh-thu")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminIsForbidden() throws Exception {
        mvc.perform(get("/api/quan-tri/doanh-thu")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "owner@test", roles = "SHOP_OWNER")
    void shopOwnerReceivesReportAndValidatesDates() throws Exception {
        BigDecimal z = new BigDecimal("0.00");
        var stub = new RevenueReportDto(
                new RevenueReportDto.Filter("2026-12-01", "2026-12-16", "Asia/Ho_Chi_Minh", 1L),
                new RevenueReportDto.Summary(z, z, z, z, z, z, z, z, z, 0, z, z, 0,
                        "Chưa bao gồm chi phí vận hành và chi phí giao hàng thực tế"),
                new RevenueReportDto.Cashflow(z, z, z, z, z, z, 0, z, z, z, 0),
                new RevenueReportDto.Shipping(z, z, z, z, "Chỉ thống kê phí ship thu khách và hoàn khách."),
                new RevenueReportDto.Warnings(false, null, List.of(), false, null, List.of(), List.of()),
                List.of(),
                List.of(),
                List.of());
        when(service.report("2026-12-01", "2026-12-16", "owner@test")).thenReturn(stub);
        when(service.report("bad", "2026-12-16", "owner@test"))
                .thenThrow(ApiException.invalid("tu", "Ngày không hợp lệ (định dạng YYYY-MM-DD)."));

        mvc.perform(get("/api/quan-tri/doanh-thu").param("tu", "2026-12-01").param("den", "2026-12-16"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bo_loc.mui_gio").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.tong.ghi_chu_chi_phi").value("Chưa bao gồm chi phí vận hành và chi phí giao hàng thực tế"));

        mvc.perform(get("/api/quan-tri/doanh-thu").param("tu", "bad").param("den", "2026-12-16"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("tu"));
    }
}
