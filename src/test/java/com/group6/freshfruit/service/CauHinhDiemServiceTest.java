package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.dto.QuyTacDiemRequest;
import com.group6.freshfruit.repository.CauHinhDiemRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** Cấu hình điểm: ghi đủ ba khóa, đọc lại đúng shop, và giá trị biên bị chặn ở tầng DTO. */
@ExtendWith(MockitoExtension.class)
class CauHinhDiemServiceTest {

    @Mock CauHinhDiemRepository settings;
    @Mock NguoiDungRepository people;
    @InjectMocks CauHinhDiemService service;

    @Test
    void luuGhiCaBaKhoa() {
        when(people.shopId()).thenReturn(1L);
        when(settings.doc(1L)).thenReturn(new CauHinhDiemRepository.QuyTacDiem(20000, 500, 30));
        var form = new QuyTacDiemRequest(new BigDecimal("20000"), new BigDecimal("500"), 30);
        var rule = service.luu(form);
        assertEquals(20000, rule.diemMoiVnd());
        assertEquals(500, rule.vndMoiDiem());
        assertEquals(30, rule.tranPhanTram());
        verify(settings).ghi(1L, CauHinhDiemRepository.TICH, new BigDecimal("20000"));
        verify(settings).ghi(1L, CauHinhDiemRepository.DOI, new BigDecimal("500"));
        verify(settings).ghi(1L, CauHinhDiemRepository.TRAN_PCT, new BigDecimal("30"));
    }
}
