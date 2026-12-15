package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.PlaceOrderRequest;
import com.group6.freshfruit.dto.OrderPreviewRequest;
import com.group6.freshfruit.repository.AddressRepository;
import com.group6.freshfruit.repository.OrderRepository;
import com.group6.freshfruit.repository.OrderRepository.Giu;
import com.group6.freshfruit.repository.CartRepository;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.util.DocumentCode;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vòng đời đơn: đặt hàng từ giỏ (giữ tồn theo lô hạn gần nhất), hủy, duyệt, từ chối, xác nhận đã nhận.
 * Tồn do sổ kho giữ: đặt đơn ghi phiếu "giữ", hủy hoặc từ chối ghi phiếu "nhả".
 * LUỒNG: customer/checkout, customer/order, shop-owner/order -> OrderController -> OrderService -> OrderRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Trạng thái đơn đổi bằng UPDATE có điều kiện "WHERE status_code = trạng thái cũ"; mỗi hàm tự cố định trạng thái đi và đến vì DB không chặn cạnh sai. Trigger DB tự ghi order_status_history, đừng INSERT lịch sử.
 * - Đặt đơn và hủy/từ chối phải ghi phiếu kho giữ/nhả trong CÙNG transaction. Quên nhả hàng khi thêm đường hủy mới sẽ làm hàng bị giữ mãi.
 * - Đơn online: place() ghi `pending_payment`, payment_due_at = bean Clock (UTC) + order_hold_minutes; khách trả qua
 *   PaymentService (cổng giả lập). Đơn quá hạn phải có job hủy và nhả hàng (SPEC 2.6), thiếu job thì hàng bị giữ mãi.
 * - Thông báo đơn online: lúc đặt chỉ báo khách hạn trả; shop chỉ được báo "đơn mới" khi đã trả (baoDaThanhToan).
 * - Tiền giảm voucher/điểm ghi vào orders.voucher_discount, points_discount, points_used NGAY LÚC INSERT; đơn và dòng đơn không sửa được sau đó. Tiền giảm được CHIA xuống order_items.net_paid_snapshot (tiền thực trả của dòng); discount_snapshot = 0, nếu ghi giảm vào đó thì v_order_totals trừ hai lần.
 * - Thứ tự khóa khi đặt đơn: voucher -> khung giờ -> người dùng (trừ điểm) -> lô hàng. Thêm khóa mới phải giữ thứ tự này để tránh deadlock.
 * - Ngày giao (SPEC 2.4): khách chọn ngày, không chọn giờ; đơn mới slot_id = NULL. Sức chứa ngày = tổng sức chứa các khung đang bật;
 *   place() khóa các khung đó (theo id) rồi mới đếm đơn của ngày. Quy tắc chọn ngày nằm ở DeliveryDate, phí ship lẻ/lô ở ShippingFee.
 * - Điểm: trừ điểm khi đặt, cộng điểm khi completed, hoàn điểm khi cancelled — cả ba đi qua RewardPointService, không ghi thẳng sổ.
 * - Ngoài giờ mở cửa: tinhTam() và place() ném 409 STORE_CLOSED qua StoreHoursService; giỏ vẫn sửa được.
 * - Spec: .sdd/specs/feat-dat-hang/SPEC.md. Đổi hành vi thì cập nhật spec và docs/api/CRMS-API.md.
 */
@Service
@Transactional
public class OrderService {

    private final OrderRepository orders;
    private final CartRepository cart;
    private final AddressRepository addresses;
    private final UserRepository people;
    private final VoucherService vouchers;
    private final RewardPointService points;
    private final ComboRepository combos;
    private final StoreHoursService gioMoCua;
    private final Clock clock;
    private final NotificationService notifications;
    private final BigDecimal nguongLoKg;
    private final BigDecimal phuPhiLo;

    OrderService(OrderRepository orders, CartRepository cart, AddressRepository addresses, UserRepository people,
            VoucherService vouchers, RewardPointService points, ComboRepository combos, StoreHoursService gioMoCua, Clock clock,
            NotificationService notifications, @Value("${freshfruit.ship.nguong-lo-kg:10}") BigDecimal nguongLoKg,
            @Value("${freshfruit.ship.phu-phi-lo:20000}") BigDecimal phuPhiLo) {
        this.orders = orders;
        this.cart = cart;
        this.addresses = addresses;
        this.people = people;
        this.vouchers = vouchers;
        this.points = points;
        this.combos = combos;
        this.gioMoCua = gioMoCua;
        this.clock = clock;
        this.notifications = notifications;
        this.nguongLoKg = nguongLoKg;
        this.phuPhiLo = phuPhiLo;
    }

    /** Kết quả tính tiền của một đơn trước khi ghi: mọi con số khách thấy ở trang thanh toán. */
    public record TienDon(BigDecimal tamTinh, BigDecimal phiShip, Long voucherId, String maVoucher,
            BigDecimal giamVoucher, int diemSuDung, BigDecimal giamDiem, BigDecimal tongTien,
            int diemKhaDung, int diemToiDa, int tranPhanTram,
            @JsonProperty("loai_don") String loaiDon, @JsonProperty("phi_co_ban") BigDecimal phiCoBan,
            @JsonProperty("phu_phi_lo") BigDecimal phuPhiLo, @JsonProperty("con_thieu_de_mien_phi") BigDecimal conThieuDeMienPhi,
            @JsonProperty("giai_thich") String giaiThich) {
    }

    // ---------- Khách ----------

    /**
     * Tính tạm cho trang thanh toán: đọc giỏ, phí ship, kiểm voucher và điểm nhưng KHÔNG ghi gì.
     * Gọi lại mỗi khi khách đổi địa chỉ, voucher hoặc điểm để số tiền luôn khớp server.
     */
    @Transactional(readOnly = true)
    public TienDon tinhTam(OrderPreviewRequest form, String email) {
        gioMoCua.kiemTraDangMo();
        long userId = user(email);
        var items = cart.items(userId);
        if (items.isEmpty()) throw ApiException.conflict(null, "Giỏ hàng đang trống.");
        var zone = zoneOf(form.dia_chi_id(), userId);
        if (form.ngay_giao() != null) kiemTraNgay(zone, form.ngay_giao(), false);
        BigDecimal subtotal = subtotal(items);
        return tinhTien(userId, items, subtotal, phiShip(zone, subtotal, userId), form.voucher_id(),
                form.diem_su_dung() == null ? 0 : form.diem_su_dung());
    }

    /**
     * Ngày giao cho trang thanh toán (SPEC 2.4): hôm nay tới +7 ngày, kèm `chon_duoc` và `ly_do`.
     * Chỉ để hiển thị, không khóa; tinhTam() và place() kiểm lại.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> ngayGiao(Long diaChiId, String email) {
        gioMoCua.kiemTraDangMo();
        var zone = zoneOf(diaChiId, user(email));
        long shopId = people.shopId();
        LocalDateTime bayGio = bayGioVn();
        LocalTime dong = gioMoCua.doc().dong();
        var ngay = DeliveryDate.cacNgay(bayGio.toLocalDate());
        int sucChua = orders.sucChuaNgay(shopId, false);
        var daNhan = orders.soDonTheoNgay(shopId, ngay.getFirst(), ngay.getLast());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LocalDate d : ngay) {
            String lyDo = DeliveryDate.lyDoKhongChon(d, bayGio, dong, soNgayChuanBi(zone));
            if (lyDo == null && daNhan.getOrDefault(d, 0) >= sucChua) lyDo = DeliveryDate.HET_CHO;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("ngay", d);
            row.put("chon_duoc", lyDo == null);
            if (lyDo != null) row.put("ly_do", lyDo);
            rows.add(row);
        }
        return rows;
    }

    /** Đặt đơn từ giỏ. Gửi lại cùng khóa chống trùng thì trả đơn đã tạo, không tạo thêm. */
    public long place(PlaceOrderRequest form, String email) {
        long userId = user(email);
        var existing = orders.byIdempotencyKey(userId, form.khoa_chong_trung());
        if (existing.isPresent()) return ((Number) existing.get().get("id")).longValue();
        // Sau bước chống trùng: gửi lại đơn đã tạo trong giờ vẫn nhận lại đơn đó, không báo đóng cửa.
        gioMoCua.kiemTraDangMo();
        if (form.voucher_id() != null) {
            vouchers.khoaChoDatHang(form.voucher_id());
            existing = orders.byIdempotencyKey(userId, form.khoa_chong_trung());
            if (existing.isPresent()) return ((Number) existing.get().get("id")).longValue();
        }

        var items = cart.items(userId);
        if (items.isEmpty()) throw ApiException.conflict(null, "Giỏ hàng đang trống.");
        var address = addresses.find(userId, form.dia_chi_id()).orElseThrow(() -> ApiException.invalid("dia_chi_id", "Địa chỉ không tồn tại."));
        long zoneId = ((Number) address.get("vung_id")).longValue();
        var zone = addresses.zone(zoneId).orElseThrow(() -> ApiException.conflict("dia_chi_id", "Vùng giao của địa chỉ đã đóng."));

        // Ngày giao: khóa các khung giờ đang bật (sau voucher, trước điểm và lô) rồi đếm sức chứa ngày.
        kiemTraNgay(zone, form.ngay_giao(), true);

        // Tính tiền hàng từ giá hiện hành và kiểm từng dòng còn bán, đủ tồn; phí ship theo giỏ lúc đặt.
        BigDecimal subtotal = subtotal(items);
        TienDon tien = tinhTien(userId, items, subtotal, phiShip(zone, subtotal, userId), form.voucher_id(), form.diem());

        boolean online = "online".equals(form.phuong_thuc());
        long shopId = people.shopId();
        // Hạn tính từ bean Clock (UTC khi ghi), cùng đồng hồ với PaymentService và job hủy quá hạn.
        LocalDateTime hanThanhToan = online ? TimeUtil.utc(clock).plusMinutes(orders.holdMinutes(shopId)) : null;
        String orderNo = DocumentCode.tao("DH");
        long orderId = orders.insertOrder(shopId, orderNo, userId, address, zoneId,
                form.ngay_giao(), tien.phiShip(), form.phuong_thuc(), online ? "pending_payment" : "pending_confirm", hanThanhToan, form.khoa_chong_trung(),
                tien.voucherId(), tien.giamVoucher(), tien.diemSuDung(), tien.giamDiem());
        insertItems(orderId, items, tien.giamVoucher().add(tien.giamDiem()));
        points.truDiemKhiDat(userId, orderId, tien.diemSuDung());
        reserve(orderId, items, form, shopId, userId);
        cart.clear(cart.cartId(userId));
        baoDatDon(orderId, orderNo, userId, hanThanhToan);
        return orderId;
    }

    /** Online (có hạn): chỉ báo khách hạn thanh toán; shop chỉ biết khi khách đã trả. COD: vào hàng chờ duyệt ngay. */
    void baoDatDon(long orderId, String orderNo, long userId, LocalDateTime hanThanhToan) {
        if (hanThanhToan == null) {
            baoChoXacNhan(orderId, orderNo, userId);
            return;
        }
        notifications.gui(userId, "order_status", "Đơn " + orderNo + " chờ thanh toán",
                "Hãy thanh toán trước " + gioVn(hanThanhToan) + ", quá hạn đơn sẽ tự hủy.", orderPayload(orderId));
    }

    /** Đơn online vừa thanh toán xong (PaymentService gọi): giờ mới vào hàng chờ cửa hàng xác nhận. */
    public void baoDaThanhToan(long orderId, long userId) {
        baoChoXacNhan(orderId, orderNo(orderId), userId);
    }

    /** Thanh toán thất bại khi còn hạn: đơn giữ nguyên (SPEC 2.5), khách trả lại được. Không báo shop. */
    public void baoThanhToanThatBai(long orderId, long userId, LocalDateTime hanThanhToan) {
        notifications.gui(userId, "order_status", "Thanh toán đơn " + orderNo(orderId) + " không thành công",
                "Bạn có thể thanh toán lại trước " + gioVn(hanThanhToan) + ".", orderPayload(orderId));
    }

    private void baoChoXacNhan(long orderId, String orderNo, long userId) {
        notifications.gui(userId, "order_status", "Đặt đơn " + orderNo + " thành công",
                "Đơn hàng đã được ghi nhận và đang chờ cửa hàng xác nhận.", orderPayload(orderId));
        notifications.guiChoVaiTro("shop_owner", "order_status", "Đơn hàng mới " + orderNo,
                "Khách hàng vừa đặt đơn " + orderNo + ", đang chờ xác nhận.", orderPayload(orderId));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine(String email) {
        return orders.list(user(email), null);
    }

    /** Cột duy nhất được trả cho dòng `don_guest` (đơn không thuộc người đang đăng nhập). */
    static final List<String> COT_DON_GUEST = List.of("ma", "ngay_dat", "ngay_giao", "tong_tien", "trang_thai");

    /**
     * Lịch sử mua hàng. `gomDonGuest` = true thì thêm các đơn giao tới SĐT của khách dù thuộc người khác,
     * gắn cờ `don_guest` = true; các dòng đó chỉ có COT_DON_GUEST. Chỉ đọc, không đổi chủ đơn (orders.user_id NOT NULL).
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> lichSuMua(String email, boolean gomDonGuest) {
        long userId = user(email);
        String phone = gomDonGuest ? people.phoneOf(userId).orElse("") : "";
        if (phone.isBlank()) return orders.list(userId, null).stream().map(OrderService::voiHanIso).toList();
        return orders.lichSuMuaGomGuest(userId, phone).stream()
                .map(row -> {
                    if (((Number) row.get("don_guest")).intValue() != 1) {
                        var copy = voiHanIso(row);
                        copy.put("don_guest", false);
                        return copy;
                    }
                    // Đơn của tài khoản khác giao tới SĐT này: không lộ tên, SĐT, id người đặt hay địa chỉ.
                    var guest = new LinkedHashMap<String, Object>();
                    for (String key : COT_DON_GUEST) guest.put(key, row.get(key));
                    guest.put("don_guest", true);
                    return (Map<String, Object>) guest;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detailForCustomer(long id, String email) {
        if (!orders.ownerOf(id).filter(o -> o == user(email)).isPresent()) throw ApiException.notFound("Không có đơn này.");
        return detail(id);
    }

    /** Khách hủy khi đơn chưa được duyệt. Hoàn điểm đã dùng trong cùng transaction với việc nhả hàng. */
    public void cancel(long id, String reason, String email) {
        long userId = user(email);
        if (!orders.ownerOf(id).filter(o -> o == userId).isPresent()) throw ApiException.notFound("Không có đơn này.");
        String from = orders.status(id).orElseThrow();
        if (!from.equals("pending_payment") && !from.equals("pending_confirm")) throw ApiException.conflict(null, "Đơn đã được duyệt, không hủy được.");
        String lyDo = blank(reason) ? "Khách hủy đơn" : reason.trim();
        change(id, from, "cancelled", lyDo, userId);
        release(id, userId);
        points.hoanDiemKhiHuy(id);
        // Đơn online chưa trả thì shop chưa từng được báo (xem baoDatDon), nên không báo hủy.
        if ("pending_confirm".equals(from)) {
            notifications.guiChoVaiTro("shop_owner", "order_status", "Khách đã hủy đơn " + orderNo(id),
                    "Lý do: " + lyDo, orderPayload(id));
        }
    }

    // ---------- Job hủy đơn quá hạn (OverdueOrderCancelJob) ----------

    /** Id đơn online quá hạn còn `pending_payment`, tối đa `toiDa` đơn mỗi lượt. */
    @Transactional(readOnly = true)
    public List<Long> donQuaHan(int toiDa) {
        return orders.overdueOnline(TimeUtil.utc(clock), toiDa);
    }

    /**
     * Hủy một đơn quá hạn trong transaction riêng (job gọi qua proxy từng đơn): `cancelled` + `expired`,
     * nhả hàng, hoàn điểm. Trả false nếu đơn đã đổi trạng thái (vd vừa thanh toán) thì không làm gì.
     * Phiếu nhả ghi `created_by` = khách của đơn, như phiếu giữ lúc đặt, vì cột này bắt buộc và job không có người dùng.
     */
    public boolean huyQuaHan(long id) {
        if (orders.cancelOverdue(id, TimeUtil.utc(clock)) == 0) return false;
        long owner = orders.ownerOf(id).orElseThrow();
        release(id, owner);
        points.hoanDiemKhiHuy(id);
        // Shop chưa từng được báo đơn này (chưa trả tiền), nên chỉ báo khách.
        notifications.gui(owner, "order_status", "Đơn " + orderNo(id) + " đã hủy",
                "Đơn đã hủy vì quá hạn thanh toán.", orderPayload(id));
        return true;
    }

    /** Khách xác nhận đã nhận hàng: đơn giao xong thì hoàn tất và được cộng điểm. */
    public void confirmReceived(long id, String email) {
        long userId = user(email);
        if (!orders.ownerOf(id).filter(o -> o == userId).isPresent()) throw ApiException.notFound("Không có đơn này.");
        // Đang ở delivered (hoặc đã completed do job tự hoàn tất): chuyển tiếp rồi mới tích điểm.
        String from = orders.status(id).orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        if ("delivered".equals(from)) {
            change(id, "delivered", "completed", null, userId);
            String ma = orderNo(id);
            notifications.guiChoVaiTro("shop_owner", "order_status", "Đơn " + ma + " đã hoàn tất",
                    "Khách hàng đã xác nhận nhận hàng thành công.", orderPayload(id));
        } else if (!"completed".equals(from)) {
            throw ApiException.conflict(null, "Chỉ xác nhận được đơn đã giao.");
        }
        points.tichDiemChoDon(id);
    }

    // ---------- Chủ shop / nhân viên ----------

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listForShop(String status) {
        return orders.list(null, blank(status) ? null : status);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> salesOfProduct(long productId) {
        return orders.salesOfProduct(productId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long id) {
        var order = voiHanIso(orders.find(id).orElseThrow(() -> ApiException.notFound("Không có đơn này.")));
        order.put("dong", orders.items(id).stream().map(this::kemThanhPhan).toList());
        order.put("lich_su", orders.timeline(id));
        return order;
    }

    /**
     * `han_thanh_toan` (cột UTC) đổi sang chuỗi ISO có múi giờ (`...Z`) để trình duyệt đếm ngược đúng ở mọi máy.
     * null với đơn COD.
     */
    static Map<String, Object> voiHanIso(Map<String, Object> row) {
        var out = new LinkedHashMap<>(row);
        out.put("han_thanh_toan", hanIso((LocalDateTime) row.get("han_thanh_toan")));
        return out;
    }

    static String hanIso(LocalDateTime utc) {
        return utc == null ? null : utc.toInstant(ZoneOffset.UTC).toString();
    }

    /**
     * Dòng combo kèm `thanh_phan` [{ten, sku, so_luong}] = số món trong combo × số combo.
     * shortcut: đọc combo_items hiện tại vì DB không lưu thành phần lúc đặt; combo bị sửa sau đó thì chi tiết đơn cũ hiện thành phần mới.
     */
    private Map<String, Object> kemThanhPhan(Map<String, Object> dong) {
        if (dong.get("combo_id") == null) return dong;
        int soCombo = ((Number) dong.get("so_luong")).intValue();
        var out = new LinkedHashMap<>(dong);
        out.put("thanh_phan", combos.thanhPhan(((Number) dong.get("combo_id")).longValue()).stream()
                .map(tp -> Map.<String, Object>of("ten", tp.tenSanPham(), "sku", tp.sku(), "so_luong", tp.soLuongTrongCombo() * soCombo))
                .toList());
        return out;
    }

    public void approve(long id, String email) {
        change(id, "pending_confirm", "confirmed", null, user(email));
        String ma = orderNo(id);
        orders.ownerOf(id).ifPresent(ownerId -> notifications.gui(ownerId, "order_status",
                "Đơn " + ma + " đã được xác nhận",
                "Cửa hàng đã xác nhận đơn hàng của bạn và đang chuẩn bị xuất kho.", orderPayload(id)));
        notifications.guiChoVaiTro("staff", "order_status", "Đơn " + ma + " cần xuất kho",
                "Đơn hàng vừa được duyệt, sẵn sàng nhặt và xuất kho.", orderPayload(id));
        notifications.guiChoVaiTro("warehouse_staff", "order_status", "Đơn " + ma + " cần xuất kho",
                "Đơn hàng vừa được duyệt, sẵn sàng nhặt và xuất kho.", orderPayload(id));
    }

    public void markReturned(long id,String reason,String email) {
        change(id,"delivering","delivery_failed",reason.substring(0,Math.min(500,reason.length())),user(email));
    }

    /** Từ chối đơn: nhả hàng đang giữ và hoàn điểm nếu khách đã dùng. */
    public void reject(long id, String reason, String email) {
        if (blank(reason)) throw ApiException.invalid("ly_do", "Cần ghi lý do từ chối.");
        long userId = user(email);
        String lyDo = reason.trim();
        change(id, "pending_confirm", "rejected", lyDo, userId);
        release(id, userId);
        points.hoanDiemKhiHuy(id);
        String ma = orderNo(id);
        orders.ownerOf(id).ifPresent(ownerId -> notifications.gui(ownerId, "order_status",
                "Đơn " + ma + " bị từ chối", "Lý do: " + lyDo, orderPayload(id)));
    }

    // ---------- Tính tiền ----------

    /**
     * Tính toàn bộ con số của đơn. Voucher kiểm trước, điểm tính trên tiền hàng SAU voucher để trần %
     * không cho khách dùng điểm nhiều hơn giá trị còn lại.
     */
    private TienDon tinhTien(long userId, List<Map<String, Object>> items, BigDecimal subtotal, ShippingFee.KetQua ship,
            Long voucherId, int diemMuonDung) {
        var voucher = vouchers.kiemTra(userId, voucherId, subtotal);
        BigDecimal giamVoucher = voucher == null ? BigDecimal.ZERO : voucher.tienGiam();
        BigDecimal conLai = subtotal.subtract(giamVoucher);
        var diem = points.tinhDiem(userId, conLai, Math.max(0, diemMuonDung));
        BigDecimal fee = ship.tong();
        BigDecimal tong = conLai.subtract(diem.tienGiam()).add(fee).max(BigDecimal.ZERO).setScale(0, RoundingMode.DOWN);
        return new TienDon(subtotal.setScale(0, RoundingMode.DOWN), fee.setScale(0, RoundingMode.DOWN),
                voucher == null ? null : voucher.voucher().id(), voucher == null ? null : voucher.voucher().ma(),
                giamVoucher, diem.diemSuDung(), diem.tienGiam(), tong,
                diem.diemKhaDung(), points.tranDiemToiDa(conLai), diem.tranPhanTram(),
                ship.loaiDon(), ship.phiCoBan(), ship.phuPhiLo(), ship.conThieuDeMienPhi(), ship.giaiThich());
    }

    /** Ghi dòng đơn với tiền thực trả đã chia giảm giá (xem chiaGiam). */
    private void insertItems(long orderId, List<Map<String, Object>> items, BigDecimal tongGiam) {
        List<BigDecimal> thanhTien = new ArrayList<>();
        for (var item : items) thanhTien.add(lineTotal(item));
        List<BigDecimal> giam = chiaGiam(thanhTien, tongGiam);
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            BigDecimal donGia = (BigDecimal) item.get("gia_hien_tai");
            int soLuong = ((Number) item.get("so_luong")).intValue();
            BigDecimal netPaid = thanhTien.get(i).subtract(giam.get(i));
            Object comboId = item.get("combo_id");
            if (comboId != null) {
                orders.insertComboItem(orderId, ((Number) comboId).longValue(), soLuong, donGia, netPaid);
            } else {
                orders.insertItem(orderId, ((Number) item.get("sku_id")).longValue(), soLuong, donGia, netPaid);
            }
        }
    }

    private static BigDecimal lineTotal(Map<String, Object> item) {
        return ((BigDecimal) item.get("gia_hien_tai")).multiply(BigDecimal.valueOf(((Number) item.get("so_luong")).longValue()));
    }

    /**
     * Chia tổng giảm (voucher + điểm) xuống các dòng theo tỷ lệ thành tiền, làm tròn xuống tới đồng;
     * phần lẻ còn lại rải lần lượt từ dòng đầu vào dòng còn chỗ. Bảo đảm: mỗi dòng 0 ≤ giảm ≤ thành tiền
     * và tổng giảm các dòng = tongGiam (tongGiam không vượt tổng thành tiền vì voucher và điểm đều bị chặn bởi tiền hàng).
     */
    static List<BigDecimal> chiaGiam(List<BigDecimal> thanhTien, BigDecimal tongGiam) {
        BigDecimal tong = thanhTien.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal> giam = new ArrayList<>();
        if (tongGiam.signum() <= 0 || tong.signum() <= 0) {
            for (int i = 0; i < thanhTien.size(); i++) giam.add(BigDecimal.ZERO);
            return giam;
        }
        BigDecimal canChia = tongGiam.min(tong);
        BigDecimal daChia = BigDecimal.ZERO;
        for (BigDecimal t : thanhTien) {
            BigDecimal g = canChia.multiply(t).divide(tong, 0, RoundingMode.DOWN).min(t);
            giam.add(g);
            daChia = daChia.add(g);
        }
        BigDecimal conLai = canChia.subtract(daChia);
        for (int i = 0; i < giam.size() && conLai.signum() > 0; i++) {
            BigDecimal them = thanhTien.get(i).subtract(giam.get(i)).min(conLai);
            giam.set(i, giam.get(i).add(them));
            conLai = conLai.subtract(them);
        }
        return giam;
    }

    private BigDecimal subtotal(List<Map<String, Object>> items) {
        BigDecimal sum = BigDecimal.ZERO;
        for (var item : items) {
            if (!Boolean.TRUE.equals(toBool(item.get("con_ban")))) throw ApiException.conflict(null, item.get("ten") + " đã ngừng bán, hãy xóa khỏi giỏ.");
            sum = sum.add(((BigDecimal) item.get("gia_hien_tai")).multiply(BigDecimal.valueOf(((Number) item.get("so_luong")).longValue())));
        }
        return sum;
    }

    /** Vùng giao của địa chỉ đã chọn; phí ship miễn khi đạt ngưỡng của vùng. */
    private Map<String, Object> zoneOf(Long diaChiId, long userId) {
        if (diaChiId == null) throw ApiException.invalid("dia_chi_id", "Chọn địa chỉ giao hàng.");
        var address = addresses.find(userId, diaChiId).orElseThrow(() -> ApiException.invalid("dia_chi_id", "Địa chỉ không tồn tại."));
        long zoneId = ((Number) address.get("vung_id")).longValue();
        return addresses.zone(zoneId).orElseThrow(() -> ApiException.conflict("dia_chi_id", "Vùng giao của địa chỉ đã đóng."));
    }

    /** Phí ship lẻ/lô theo giỏ hiện tại (SPEC 2.8). Ngưỡng miễn phí: của vùng, không có thì app_settings. */
    private ShippingFee.KetQua phiShip(Map<String, Object> zone, BigDecimal subtotal, long userId) {
        BigDecimal nguong = zone.get("mien_phi_tu") != null ? (BigDecimal) zone.get("mien_phi_tu")
                : orders.nguongMienPhiMacDinh(people.shopId()).orElse(null);
        var kg = ShippingFee.tongKg(orders.khoiLuongGio(userId).stream().map(r -> new ShippingFee.DongKg(
                ((Number) r.get("so_luong_gio")).intValue(), ((Number) r.get("so_luong_moi_phan")).intValue(),
                (BigDecimal) r.get("quy_cach"), (BigDecimal) r.get("he_so_kg"))).toList());
        return ShippingFee.tinh(subtotal, kg, (BigDecimal) zone.get("phi_ship"), nguong, nguongLoKg, phuPhiLo);
    }

    /**
     * Ngày giao hợp lệ theo vùng và giờ đóng cửa (400 `ngay_giao`), còn chỗ (409 `DELIVERY_DATE_FULL`).
     * `khoa` = true (lúc đặt) thì khóa các khung giờ trước khi đếm để hai đơn cùng ngày không vượt sức chứa.
     */
    private void kiemTraNgay(Map<String, Object> zone, LocalDate ngay, boolean khoa) {
        if (ngay == null) throw ApiException.invalid("ngay_giao", "Chọn ngày giao.");
        LocalTime dong = gioMoCua.doc().dong();
        String lyDo = DeliveryDate.lyDoKhongChon(ngay, bayGioVn(), dong, soNgayChuanBi(zone));
        if (lyDo != null) throw ApiException.invalid("ngay_giao", DeliveryDate.loiChoKhach(lyDo, ngay, dong));
        long shopId = people.shopId();
        int sucChua = orders.sucChuaNgay(shopId, khoa);
        if (orders.soDonTheoNgay(shopId, ngay, ngay).getOrDefault(ngay, 0) >= sucChua) {
            throw ApiException.conflictCode("DELIVERY_DATE_FULL", "Ngày " + ngay.format(NGAY_VN) + " đã đủ đơn, hãy chọn ngày khác.");
        }
    }

    private static int soNgayChuanBi(Map<String, Object> zone) {
        return ((Number) zone.get("so_ngay_chuan_bi")).intValue();
    }

    private LocalDateTime bayGioVn() {
        return LocalDateTime.ofInstant(clock.instant(), TimeUtil.VN);
    }

    private static final DateTimeFormatter NGAY_VN = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // ---------- Dùng chung ----------

    /**
     * Giữ tồn: mỗi dòng lấy lần lượt từ lô hạn gần nhất đến khi đủ. Thiếu gói đã đóng thì đóng thêm từ kg thô của lô
     * ngay trong giao dịch này (phiếu đóng gói tạo khi cần), nên nhân viên kho không phải đóng gói trước.
     */
    private void reserve(long orderId, List<Map<String, Object>> items, PlaceOrderRequest form, long shopId, long userId) {
        long docId = orders.insertDoc(shopId, DocumentCode.tao("PK"), "reserve", orderId, userId);
        long[] packDoc = {0};
        LongSupplier packDocId = () -> packDoc[0] != 0 ? packDoc[0]
                : (packDoc[0] = orders.insertDoc(shopId, DocumentCode.tao("PK"), "packing", null, userId));
        for (var item : items) {
            int soLuong = ((Number) item.get("so_luong")).intValue();
            Object comboId = item.get("combo_id");
            if (comboId != null) {
                long cid = ((Number) comboId).longValue();
                var thanhPhan = combos.thanhPhan(cid);
                if (thanhPhan.isEmpty()) throw ApiException.conflict("so_luong", "Combo đã hết thành phần, không đặt được.");
                for (var tp : thanhPhan) {
                    int need = tp.soLuongTrongCombo() * soLuong;
                    reserveVariant(docId, packDocId, tp.variantId(), need, form.ngay_giao(), item.get("ten"), orderId);
                }
            } else {
                long variantId = ((Number) item.get("sku_id")).longValue();
                reserveVariant(docId, packDocId, variantId, soLuong, form.ngay_giao(), item.get("ten"), orderId);
            }
        }
    }

    // shortcut: gói đã đóng ngầm mà đơn bị hủy vẫn nằm ở SKU đó (phiếu kho không sửa được), kg thô không trả lại; nâng cấp khi DB tính tồn theo kg.
    private void reserveVariant(long docId, LongSupplier packDocId, long variantId, int need, java.time.LocalDate ngayGiao, Object ten, long orderId) {
        BigDecimal kgPerUnit = orders.kgPerUnit(variantId);
        for (var lot : orders.lotsFor(variantId, ngayGiao)) {
            if (need == 0) break;
            int packed = (int) Math.min(need, lot.available());
            int extra = 0;
            if (need > packed && lot.hasCost()) {
                long fit = lot.rawKg().divideToIntegralValue(kgPerUnit).longValue();
                extra = (int) Math.min(need - packed, fit);
                if (extra > 0) orders.insertPackLine(packDocId.getAsLong(), lot.lotId(), variantId, extra);
            }
            int take = packed + extra;
            if (take > 0) orders.insertDocLine(docId, lot.lotId(), variantId, take, orderId);
            need -= take;
        }
        if (need > 0) throw ApiException.conflict("so_luong", ten + " không đủ hàng trong kho cho ngày giao đã chọn.");
    }

    /** Nhả toàn bộ phần đang giữ của đơn (hủy, từ chối). */
    private void release(long orderId, long userId) {
        List<Giu> holds = orders.holds(orderId);
        if (holds.isEmpty()) return;
        long docId = orders.insertDoc(people.shopId(), DocumentCode.tao("PK"), "release", orderId, userId);
        for (var h : holds) orders.insertDocLine(docId, h.lotId(), h.variantId(), -h.quantity(), orderId);
    }

    /** Đổi trạng thái có kiểm trạng thái hiện tại; đơn đã đổi trước đó thì báo xung đột. */
    private void change(long id, String from, String to, String reason, long userId) {
        orders.status(id).orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        if (orders.changeStatus(id, from, to, reason, userId) == 0) throw ApiException.conflict(null, "Đơn không còn ở trạng thái phù hợp, hãy tải lại.");
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static Boolean toBool(Object v) {
        return v instanceof Boolean b ? b : v instanceof Number n ? n.intValue() == 1 : null;
    }

    private String orderNo(long orderId) {
        return orders.find(orderId).map(o -> String.valueOf(o.get("ma"))).orElse("#" + orderId);
    }

    /** Hạn lưu UTC; thông báo hiện giờ Việt Nam dạng "10:20 13/12/2026". */
    private static String gioVn(LocalDateTime utc) {
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(TimeUtil.VN).format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"));
    }

    private static String orderPayload(long orderId) {
        return "{\"order_id\":" + orderId + "}";
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
