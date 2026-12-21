package com.group6.freshfruit.controller.promotion;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.reward.PointConfigService;
import com.group6.freshfruit.service.catalog.ProductVariantService;
import com.group6.freshfruit.service.promotion.CampaignService;
import com.group6.freshfruit.service.promotion.ComboService;
import com.group6.freshfruit.service.reward.RewardPointService;
import com.group6.freshfruit.service.promotion.ShopVoucherService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.group6.freshfruit.controller.account.AdminPageController;
import com.group6.freshfruit.controller.catalog.ProductVariantController;
import com.group6.freshfruit.controller.common.ManagementPageController;
import com.group6.freshfruit.controller.reward.PointConfigController;
import com.group6.freshfruit.controller.reward.RewardPointController;
import com.group6.freshfruit.repository.reward.PointConfigRepository;
import com.group6.freshfruit.service.promotion.PromotionEventService;

/**
 * Phân quyền cho đợt 4-5: voucher/combo/chiến dịch và quy tắc điểm đều của chủ shop;
 * CSRF vẫn bắt buộc ở mọi thao tác ghi.
 */
@WebMvcTest({ProductVariantController.class, PromotionEventController.class, ShopVoucherController.class, ComboController.class, CampaignController.class,
        PointConfigController.class, RewardPointController.class,
        ManagementPageController.class, AdminPageController.class})
@Import(SecurityConfig.class)
class PromotionApiPermissionTest {

    @Autowired MockMvc mvc;
    @MockitoBean ProductVariantService variants;
    @MockitoBean com.group6.freshfruit.service.promotion.PromotionEventService events;

    private static final String EVENTS = "/api/quan-tri/khuyen-mai";
    private static final String EVENT = """
            {"ten":"Tết","so_tien_giam":10000,"bat_dau":"2030-01-01T11:00","ket_thuc":"2030-01-01T15:00",
            "bien_the":[{"id":2},{"id":3,"so_tien_giam":12000}]}
            """;

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void groupPromotionsRequireCsrfAndWholeMoney() throws Exception {
        org.mockito.Mockito.when(events.save(org.mockito.ArgumentMatchers.eq("user"),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any())).thenReturn("abc");
        mvc.perform(get(EVENTS)).andExpect(status().isOk());
        mvc.perform(post(EVENTS).contentType("application/json").content(EVENT)).andExpect(status().isForbidden());
        mvc.perform(post(EVENTS).with(csrf()).contentType("application/json").content(EVENT))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value("abc"));
        for (String invalid : new String[]{"0", "-1", "1.5"})
            mvc.perform(post(EVENTS).with(csrf()).contentType("application/json").content(EVENT.replace("12000", invalid)))
                    .andExpect(status().isBadRequest());
        mvc.perform(patch(EVENTS + "/abc/thoi-gian").with(csrf()).contentType("application/json")
                .content("{\"bat_dau\":\"2030-01-01T09:00\",\"ket_thuc\":\"2030-01-01T17:00\",\"phien_ban\":\"abc\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = {"ADMIN", "STAFF", "CUSTOMER"})
    void onlyShopOwnerManagesGroupPromotions() throws Exception {
        mvc.perform(get(EVENTS)).andExpect(status().isForbidden());
        mvc.perform(post(EVENTS).with(csrf()).contentType("application/json").content(EVENT)).andExpect(status().isForbidden());
        mvc.perform(patch(EVENTS + "/abc/thoi-gian").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(delete(EVENTS + "/abc").with(csrf())).andExpect(status().isForbidden());
    }
    @MockitoBean ShopVoucherService voucherShop;

    private static final String SALE = "/api/quan-tri/bien-the/9/khuyen-mai";
    private static final String BODY = """
            {"ten":"Cuối tuần","so_tien_giam":10000,"bat_dau":"2030-01-01T11:00","ket_thuc":"2030-01-01T15:00"}
            """;

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void ownerGetsExpiryForPromotions() throws Exception {
        mvc.perform(get("/api/quan-tri/bien-the")).andExpect(status().isOk());
        org.mockito.Mockito.verify(variants).list(null, true, "user");
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffVariantListDoesNotRequestPromotionExpiry() throws Exception {
        mvc.perform(get("/api/quan-tri/bien-the")).andExpect(status().isOk());
        org.mockito.Mockito.verify(variants).list(null, false, "user");
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void ownerCanSetAndRemoveFixedDiscountWithCsrf() throws Exception {
        mvc.perform(put(SALE).contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        mvc.perform(put(SALE).with(csrf()).contentType("application/json").content(BODY)).andExpect(status().isOk());
        mvc.perform(put(SALE).with(csrf()).contentType("application/json").content(BODY.replace("10000", "2.5")))
                .andExpect(status().isBadRequest());
        for (String name : new String[]{"   ", "a".repeat(101)}) {
            mvc.perform(put(SALE).with(csrf()).contentType("application/json").content(BODY.replace("Cuối tuần", name)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.field").value("ten"));
        }
        mvc.perform(put(SALE).with(csrf()).contentType("application/json").content(BODY.replace("\"ten\":\"Cuối tuần\",", "")))
                .andExpect(status().isBadRequest());
        mvc.perform(delete(SALE)).andExpect(status().isForbidden());
        mvc.perform(delete(SALE).param("phien_ban", "v1").with(csrf())).andExpect(status().isOk());
        org.mockito.Mockito.verify(variants).removePromotion(9L, "v1", "user");
        mvc.perform(post(SALE + "/ket-thuc")).andExpect(status().isForbidden());
        mvc.perform(post(SALE + "/ket-thuc").with(csrf()).contentType("application/json")
                .content("{\"phien_ban\":\"v2\"}")).andExpect(status().isOk());
        org.mockito.Mockito.verify(variants).endPromotion(9L, "v2", "user");
    }

    @Test
    @WithMockUser(roles = {"STAFF", "ADMIN", "CUSTOMER"})
    void nonOwnersCannotSetOrRemovePromotions() throws Exception {
        mvc.perform(put(SALE).with(csrf()).contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        mvc.perform(delete(SALE).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(SALE + "/ket-thuc").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }
    @MockitoBean ComboService combo;
    @MockitoBean CampaignService campaign;
    @MockitoBean PointConfigService points;
    @MockitoBean RewardPointService loyalty;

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
        var rule = new com.group6.freshfruit.repository.reward.PointConfigRepository.QuyTacDiem(10000, 1000, 20);
        org.mockito.Mockito.when(points.doc()).thenReturn(rule);
        org.mockito.Mockito.when(points.luu(org.mockito.ArgumentMatchers.any())).thenReturn(rule);
        mvc.perform(get("/api/quan-tri/quy-tac-diem")).andExpect(status().isOk())
                .andExpect(jsonPath("$.hangThanhVien[3].ma").value("diamond"));
        mvc.perform(put("/api/quan-tri/quy-tac-diem").with(csrf()).contentType("application/json")
                .content("{\"diem_moi_vnd\":10000,\"vnd_moi_diem\":1000,\"tran_phan_tram\":20,"
                        + "\"hang_thanh_vien\":["
                        + "{\"ma\":\"member\",\"diem_toi_thieu\":0,\"he_so\":1},"
                        + "{\"ma\":\"silver\",\"diem_toi_thieu\":500,\"he_so\":1.2},"
                        + "{\"ma\":\"gold\",\"diem_toi_thieu\":1000,\"he_so\":1.5},"
                        + "{\"ma\":\"diamond\",\"diem_toi_thieu\":2000,\"he_so\":2}]}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "SHOP_OWNER")
    void cauHinhDiemTuChoiHeSoVuotTran() throws Exception {
        mvc.perform(put("/api/quan-tri/quy-tac-diem").with(csrf()).contentType("application/json")
                .content("{\"diem_moi_vnd\":10000,\"vnd_moi_diem\":1000,\"tran_phan_tram\":20,"
                        + "\"hang_thanh_vien\":["
                        + "{\"ma\":\"member\",\"diem_toi_thieu\":0,\"he_so\":1},"
                        + "{\"ma\":\"silver\",\"diem_toi_thieu\":500,\"he_so\":1.2},"
                        + "{\"ma\":\"gold\",\"diem_toi_thieu\":1000,\"he_so\":1.5},"
                        + "{\"ma\":\"diamond\",\"diem_toi_thieu\":2000,\"he_so\":10.01}]}"))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verify(points, org.mockito.Mockito.never())
                .luu(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKhongSuaDuocQuyTacDiem() throws Exception {
        mvc.perform(get("/api/quan-tri/quy-tac-diem")).andExpect(status().isForbidden());
        mvc.perform(put("/api/quan-tri/quy-tac-diem").with(csrf()).contentType("application/json")
                .content("{\"diem_moi_vnd\":10000,\"vnd_moi_diem\":1000,\"tran_phan_tram\":20,"
                        + "\"hang_thanh_vien\":[] }"))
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
        org.mockito.Mockito.when(loyalty.khachHang(null, 1, 10))
                .thenReturn(new RewardPointService.TrangKhachDiem(java.util.List.of(), 0, 1, 10));
        org.mockito.Mockito.when(loyalty.dieuChinhDiem(5, 10)).thenReturn(20);
        mvc.perform(get("/api/quan-tri/diem/khach"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.meta.tong").value(0));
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
