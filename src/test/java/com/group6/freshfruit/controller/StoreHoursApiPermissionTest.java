package com.group6.freshfruit.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.service.StoreHours;
import com.group6.freshfruit.service.StoreHoursService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Giờ mở cửa: chỉ chủ shop đọc và ghi; lỗi kiểm dữ liệu trả 400 kèm field. */
@WebMvcTest(StoreHoursController.class)
@Import(SecurityConfig.class)
class StoreHoursApiPermissionTest {

    @Autowired MockMvc mvc;
    @MockitoBean StoreHoursService service;

    @Test
    @WithMockUser(roles = {"STAFF", "WAREHOUSE_STAFF", "ADMIN", "CUSTOMER"})
    void nguoiKhacKhongDocKhongGhi() throws Exception {
        mvc.perform(get("/api/quan-tri/cau-hinh/gio-mo-cua")).andExpect(status().isForbidden());
        mvc.perform(put("/api/quan-tri/cau-hinh/gio-mo-cua").with(csrf()).contentType("application/json")
                .content("{\"gio_mo\":\"07:00\",\"gio_dong\":\"21:00\"}")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void chuShopDocVaGhi() throws Exception {
        Mockito.when(service.doc()).thenReturn(StoreHours.MAC_DINH);
        mvc.perform(get("/api/quan-tri/cau-hinh/gio-mo-cua"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.gio_mo").value("07:00")).andExpect(jsonPath("$.gio_dong").value("21:00"));

        Mockito.when(service.luu("21:00", "07:00")).thenCallRealMethod(); // dùng kiểm tra thật trong StoreHours.tuChuoi
        mvc.perform(put("/api/quan-tri/cau-hinh/gio-mo-cua").with(csrf()).contentType("application/json")
                .content("{\"gio_mo\":\"21:00\",\"gio_dong\":\"07:00\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.field").value("gio_dong"));
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void luuCaNgayCanCsrfVaTraDungCauHinh() throws Exception {
        Mockito.when(service.luu("00:00", "00:00")).thenReturn(StoreHours.CA_NGAY);
        mvc.perform(put("/api/quan-tri/cau-hinh/gio-mo-cua").contentType("application/json")
                .content("{\"gio_mo\":\"00:00\",\"gio_dong\":\"00:00\"}"))
                .andExpect(status().isForbidden());
        Mockito.verifyNoInteractions(service);
        mvc.perform(put("/api/quan-tri/cau-hinh/gio-mo-cua").with(csrf()).contentType("application/json")
                .content("{\"gio_mo\":\"00:00\",\"gio_dong\":\"00:00\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.gio_mo").value("00:00"))
                .andExpect(jsonPath("$.gio_dong").value("00:00"));
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void maLoiNghiepVuDiVaoErrorCode() throws Exception {
        Mockito.when(service.doc()).thenThrow(ApiException.conflictCode("STORE_CLOSED", "Cửa hàng đang đóng cửa."));
        mvc.perform(get("/api/quan-tri/cau-hinh/gio-mo-cua"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("STORE_CLOSED"));
    }
}
