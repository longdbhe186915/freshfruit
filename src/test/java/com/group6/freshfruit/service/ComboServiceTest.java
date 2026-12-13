package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.ComboRequest;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.ComboRepository.Combo;
import com.group6.freshfruit.repository.ComboRepository.ThanhPhan;
import com.group6.freshfruit.repository.NguoiDungRepository;
import java.math.BigDecimal;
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

/** Luật combo: trùng tên, đổi thành phần khi đã bán, không sửa combo đã ngừng, trạng thái hợp lệ. */
@ExtendWith(MockitoExtension.class)
class ComboServiceTest {

    @Mock ComboRepository combos;
    @Mock NguoiDungRepository people;
    @InjectMocks ComboService service;

    @BeforeEach
    void setUp() {
        lenient().when(people.shopId()).thenReturn(1L);
    }

    private static Combo combo(String trangThai, int daBan) {
        return new Combo(4, "Combo trái cây tuần", "Mô tả", new BigDecimal("150000"), trangThai, 2, daBan);
    }

    private static ComboRequest yeuCau(Map<Long, Integer> thanhPhan) {
        return new ComboRequest("Combo trái cây tuần", "Mô tả", new BigDecimal("150000"), thanhPhan, null);
    }

    @Test
    void taoComboTrungTenTraConflict() {
        when(combos.findIdByName(1, "Combo trái cây tuần")).thenReturn(Optional.of(4L));
        var error = assertThrows(LoiApiException.class, () -> service.create(yeuCau(Map.of(10L, 1))));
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
        var error = assertThrows(LoiApiException.class, () -> service.update(4, yeuCau(Map.of(10L, 5))));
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
        var error = assertThrows(LoiApiException.class, () -> service.update(4, yeuCau(Map.of(10L, 1))));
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
        var error = assertThrows(LoiApiException.class, () -> service.doiTrangThai(4, "published"));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("trang_thai", error.field());
    }
}
