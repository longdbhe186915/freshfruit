package com.group6.freshfruit.service.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.reward.PointRuleRequest;
import com.group6.freshfruit.repository.reward.PointConfigRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** Cấu hình điểm: ghi đủ ba khóa, đọc lại đúng shop, và giá trị biên bị chặn ở tầng DTO. */
@ExtendWith(MockitoExtension.class)
class PointConfigServiceTest {

    @Mock PointConfigRepository settings;
    @Mock UserRepository people;
    @InjectMocks PointConfigService service;

    @Test
    void luuGhiCaBaKhoa() {
        when(people.shopId()).thenReturn(1L);
        when(settings.doc(1L)).thenReturn(new PointConfigRepository.QuyTacDiem(20000, 500, 30));
        var form = form(List.of(
                new PointRuleRequest.HangRequest("member", 0L, new BigDecimal("1.0")),
                new PointRuleRequest.HangRequest("silver", 500L, new BigDecimal("1.2")),
                new PointRuleRequest.HangRequest("gold", 1000L, new BigDecimal("1.5")),
                new PointRuleRequest.HangRequest("diamond", 2000L, new BigDecimal("2.0"))));
        var rule = service.luu(form);
        assertEquals(20000, rule.diemMoiVnd());
        assertEquals(500, rule.vndMoiDiem());
        assertEquals(30, rule.tranPhanTram());
        verify(settings).ghi(1L, PointConfigRepository.TICH, new BigDecimal("20000"));
        verify(settings).ghi(1L, PointConfigRepository.DOI, new BigDecimal("500"));
        verify(settings).ghi(1L, PointConfigRepository.TRAN_PCT, new BigDecimal("30"));
        verify(settings).ghiHang(1L, "member", 0, new BigDecimal("1.0"));
        verify(settings).ghiHang(1L, "silver", 500, new BigDecimal("1.2"));
        verify(settings).ghiHang(1L, "gold", 1000, new BigDecimal("1.5"));
        verify(settings).ghiHang(1L, "diamond", 2000, new BigDecimal("2.0"));
    }

    @Test
    void khongLuuNeuNguongKhongTangNghiemNgat() {
        var tiers = List.of(
                new PointRuleRequest.HangRequest("member", 0L, new BigDecimal("1.0")),
                new PointRuleRequest.HangRequest("silver", 500L, new BigDecimal("1.2")),
                new PointRuleRequest.HangRequest("gold", 500L, new BigDecimal("1.5")),
                new PointRuleRequest.HangRequest("diamond", 2000L, new BigDecimal("2.0")));

        var error = assertThrows(ApiException.class, () -> service.luu(form(tiers)));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(settings, never()).ghiHang(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void khongLuuHeSoVuotTran() {
        var tiers = List.of(
                new PointRuleRequest.HangRequest("member", 0L, new BigDecimal("1.0")),
                new PointRuleRequest.HangRequest("silver", 500L, new BigDecimal("1.2")),
                new PointRuleRequest.HangRequest("gold", 1000L, new BigDecimal("1.5")),
                new PointRuleRequest.HangRequest("diamond", 2000L, new BigDecimal("10.01")));

        var error = assertThrows(ApiException.class, () -> service.luu(form(tiers)));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(settings, never()).ghiHang(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void khongLuuNguongQuaGioiHanSoNguyenAnToan() {
        var tiers = List.of(
                new PointRuleRequest.HangRequest("member", 0L, new BigDecimal("1.0")),
                new PointRuleRequest.HangRequest("silver", 9_007_199_254_740_992L, new BigDecimal("1.2")),
                new PointRuleRequest.HangRequest("gold", 9_007_199_254_740_993L, new BigDecimal("1.5")),
                new PointRuleRequest.HangRequest("diamond", 9_007_199_254_740_994L, new BigDecimal("2.0")));

        var error = assertThrows(ApiException.class, () -> service.luu(form(tiers)));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(settings, never()).ghiHang(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any());
    }

    private static PointRuleRequest form(List<PointRuleRequest.HangRequest> tiers) {
        return new PointRuleRequest(new BigDecimal("20000"), new BigDecimal("500"), 30, tiers);
    }
}
