package com.group6.freshfruit.service.promotion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.promotion.ComboRequest;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.promotion.ComboRepository.Combo;
import com.group6.freshfruit.repository.promotion.ComboRepository.LuaChonBienThe;
import com.group6.freshfruit.repository.promotion.ComboRepository.ThanhPhan;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

/** Luật combo: trùng tên, đổi thành phần khi đã bán, không sửa combo đã ngừng, trạng thái hợp lệ. */
@ExtendWith(MockitoExtension.class)
class ComboServiceTest {

    @Mock ComboRepository combos;
    @Mock ProductVariantRepository variants;
    @Mock UserRepository people;
    @InjectMocks ComboService service;

    @BeforeEach
    void setUp() {
        lenient().when(people.shopId()).thenReturn(1L);
    }

    private static Combo combo(String trangThai, int daBan) {
        return new Combo(4, "Combo trái cây tuần", "Mô tả", new BigDecimal("150000"), null, trangThai, 2, daBan);
    }

    private static ComboRequest yeuCau(Map<Long, Integer> thanhPhan) {
        return new ComboRequest("Combo trái cây tuần", "Mô tả", new BigDecimal("150000"), thanhPhan, null);
    }

    @Test
    void comboCongKhaiGiuAnhVaThanhPhanKhiHetHang() {
        var combo = new Combo(4, "Combo cam", "Cam tươi", BigDecimal.TEN, "/uploads/cam.jpg", "active", 1, 0);
        var item = new ThanhPhan(10, "CAM", "Cam", BigDecimal.ONE, "kg", 2);
        when(combos.dangBan(1)).thenReturn(List.of(combo));
        when(combos.dangBanMot(1, 4)).thenReturn(Optional.of(combo));
        when(combos.publicComponents(List.of(4L))).thenReturn(Map.of(4L, List.of(item)));

        var card = service.dangBan().getFirst();
        var detail = service.publicDetail(4);
        assertEquals(combo.anh(), card.anh());
        assertEquals(combo.anh(), detail.anh());
        assertEquals(true, card.het_hang());
        assertEquals(0, detail.so_luong_con_ban());
        assertEquals(2, detail.thanh_phan().getFirst().so_luong_trong_combo());
    }

    @Test
    void bienTheChoComboTraGiaHienHanh() {
        when(combos.bienTheDangBan(1)).thenReturn(List.of(
                new LuaChonBienThe(10, "CAM-1KG", "Cam", "kg", new BigDecimal("45000"))));

        var result = service.bienThe().getFirst();

        assertEquals(new BigDecimal("45000"), result.gia());
    }

    @Test
    void taoComboTrungTenTraConflict() {
        when(combos.findIdByName(1, "Combo trái cây tuần")).thenReturn(Optional.of(4L));
        var error = assertThrows(ApiException.class, () -> service.create(yeuCau(Map.of(10L, 1))));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(combos, never()).insert(anyLong(), any(), any(), any(), any());
    }

    @Test
    void taoComboLuuThanhPhanTrongCungTransaction() {
        when(combos.findIdByName(1, "Combo trái cây tuần")).thenReturn(Optional.empty());
        when(combos.insert(1, "Combo trái cây tuần", "Mô tả", new BigDecimal("150000"), "draft")).thenReturn(9L);
        var thanhPhan = new LinkedHashMap<Long, Integer>();
        thanhPhan.put(10L, 2);
        thanhPhan.put(11L, 1);
        assertEquals(9, service.create(yeuCau(thanhPhan)));
        verify(combos).thayThanhPhan(9, thanhPhan);
    }

    @Test
    void doiThanhPhanKhiDaCoDonTraConflict() {
        when(combos.motCuaShop(1, 4)).thenReturn(Optional.of(combo("active", 3)));
        when(combos.thanhPhan(4)).thenReturn(List.of(new ThanhPhan(10, "SKU1", "Táo", BigDecimal.ONE, "kg", 2)));
        var error = assertThrows(ApiException.class, () -> service.update(4, yeuCau(Map.of(10L, 5))));
        assertEquals(HttpStatus.CONFLICT, error.status());
        assertEquals("thanh_phan", error.field());
        verify(combos, never()).update(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void doiTenKhiDaCoDonVanDuoc() {
        when(combos.motCuaShop(1, 4)).thenReturn(Optional.of(combo("active", 3)));
        when(combos.thanhPhan(4)).thenReturn(List.of(new ThanhPhan(10, "SKU1", "Táo", BigDecimal.ONE, "kg", 2)));
        when(combos.update(1, 4, "Combo trái cây tuần", "Mô tả", new BigDecimal("150000"))).thenReturn(1);
        // Thành phần giữ nguyên (10 → 2) nên chỉ ghi thông tin, không đụng combo_items.
        service.update(4, yeuCau(Map.of(10L, 2)));
        verify(combos, never()).thayThanhPhan(anyLong(), any());
    }

    @Test
    void khongSuaComboDaNgungBan() {
        when(combos.motCuaShop(1, 4)).thenReturn(Optional.of(combo("inactive", 0)));
        var error = assertThrows(ApiException.class, () -> service.update(4, yeuCau(Map.of(10L, 1))));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void moBanLaiComboDaNgung() {
        when(combos.motCuaShop(1, 4)).thenReturn(Optional.of(combo("inactive", 2)));
        when(combos.doiTrangThai(1, 4, "inactive", "active")).thenReturn(1);
        service.doiTrangThai(4, "active");
        verify(combos).doiTrangThai(1, 4, "inactive", "active");
    }

    @Test
    void trangThaiLaTraBadRequest() {
        when(combos.motCuaShop(1, 4)).thenReturn(Optional.of(combo("active", 0)));
        var error = assertThrows(ApiException.class, () -> service.doiTrangThai(4, "published"));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("trang_thai", error.field());
    }

    @Test
    void taiAnhComboLuuDuongDanTrongCungShop() throws Exception {
        when(combos.motCuaShop(1, 4)).thenReturn(Optional.of(combo("active", 0)));
        when(combos.updateImage(anyLong(), anyLong(), any())).thenReturn(1);
        var file = new MockMultipartFile("file", "combo.png", "image/png", new byte[]{1, 2, 3});

        service.addImage(4, file);

        var url = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(combos).updateImage(anyLong(), anyLong(), url.capture());
        assertEquals(true, url.getValue().startsWith("/uploads/"));
        Files.delete(Path.of(url.getValue().substring(1)));
    }
}
