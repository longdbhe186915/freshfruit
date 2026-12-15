package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.HoanTatGiaoRequest;
import com.group6.freshfruit.repository.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class GiaoHangCodServiceTest {
    final GiaoHangRepository shipping = mock(GiaoHangRepository.class);
    final DonHangRepository orders = mock(DonHangRepository.class);
    final NguoiDungRepository users = mock(NguoiDungRepository.class);
    final ThongBaoService notifications = mock(ThongBaoService.class);
    final GiaoHangService service = new GiaoHangService(shipping, orders, users, new ObjectMapper(), notifications);

    Map<String, Object> shipment(String method) {
        return Map.of("id", 1L, "don_id", 10L, "ma_don", "DH-TEST", "nhan_vien_id", 5L,
                "trang_thai", "in_transit", "phuong_thuc", method, "tong_tien", new BigDecimal("100000"));
    }
    HoanTatGiaoRequest success(BigDecimal amount) {
        return new HoanTatGiaoRequest("success", null, List.of("/uploads/proof.webp"), "Đã nhận tiền", amount);
    }
    @BeforeEach void setup() {
        when(users.userId("driver@test")).thenReturn(Optional.of(5L));
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("cod")));
        when(shipping.finishAttempt(eq(1L), anyString(), any(), any(), any(), any())).thenReturn(1);
        when(shipping.moveShipment(1L, "in_transit", "delivered")).thenReturn(1);
        when(orders.changeStatus(10L, "delivering", "delivered", null, 5L)).thenReturn(1);
        when(orders.ownerOf(10L)).thenReturn(Optional.of(6L));
    }
    void noWrites() {
        verify(shipping, never()).finishAttempt(anyLong(), any(), any(), any(), any(), any());
        verify(shipping, never()).moveShipment(anyLong(), any(), any());
        verifyNoInteractions(orders, notifications);
    }
    @Test void missingNegativeUnderpaidAndOverpaidCodDoNotWrite() {
        for (BigDecimal amount : Arrays.asList(null, new BigDecimal("-1"), new BigDecimal("99999"), new BigDecimal("100001"))) {
            var error = assertThrows(LoiApiException.class, () -> service.finish(1L, success(amount), "driver@test"));
            assertEquals("cod_thu", error.field());
        }
        noWrites();
    }
    @Test void correctCodWithoutProofDoesNotWrite() {
        for (List<String> photos : Arrays.asList(null, List.<String>of(), List.of(" "))) {
            var form = new HoanTatGiaoRequest("success", null, photos, null, new BigDecimal("100000"));
            assertEquals("anh", assertThrows(LoiApiException.class, () -> service.finish(1L, form, "driver@test")).field());
        }
        noWrites();
    }
    @Test void exactCodSavesActualInputAndMarksPaid() {
        BigDecimal entered = new BigDecimal("100000.00");
        service.finish(1L, success(entered), "driver@test");
        verify(shipping).finishAttempt(1L, "success", null, entered, "[\"/uploads/proof.webp\"]", "Đã nhận tiền");
        verify(orders).setPaymentStatus(10L, "paid");
        verify(notifications).gui(eq(6L), eq("order_status"), anyString(), anyString(), anyString());
    }
    @Test void onlineSuccessHasNoCodOrPaymentRewrite() {
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("online")));
        service.finish(1L, success(null), "driver@test");
        verify(shipping).finishAttempt(eq(1L), eq("success"), isNull(), isNull(), anyString(), any());
        verify(orders, never()).setPaymentStatus(anyLong(), anyString());
    }
    @Test void onlineAndFailedDeliveryRejectCod() {
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("online")));
        assertEquals("cod_thu", assertThrows(LoiApiException.class,
                () -> service.finish(1L, success(new BigDecimal("100000")), "driver@test")).field());
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("cod")));
        assertEquals("cod_thu", assertThrows(LoiApiException.class,
                () -> service.finish(1L, new HoanTatGiaoRequest("failed", "other", null, null, BigDecimal.ZERO), "driver@test")).field());
        noWrites();
    }
    @Test void lostAttemptOrShipmentStateDoesNotMarkPaid() {
        when(shipping.finishAttempt(eq(1L), anyString(), any(), any(), any(), any())).thenReturn(0);
        assertThrows(LoiApiException.class, () -> service.finish(1L, success(new BigDecimal("100000")), "driver@test"));
        verifyNoInteractions(orders, notifications);
        when(shipping.finishAttempt(eq(1L), anyString(), any(), any(), any(), any())).thenReturn(1);
        when(shipping.moveShipment(1L, "in_transit", "delivered")).thenReturn(0);
        assertThrows(LoiApiException.class, () -> service.finish(1L, success(new BigDecimal("100000")), "driver@test"));
        verifyNoInteractions(orders, notifications);
    }
    @Test void anotherDriverCannotFinishOrReadMoney() {
        when(users.userId("other@test")).thenReturn(Optional.of(9L));
        assertThrows(LoiApiException.class, () -> service.finish(1L, success(new BigDecimal("100000")), "other@test"));
        noWrites();
    }
}
