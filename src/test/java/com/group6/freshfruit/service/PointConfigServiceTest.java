package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.dto.PointRuleRequest;
import com.group6.freshfruit.repository.PointConfigRepository;
import com.group6.freshfruit.repository.UserRepository;
import java.math.BigDecimal;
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
        var form = new PointRuleRequest(new BigDecimal("20000"), new BigDecimal("500"), 30);
        var rule = service.luu(form);
        assertEquals(20000, rule.diemMoiVnd());
        assertEquals(500, rule.vndMoiDiem());
        assertEquals(30, rule.tranPhanTram());
        verify(settings).ghi(1L, PointConfigRepository.TICH, new BigDecimal("20000"));
        verify(settings).ghi(1L, PointConfigRepository.DOI, new BigDecimal("500"));
        verify(settings).ghi(1L, PointConfigRepository.TRAN_PCT, new BigDecimal("30"));
    }
}
