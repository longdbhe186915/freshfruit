package com.group6.freshfruit.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.group6.freshfruit.config.BaoMatConfig;
import com.group6.freshfruit.service.CauHinhDiemService;
import com.group6.freshfruit.service.ChienDichService;
import com.group6.freshfruit.service.ComboService;
import com.group6.freshfruit.service.DiemThuongService;
import com.group6.freshfruit.service.VoucherShopService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Phân quyền cho đợt 4-5: voucher/combo/chiến dịch và quy tắc điểm đều của chủ shop;
 * CSRF vẫn bắt buộc ở mọi thao tác ghi.
 */
@WebMvcTest({VoucherShopController.class, ComboController.class, ChienDichController.class,
        CauHinhDiemController.class, DiemThuongController.class,
        TrangQuanLyController.class, TrangAdminController.class})
@Import(BaoMatConfig.class)
class QuyenApiKhuyenMaiTest {

    @Autowired MockMvc mvc;
    @MockitoBean VoucherShopService voucherShop;
    @MockitoBean ComboService combo;
    @MockitoBean ChienDichService campaign;
    @MockitoBean CauHinhDiemService points;
    @MockitoBean DiemThuongService loyalty;

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void chuShopVaoDuocApiVoucherComboChienDich() throws Exception {
        org.mockito.Mockito.when(voucherShop.list(null, null)).thenReturn(java.util.List.of());
        org.mockito.Mockito.when(combo.list(null, null)).thenReturn(java.util.List.of());
        org.mockito.Mockito.when(campaign.list(null, null)).thenReturn(java.util.List.of());
        mvc.perform(get("/api/quan-tri/voucher")).andExpect(status().isOk());
        mvc.perform(get("/api/quan-tri/combo")).andExpect(status().isOk());
        mvc.perform(get("/api/quan-tri/chien-dich")).andExpect(status().isOk());
        mvc.perform(patch("/api/quan-tri/voucher/1/trang-thai").with(csrf())
                .contentType("application/json").content("{\"trang_thai\":\"paused\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void chuShopSuaDuocQuyTacDiem() throws Exception {
        var rule = new com.group6.freshfruit.repository.CauHinhDiemRepository.QuyTacDiem(10000, 1000, 20);
        org.mockito.Mockito.when(points.doc()).thenReturn(rule);
        org.mockito.Mockito.when(points.luu(org.mockito.ArgumentMatchers.any())).thenReturn(rule);
        mvc.perform(get("/api/quan-tri/quy-tac-diem")).andExpect(status().isOk());
        mvc.perform(put("/api/quan-tri/quy-tac-diem").with(csrf()).contentType("application/json")
                .content("{\"diem_moi_vnd\":10000,\"vnd_moi_diem\":1000,\"tran_phan_tram\":20}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKhongSuaDuocQuyTacDiem() throws Exception {
        mvc.perform(get("/api/quan-tri/quy-tac-diem")).andExpect(status().isForbidden());
        mvc.perform(put("/api/quan-tri/quy-tac-diem").with(csrf()).contentType("application/json")
                .content("{\"diem_moi_vnd\":10000,\"vnd_moi_diem\":1000,\"tran_phan_tram\":20}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void nhanVienChiDocDuocDanhSachKhongGhiDuoc() throws Exception {
        org.mockito.Mockito.when(voucherShop.list(null, null)).thenReturn(java.util.List.of());
        mvc.perform(get("/api/quan-tri/voucher")).andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/voucher").with(csrf()).contentType("application/json")
                .content("{\"ma\":\"X1\",\"ten\":\"T\",\"loai\":\"percent\",\"gia_tri\":10,"
                        + "\"bat_dau\":\"2030-01-01\",\"ket_thuc\":\"2030-02-01\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/chien-dich").with(csrf()).contentType("application/json")
                .content("{\"ten\":\"CD\",\"bat_dau\":\"2030-01-01\",\"ket_thuc\":\"2030-02-01\",\"san_pham\":[1]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void khachKhongVaoDuocApiKhuyenMai() throws Exception {
        mvc.perform(get("/api/quan-tri/voucher")).andExpect(status().isForbidden());
        mvc.perform(get("/api/quan-tri/combo")).andExpect(status().isForbidden());
        mvc.perform(get("/api/quan-tri/quy-tac-diem")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void thieuCsrfBiChan() throws Exception {
        mvc.perform(post("/api/quan-tri/combo").contentType("application/json")
                .content("{\"ten\":\"C\",\"gia\":1000,\"thanh_phan\":{\"1\":1}}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void baManMoiRenderDungView() throws Exception {
        mvc.perform(get("/shop-owner/combo")).andExpect(status().isOk())
                .andExpect(view().name("shop-owner/catalog/combo"));
        mvc.perform(get("/shop-owner/chien-dich")).andExpect(status().isOk())
                .andExpect(view().name("shop-owner/catalog/chien-dich"));
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void chuShopMoDuocManQuyTacDiem() throws Exception {
        mvc.perform(get("/shop-owner/cau-hinh-diem")).andExpect(status().isOk())
                .andExpect(view().name("shop-owner/catalog/cau-hinh-diem"));
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void chuShopTimVaDieuChinhDiemCoCsrf() throws Exception {
        org.mockito.Mockito.when(loyalty.khachHang(null)).thenReturn(java.util.List.of());
        org.mockito.Mockito.when(loyalty.dieuChinhDiem(5, 10)).thenReturn(20);
        mvc.perform(get("/api/quan-tri/diem/khach")).andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/diem/khach/5/dieu-chinh").with(csrf())
                .contentType("application/json").content("{\"diem\":10}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/diem/khach/5/dieu-chinh")
                .contentType("application/json").content("{\"diem\":10}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void nhanVienKhongDuocXemHoacSuaDiemKhach() throws Exception {
        mvc.perform(get("/api/quan-tri/diem/khach")).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/diem/khach/5/dieu-chinh").with(csrf())
                .contentType("application/json").content("{\"diem\":10}"))
                .andExpect(status().isForbidden());
    }
}
