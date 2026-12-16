package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.MuaVuRequest;
import com.group6.freshfruit.dto.ThuHoachRequest.QuyetDinh;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.TrangTraiRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MuaVuServiceTest {
    private static final LocalDate START = LocalDate.of(2026, 12, 1);
    private static final List<Map<String, Object>> STAGES = List.of(
            Map.of("id", 1L, "name", "Ươm", "expected_days", 2),
            Map.of("id", 2L, "name", "Ra lá", "expected_days", 3));

    private Map<String, Object> progress(int day, int age, long stage) {
        var row = new HashMap<String, Object>();
        row.put("status_code", "growing");
        row.put("start_date", START.toString());
        row.put("expected_harvest_date", START.plusDays(10).toString());
        if (stage > 0) {
            row.put("stage_id", stage);
            row.put("last_record", START.plusDays(day - age).toString());
        }
        return MuaVuService.withProgress(row, STAGES, START.plusDays(day));
    }

    @Test
    void thucTeKhongSuyRaTuNgay() {
        var missing = progress(4, 0, 0);
        assertEquals("Ra lá", missing.get("expected_stage"));
        assertNull(missing.get("stage_name"));
        assertEquals("unknown", missing.get("progress_status"));
        assertFalse(missing.containsKey("progress_percent"));
        assertEquals("Ươm", progress(4, 1, 1).get("stage_name"));
    }

    @Test
    void ngayChuyenGiaiDoanVaNhatKyCu() {
        assertEquals("ok", progress(3, 1, 1).get("progress_status"));
        assertEquals("early", progress(3, 0, 2).get("progress_status"));
        assertEquals("behind", progress(4, 2, 1).get("progress_status"));
        assertEquals("stale", progress(4, 3, 1).get("progress_status"));
        assertEquals("ok", progress(10, 0, 2).get("progress_status"));
        assertEquals("late", progress(11, 5, 1).get("progress_status"));
    }

    @Test
    void tinhSoCayNguyenTheoMatDo() {
        assertEquals(12, MuaVuService.plantCount(new BigDecimal("10.5"), new BigDecimal("1.2")));
        assertThrows(LoiApiException.class, () -> MuaVuService.plantCount(BigDecimal.ONE, new BigDecimal("0.1")));
    }

    @Test
    void khongNgungNhaKinhDangTrongVaKhongXoaQuyTrinhDaDung() {
        var repo = mock(TrangTraiRepository.class);
        var catalog = new TrangTraiService(repo, mock(SanPhamRepository.class));
        when(repo.rows(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("id", 5L)));
        for (String status : List.of("inactive", "maintenance")) {
            var error = assertThrows(LoiApiException.class, () -> catalog.setGreenhouseStatus(5, status));
            assertEquals(409, error.status().value());
        }
        assertThrows(LoiApiException.class, () -> catalog.deleteProcedure(5));
        verify(repo, never()).update(anyString(), any(Object[].class));
    }

    private MuaVuRequest plan(long house) {
        return new MuaVuRequest(house, 1L, 2L, START, START.plusDays(10), null);
    }

    @Test
    void khoaTheoIdTraTheoThuTuChon() {
        var service = spy(new MuaVuService(null, null, null, null));
        var a = plan(1);
        var b = plan(2);
        doReturn(11L).when(service).create(a);
        doReturn(22L).when(service).create(b);
        assertEquals(List.of(22L, 11L), service.createMany(List.of(b, a)));
        var order = inOrder(service);
        order.verify(service).create(a);
        order.verify(service).create(b);
    }

    @Test
    void loiNhaThuHaiHuyCaGiaoDich() {
        var manager = mock(PlatformTransactionManager.class);
        var tx = mock(TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(tx);
        var advice = new TransactionInterceptor();
        advice.setTransactionManager(manager);
        advice.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var target = spy(new MuaVuService(null, null, null, null));
        doReturn(11L).when(target).create(plan(1));
        doThrow(LoiApiException.conflict("greenhouse_id", "Nhà kính đang bận.")).when(target).create(plan(2));
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(advice);
        var service = (MuaVuService) proxy.getProxy();
        assertThrows(LoiApiException.class, () -> service.createMany(List.of(plan(1), plan(2))));
        var order = inOrder(manager, target);
        order.verify(manager).getTransaction(any());
        order.verify(target).create(plan(1));
        order.verify(target).create(plan(2));
        order.verify(manager).rollback(tx);
        verify(manager, never()).commit(any());
    }

    @Test
    void tuChoiNhaKinhTrungTruocKhiGhi() {
        var service = spy(new MuaVuService(null, null, null, null));
        assertThrows(LoiApiException.class, () -> service.createMany(List.of(plan(1), plan(1))));
        verify(service, never()).create(any());
    }

    @Test
    void khongDuyetKhiConSuCo() {
        var farm = mock(TrangTraiRepository.class);
        var products = mock(SanPhamRepository.class);
        var service = new ThuHoachService(farm, products, null, null);
        when(farm.rows(startsWith("SELECT c.id"), eq(2L), eq(0L))).thenReturn(List.of(Map.of("id", 5L)));
        when(farm.rows(startsWith("SELECT id FROM farm_records"), eq(5L))).thenReturn(List.of(Map.of("id", 9L)));
        var error = assertThrows(LoiApiException.class, () -> service.decide(2, new QuyetDinh("approved", null), "user"));
        assertTrue(error.getMessage().contains("sự cố"));
        verify(farm, never()).update(anyString(), any(Object[].class));
    }
}
