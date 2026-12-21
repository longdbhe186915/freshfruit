package com.group6.freshfruit.service.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.order.OrderPreviewRequest;
import com.group6.freshfruit.dto.order.PlaceOrderRequest;
import com.group6.freshfruit.util.TimeUtil;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.account.AddressRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import com.group6.freshfruit.service.complaint.KhieuNaiService;
import com.group6.freshfruit.service.delivery.ShippingFee;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.promotion.VoucherService;
import com.group6.freshfruit.service.review.ReviewService;
import com.group6.freshfruit.service.reward.RewardPointService;

/** Đơn của tôi: khách chỉ thao tác đơn của mình; đơn guest cùng SĐT chỉ lộ vài cột tóm tắt. */
class MyOrdersTest {

    private static final String EMAIL = "khach@x.vn";

    OrderRepository orders;
    UserRepository people;
    ComboRepository combos;
    KhieuNaiService complaints;
    ReviewService reviews;
    OrderService service;

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepository.class);
        people = mock(UserRepository.class);
        combos = mock(ComboRepository.class);
        complaints = mock(KhieuNaiService.class);
        reviews = mock(ReviewService.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(7L));
        service = new OrderService(orders, mock(CartRepository.class), mock(AddressRepository.class), people,
                mock(VoucherService.class), mock(RewardPointService.class), combos,
                Clock.systemUTC(), mock(NotificationService.class), complaints, reviews,
                BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
    }

    @Test
    void canPreviewAndPlaceOrderAt2330VietnamTime() {
        var cart = mock(CartRepository.class);
        var addresses = mock(AddressRepository.class);
        var points = mock(RewardPointService.class);
        var date = LocalDate.of(2026, 12, 16);
        var clock = Clock.fixed(date.atTime(23, 30).atZone(TimeUtil.VN).toInstant(), TimeUtil.VN);
        var checkout = new OrderService(orders, cart, addresses, people, mock(VoucherService.class),
                points, combos, clock, mock(NotificationService.class), complaints, reviews, BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
        var price = BigDecimal.valueOf(50000);
        when(cart.items(7L)).thenReturn(List.of(Map.of("sku_id", 9L, "so_luong", 1, "gia_hien_tai", price, "con_ban", true)));
        when(addresses.find(7L, 1L)).thenReturn(Optional.of(Map.of("vung_id", 2L)));
        when(addresses.zone(2L)).thenReturn(Optional.of(Map.of("phi_ship", BigDecimal.ZERO)));
        when(points.tinhDiem(7L, price, 0)).thenReturn(new RewardPointService.KetQuaDiem(0, 0, BigDecimal.ZERO, 0, 0));
        when(orders.lotsFor(9L, date)).thenReturn(List.of(new OrderRepository.LoCon(3L, 1, BigDecimal.ZERO, true)));

        assertEquals(price.add(ShippingFee.PHI_CO_DINH), checkout.tinhTam(new OrderPreviewRequest(1L, null, 0), EMAIL).tongTien());
        var stale = new PlaceOrderRequest(1L, "cod", "late-order", null, 0, BigDecimal.valueOf(40000));
        assertEquals("PRICE_CHANGED", assertThrows(ApiException.class, () -> checkout.place(stale, EMAIL)).code());
        long id = checkout.place(new PlaceOrderRequest(1L, "cod", "late-order", null, 0, price), EMAIL);
        verify(orders).insertItem(id, 9L, 1, price, price);
    }

    @Test
    void datDonKhoaGioTruocRoiMoiDocGioTrongThiBao409() {
        // Tab kia vừa đặt xong: sau khi chờ khóa giỏ, giỏ đã trống.
        var cart = mock(CartRepository.class);
        var checkout = new OrderService(orders, cart, mock(AddressRepository.class), people, mock(VoucherService.class),
                mock(RewardPointService.class), combos, Clock.systemUTC(), mock(NotificationService.class), complaints, reviews,
                BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
        when(cart.items(7L)).thenReturn(List.of());
        var loi = assertThrows(ApiException.class, () -> checkout.place(new PlaceOrderRequest(1L, "cod", "tab-2"), EMAIL));
        assertEquals(HttpStatus.CONFLICT, loi.status());
        assertEquals("Giỏ hàng đang trống.", loi.getMessage());
        var thuTu = inOrder(cart, people); // khóa giỏ trước cả câu đọc user (ảnh REPEATABLE READ chụp ở câu đọc đầu tiên)
        thuTu.verify(cart).khoaGio(EMAIL);
        thuTu.verify(people).userId(EMAIL);
        thuTu.verify(cart).items(7L);
    }

    @Test
    void donTren5TrieuKhongDatCodDuoc() {
        var cart = mock(CartRepository.class);
        var addresses = mock(AddressRepository.class);
        var points = mock(RewardPointService.class);
        var checkout = new OrderService(orders, cart, addresses, people, mock(VoucherService.class),
                points, combos, Clock.systemUTC(), mock(NotificationService.class), complaints, mock(ReviewService.class), BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
        var price = new BigDecimal("5000001");
        when(cart.items(7L)).thenReturn(List.of(Map.of("sku_id", 9L, "so_luong", 1, "gia_hien_tai", price, "con_ban", true)));
        when(addresses.find(7L, 1L)).thenReturn(Optional.of(Map.of("vung_id", 2L)));
        when(addresses.zone(2L)).thenReturn(Optional.of(Map.of("phi_ship", BigDecimal.ZERO)));
        when(points.tinhDiem(7L, price, 0)).thenReturn(new RewardPointService.KetQuaDiem(0, 0, BigDecimal.ZERO, 0, 0));

        var loi = assertThrows(ApiException.class, () -> checkout.place(new PlaceOrderRequest(1L, "cod", "cod-lon"), EMAIL));
        assertEquals("phuong_thuc", loi.field());
        assertEquals(OrderService.COD_TOI_DA, checkout.tinhTam(new OrderPreviewRequest(1L, null, 0), EMAIL).codToiDa());
        verify(orders, never()).insertOrder(anyLong(), any(), anyLong(), any(), anyLong(), any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), any());
    }

    @Test
    void voucherAndPointsApplyAfterThePromotionalPrice() {
        var cart = mock(CartRepository.class);
        var addresses = mock(AddressRepository.class);
        var vouchers = mock(VoucherRepository.class);
        var points = mock(RewardPointService.class);
        var date = LocalDate.of(2026, 12, 16);
        var clock = Clock.fixed(date.atStartOfDay(TimeUtil.VN).toInstant(), TimeUtil.VN);
        var checkout = new OrderService(orders, cart, addresses, people, new VoucherService(vouchers, people, points),
                points, combos, clock, mock(NotificationService.class), complaints, reviews, BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
        var sale = BigDecimal.valueOf(40000);
        var net = BigDecimal.valueOf(36000);
        when(cart.items(7L)).thenReturn(List.of(Map.of("sku_id", 9L, "so_luong", 1, "gia_goc", BigDecimal.valueOf(50000),
                "gia_hien_tai", sale, "con_ban", true)));
        when(addresses.find(7L, 1L)).thenReturn(Optional.of(Map.of("vung_id", 2L)));
        when(addresses.zone(2L)).thenReturn(Optional.of(Map.of("phi_ship", BigDecimal.ZERO)));
        when(vouchers.apDungDuoc(21L, 7L)).thenReturn(Optional.of(new VoucherRepository.VoucherApDung(
                21L, "TEN", "percent", BigDecimal.TEN, null, sale, null, 10, 0, 1, 0, List.of(), false)));
        when(points.tinhDiem(7L, net, 0)).thenReturn(new RewardPointService.KetQuaDiem(0, 0, BigDecimal.ZERO, 0, 0));
        when(orders.lotsFor(9L, date)).thenReturn(List.of(new OrderRepository.LoCon(3L, 1, BigDecimal.ZERO, true)));

        var preview = checkout.tinhTam(new OrderPreviewRequest(1L, 21L, 0), EMAIL);
        assertEquals(sale, preview.tamTinh());
        assertEquals(BigDecimal.valueOf(4000), preview.giamVoucher());
        assertEquals(net.add(ShippingFee.PHI_CO_DINH), preview.tongTien());
        long id = checkout.place(new PlaceOrderRequest(1L, "cod", "promo-order", 21L, 0, sale), EMAIL);
        verify(vouchers).lockForUse(21L);
        verify(orders).insertItem(id, 9L, 1, sale, net);
    }

    private static Map<String, Object> dong(long id, long userId) {
        Map<String, Object> r = new HashMap<>();
        r.put("id", id);
        r.put("user_id", userId);
        r.put("ma", "DH-" + id);
        r.put("trang_thai", "pending_confirm");
        r.put("ngay_dat", "2026-12-15T03:00");
        r.put("ngay_giao", LocalDate.of(2026, 12, 16));
        r.put("tong_tien", new BigDecimal("150000"));
        r.put("khach", "Người đặt khác");
        r.put("sdt_khach", "0911111111");
        r.put("dia_chi", "1 Phố Thử");
        return r;
    }

    @Test
    void hanThanhToanTraIsoUtcODanhSachVaChiTiet() {
        var row = dong(1L, 7L);
        row.put("han_thanh_toan", LocalDateTime.of(2026, 12, 15, 3, 20, 5)); // cột UTC
        when(orders.list(7L, null)).thenReturn(List.of(row));
        when(orders.ownerOf(1L)).thenReturn(Optional.of(7L));
        when(orders.find(1L)).thenReturn(Optional.of(row));

        assertEquals("2026-12-15T03:20:05Z", service.lichSuMua(EMAIL).get(0).get("han_thanh_toan"));
        assertEquals("2026-12-15T03:20:05Z", service.detailForCustomer(1L, EMAIL).get("han_thanh_toan"));

        var cod = dong(2L, 7L);
        cod.put("han_thanh_toan", null);
        when(orders.list(7L, null)).thenReturn(List.of(cod));
        assertEquals(null, service.lichSuMua(EMAIL).get(0).get("han_thanh_toan"), "đơn COD không có hạn");
    }

    @Test
    @SuppressWarnings("unchecked")
    void chiTietComboLietKeMonBenTrong() {
        when(orders.ownerOf(1L)).thenReturn(Optional.of(7L));
        when(orders.find(1L)).thenReturn(Optional.of(dong(1L, 7L)));
        Map<String, Object> sku = new HashMap<>(Map.of("id", 10L, "sku", "CAM-1KG", "ten", "Cam", "so_luong", 1));
        Map<String, Object> combo = new HashMap<>(Map.of("id", 11L, "combo_id", 3L, "ten", "Combo sáng", "so_luong", 2));
        combo.put("sku", null);
        when(orders.items(1L)).thenReturn(List.of(sku, combo));
        when(combos.thanhPhan(3L)).thenReturn(List.of(
                new ComboRepository.ThanhPhan(21L, "TAO-500G", "Táo", new BigDecimal("500"), "g", 2),
                new ComboRepository.ThanhPhan(22L, "CAM-1KG", "Cam", BigDecimal.ONE, "kg", 1)));

        var dong = (List<Map<String, Object>>) service.detailForCustomer(1L, EMAIL).get("dong");

        assertTrue(!dong.get(0).containsKey("thanh_phan"), "dòng SKU không có thành phần");
        assertEquals(List.of(Map.of("ten", "Táo", "sku", "TAO-500G", "so_luong", 4), Map.of("ten", "Cam", "sku", "CAM-1KG", "so_luong", 2)),
                dong.get(1).get("thanh_phan"), "số món = số trong combo × 2 combo");
    }

    @Test
    void donNguoiKhacTra404() {
        when(orders.ownerOf(5L)).thenReturn(Optional.of(9L));

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.detailForCustomer(5L, EMAIL)).status());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.cancel(5L, "đổi ý", EMAIL)).status());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.confirmReceived(5L, EMAIL)).status());
        verify(orders, never()).find(anyLong());
        verify(orders, never()).changeStatus(anyLong(), anyString(), anyString(), any(), anyLong());
        verifyNoInteractions(complaints, reviews);
    }

    @Test
    @SuppressWarnings("unchecked")
    void chiTietDonTraThongTinThoiHanKhieuNaiTuService() {
        when(orders.ownerOf(1L)).thenReturn(Optional.of(7L));
        when(orders.find(1L)).thenReturn(Optional.of(dong(1L, 7L)));
        when(complaints.thongTinChoDon(1L, 7L)).thenReturn(Map.of(
                "so_gio", 24,
                "trang_thai_thoi_han", "CON_HAN",
                "du_dieu_kien", true,
                "giao_thanh_cong_luc", "2026-12-16T06:10:21.000000Z",
                "han_khieu_nai", "2026-12-17T06:10:21.000000Z"));

        var detail = service.detailForCustomer(1L, EMAIL);
        var kn = (Map<String, Object>) detail.get("khieu_nai");
        assertEquals("CON_HAN", kn.get("trang_thai_thoi_han"));
        assertEquals(true, kn.get("du_dieu_kien"));
        assertEquals("2026-12-17T06:10:21.000000Z", kn.get("han_khieu_nai"));
        verify(complaints).thongTinChoDon(1L, 7L);
    }
}
