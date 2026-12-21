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
import com.group6.freshfruit.dto.promotion.CampaignRequest;
import com.group6.freshfruit.repository.promotion.CampaignRepository;
import com.group6.freshfruit.repository.promotion.CampaignRepository.Campaign;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** Luật chiến dịch: kết thúc trước bắt đầu, sửa/chạy lại chiến dịch đã kết thúc, bắt buộc có sản phẩm. */
@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock CampaignRepository campaigns;
    @Mock UserRepository people;
    @InjectMocks CampaignService service;

    private static final LocalDateTime NOW = LocalDateTime.now();

    @BeforeEach
    void setUp() {
        lenient().when(people.shopId()).thenReturn(1L);
    }

    private static Campaign chienDich(String trangThai, LocalDateTime batDau, LocalDateTime ketThuc) {
        return new Campaign(3, "Tuần lễ trái cây", null, "Mô tả", batDau, ketThuc, trangThai, 2);
    }

    private static CampaignRequest yeuCau(String batDau, String ketThuc, List<Long> sanPham) {
        return new CampaignRequest("Tuần lễ trái cây", null, "Mô tả", batDau, ketThuc, sanPham, null);
    }

    @Test
    void ketThucTruocBatDauTraBadRequest() {
        var error = assertThrows(ApiException.class,
                () -> service.create(yeuCau("2030-05-10", "2030-05-01", List.of(1L))));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("ket_thuc", error.field());
    }

    @Test
    void taoMacDinhLaNhap() {
        // Ngày nhập là giờ Việt Nam; insert nhận giờ UTC nên lùi 7 tiếng.
        when(campaigns.insert(1, "Tuần lễ trái cây", null, "Mô tả",
                LocalDateTime.parse("2030-04-30T17:00"), LocalDateTime.parse("2030-05-09T17:00"), "draft"))
                .thenReturn(7L);
        assertEquals(7, service.create(yeuCau("2030-05-01", "2030-05-10", List.of(1L, 2L))));
        verify(campaigns).thaySanPham(7, List.of(1L, 2L));
    }

    @Test
    void khongSuaChienDichDaKetThuc() {
        when(campaigns.motCuaShop(1, 3)).thenReturn(Optional.of(
                chienDich("ended", NOW.minusDays(10), NOW.minusDays(1))));
        var error = assertThrows(ApiException.class,
                () -> service.update(3, yeuCau("2030-05-01", "2030-05-10", List.of(1L))));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(campaigns, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void khongChayChienDichDaQuaHan() {
        when(campaigns.motCuaShop(1, 3)).thenReturn(Optional.of(
                chienDich("draft", NOW.minusDays(10), NOW.minusDays(1))));
        var error = assertThrows(ApiException.class, () -> service.doiTrangThai(3, "active"));
        assertEquals(HttpStatus.CONFLICT, error.status());
        assertEquals("ket_thuc", error.field());
    }

    @Test
    void chayChienDichTrongHan() {
        when(campaigns.motCuaShop(1, 3)).thenReturn(Optional.of(
                chienDich("draft", NOW.minusDays(1), NOW.plusDays(5))));
        when(campaigns.doiTrangThai(1, 3, "draft", "active")).thenReturn(1);
        service.doiTrangThai(3, "active");
        verify(campaigns).doiTrangThai(1, 3, "draft", "active");
    }

    @Test
    void ngaySaiDinhDangTraBadRequest() {
        var error = assertThrows(ApiException.class,
                () -> service.create(yeuCau("01/05/2030", "2030-05-10", List.of(1L))));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("bat_dau", error.field());
    }
}
