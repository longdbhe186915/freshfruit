package com.group6.freshfruit.service.order;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.account.AddressRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.order.OrderRepository.Giu;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.group6.freshfruit.service.complaint.KhieuNaiService;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.promotion.VoucherService;
import com.group6.freshfruit.service.review.ReviewService;
import com.group6.freshfruit.service.reward.RewardPointService;

/** Chuỗi hủy đơn quá hạn: chỉ khi UPDATE có điều kiện hủy được thì mới nhả hàng và hoàn điểm. */
class OverdueCancelTest {

    /** 10:00 giờ Việt Nam = 03:00 UTC; cột datetime lưu UTC. */
    private static final LocalDateTime BAY_GIO_UTC = LocalDateTime.of(2026, 12, 13, 3, 0);
    private static final Clock CLOCK = Clock.fixed(BAY_GIO_UTC.toInstant(ZoneOffset.UTC), TimeUtil.VN);

    OrderRepository orders;
    UserRepository people;
    RewardPointService points;
    OrderService service;
    NotificationService notifications;

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepository.class);
        people = mock(UserRepository.class);
        points = mock(RewardPointService.class);
        service = new OrderService(orders, mock(CartRepository.class), mock(AddressRepository.class), people,
                mock(VoucherService.class), points, mock(ComboRepository.class), CLOCK,
                notifications = mock(NotificationService.class), mock(KhieuNaiService.class),
                mock(ReviewService.class), BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
    }

    @Test
    void huyDuocThiNhaHangVaHoanDiem() {
        when(orders.cancelOverdue(9L, BAY_GIO_UTC)).thenReturn(1);
        when(orders.ownerOf(9L)).thenReturn(Optional.of(7L));
        when(orders.holds(9L)).thenReturn(List.of(new Giu(11L, 21L, 2), new Giu(12L, 22L, 1)));
        when(people.shopId()).thenReturn(1L);
        when(orders.insertDoc(eq(1L), anyString(), eq("release"), eq(9L), eq(7L))).thenReturn(50L);

        assertTrue(service.huyQuaHan(9L));

        verify(orders).insertDocLine(50L, 11L, 21L, -2, 9L);
        verify(orders).insertDocLine(50L, 12L, 22L, -1, 9L);
        verify(points).hoanDiemKhiHuy(9L);
        verify(notifications).gui(eq(7L), eq("order_status"), anyString(), eq(com.group6.freshfruit.repository.order.OrderRepository.LY_DO_QUA_HAN), anyString());
        verify(notifications, never()).guiChoVaiTro(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void moDanhSachDonThiHuyLuonDonQuaHanCuaKhach() {
        when(people.userId("khach@x.vn")).thenReturn(Optional.of(7L));
        when(orders.overdueOnlineOfUser(7L, BAY_GIO_UTC)).thenReturn(List.of(9L));
        when(orders.cancelOverdue(9L, BAY_GIO_UTC)).thenReturn(1);
        when(orders.ownerOf(9L)).thenReturn(Optional.of(7L));

        service.lichSuMua("khach@x.vn");

        verify(orders).cancelOverdue(9L, BAY_GIO_UTC);
        verify(points).hoanDiemKhiHuy(9L);
    }

    @Test
    void khachHuyDonChuaTraThiKhongBaoShop() {
        when(people.userId("khach@x.vn")).thenReturn(Optional.of(7L));
        when(orders.ownerOf(9L)).thenReturn(Optional.of(7L));
        when(orders.status(9L)).thenReturn(Optional.of("pending_payment"));
        when(orders.changeStatus(9L, "pending_payment", "cancelled", "Khách hủy đơn", 7L)).thenReturn(1);

        service.cancel(9L, null, "khach@x.vn");

        verify(notifications, never()).guiChoVaiTro(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void khachHuyDonChoXacNhanThiBaoShop() {
        when(people.userId("khach@x.vn")).thenReturn(Optional.of(7L));
        when(orders.ownerOf(9L)).thenReturn(Optional.of(7L));
        when(orders.status(9L)).thenReturn(Optional.of("pending_confirm"));
        when(orders.changeStatus(9L, "pending_confirm", "cancelled", "Khách hủy đơn", 7L)).thenReturn(1);

        service.cancel(9L, null, "khach@x.vn");

        verify(notifications).guiChoVaiTro(eq("shop_owner"), eq("order_status"), anyString(), eq("Lý do: Khách hủy đơn"), anyString());
    }

    @Test
    void datOnlineChiBaoKhachHanThanhToan() {
        // Hạn 03:20 UTC = 10:20 giờ Việt Nam.
        service.baoDatDon(9L, "DH-1", 7L, BAY_GIO_UTC.plusMinutes(20));
        verify(notifications).gui(eq(7L), eq("order_status"), eq("Đơn DH-1 chờ thanh toán"),
                eq("Hãy thanh toán trước 10:20 13/12/2026, quá hạn đơn sẽ tự hủy."), anyString());
        verify(notifications, never()).guiChoVaiTro(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void datCodBaoKhachVaShopNgay() {
        service.baoDatDon(9L, "DH-1", 7L, null);
        verify(notifications).gui(eq(7L), eq("order_status"), eq("Đặt đơn DH-1 thành công"), anyString(), anyString());
        verify(notifications).guiChoVaiTro(eq("shop_owner"), eq("order_status"), eq("Đơn hàng mới DH-1"), anyString(), anyString());
    }

    @Test
    void jobSoHanBangDongHoJavaDoiSangUtc() {
        // SQL lọc `payment_due_at < ?`: hạn 02:59:59 (quá 1 giây) bị chọn và hủy, hạn đúng 03:00:00 thì chưa.
        service.donQuaHan(100);
        verify(orders).overdueOnline(BAY_GIO_UTC, 100);
        service.huyQuaHan(9L);
        verify(orders).cancelOverdue(9L, BAY_GIO_UTC);
    }

    @Test
    void donVuaThanhToanThiKhongLamGi() {
        when(orders.cancelOverdue(9L, BAY_GIO_UTC)).thenReturn(0);

        assertFalse(service.huyQuaHan(9L));

        verify(orders, never()).insertDoc(anyLong(), anyString(), anyString(), anyLong(), anyLong());
        verify(orders, never()).insertDocLine(anyLong(), anyLong(), anyLong(), anyInt(), anyLong());
        verify(points, never()).hoanDiemKhiHuy(anyLong());
        verify(notifications, never()).gui(anyLong(), anyString(), anyString(), anyString(), anyString());
    }
}
