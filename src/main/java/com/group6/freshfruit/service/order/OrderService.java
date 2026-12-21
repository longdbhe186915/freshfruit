package com.group6.freshfruit.service.order;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.order.PlaceOrderRequest;
import com.group6.freshfruit.dto.order.OrderPreviewRequest;
import com.group6.freshfruit.repository.account.AddressRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.order.OrderRepository.Giu;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.util.DocumentCode;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.complaint.KhieuNaiService;
import com.group6.freshfruit.service.delivery.ShippingFee;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.promotion.VoucherService;
import com.group6.freshfruit.service.review.ReviewService;
import com.group6.freshfruit.service.reward.RewardPointService;

/**
 * Vòng đời đơn: đặt hàng từ giỏ (giữ tồn theo lô hạn gần nhất), hủy, duyệt, từ chối, xác nhận đã nhận.
 * Tồn do sổ kho giữ: đặt đơn ghi phiếu "giữ", hủy hoặc từ chối ghi phiếu "nhả".
 * LUỒNG: customer/checkout, customer/order, shop-owner/order -> OrderController -> OrderService -> OrderRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Trạng thái đơn đổi bằng UPDATE có điều kiện "WHERE status_code = trạng thái cũ"; mỗi hàm tự cố định trạng thái đi và đến vì DB không chặn cạnh sai. Trigger DB tự ghi order_status_history, đừng INSERT lịch sử.
 * - Đặt đơn và hủy/từ chối phải ghi phiếu kho giữ/nhả trong CÙNG transaction. Quên nhả hàng khi thêm đường hủy mới sẽ làm hàng bị giữ mãi.
 * - Đơn online: place() ghi `pending_payment`, payment_due_at = bean Clock (UTC) + freshfruit.thanh-toan.han-phut (mặc định 5); khách trả qua
 *   PaymentService (cổng giả lập). Đơn quá hạn phải có job hủy và nhả hàng (SPEC 2.6), thiếu job thì hàng bị giữ mãi.
 * - Thông báo đơn online: lúc đặt chỉ báo khách hạn trả; shop chỉ được báo "đơn mới" khi đã trả (baoDaThanhToan).
 * - Tiền giảm voucher/điểm ghi vào orders.voucher_discount, points_discount, points_used NGAY LÚC INSERT; đơn và dòng đơn không sửa được sau đó. Tiền giảm được CHIA xuống order_items.net_paid_snapshot (tiền thực trả của dòng); discount_snapshot = 0, nếu ghi giảm vào đó thì v_order_totals trừ hai lần.
 * - Thứ tự khóa khi đặt đơn: giỏ của khách -> voucher -> người dùng (trừ điểm) -> lô hàng. Thêm khóa mới phải giữ thứ tự này để tránh deadlock.
 *   Khóa giỏ đi đầu để giữ thứ tự khóa; READ_COMMITTED (xem place) lo việc đọc dữ liệu mới.
 * - Không có ngày giao, khung giờ hay giờ đóng cửa (Long bỏ ngày 15/12/2026): cửa hàng nhận đơn cả ngày, khách không chọn ngày.
 *   Cột orders.delivery_date bắt buộc nên ghi ngày đặt (giờ Việt Nam); slot_id = NULL. Lô hàng lấy theo hạn từ ngày đặt. Phí ship lẻ/lô ở ShippingFee.
 * - Mua lại (muaLai): đơn đã hủy, bị từ chối, giao thất bại, đã giao hoặc hoàn tất; cho lại vào giỏ phần còn bán và còn hàng, báo phần bỏ qua.
 * - Điểm: trừ điểm khi đặt, cộng điểm khi completed, hoàn điểm khi cancelled — cả ba đi qua RewardPointService, không ghi thẳng sổ.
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
    private final Clock clock;
    private final NotificationService notifications;
    private final KhieuNaiService complaints;
    private final ReviewService reviews;
    private final BigDecimal nguongLoKg;
    private final BigDecimal phuPhiLo;
    private final int hanThanhToanPhut;

    /** `hanThanhToanPhut`: số phút khách được trả online sau khi đặt (application.yml, freshfruit.thanh-toan.han-phut). */
    OrderService(OrderRepository orders, CartRepository cart, AddressRepository addresses, UserRepository people,
            VoucherService vouchers, RewardPointService points, ComboRepository combos, Clock clock,
            NotificationService notifications, KhieuNaiService complaints, ReviewService reviews,
            @Value("${freshfruit.ship.nguong-lo-kg:30}") BigDecimal nguongLoKg,
            @Value("${freshfruit.ship.phu-phi-lo:20000}") BigDecimal phuPhiLo,
            @Value("${freshfruit.thanh-toan.han-phut:5}") int hanThanhToanPhut) {
        this.orders = orders;
        this.cart = cart;
        this.addresses = addresses;
        this.people = people;
        this.vouchers = vouchers;
        this.points = points;
        this.combos = combos;
        this.clock = clock;
        this.notifications = notifications;
        this.complaints = complaints;
        this.reviews = reviews;
        this.nguongLoKg = nguongLoKg;
        this.phuPhiLo = phuPhiLo;
        this.hanThanhToanPhut = hanThanhToanPhut;
    }

    /** Kết quả tính tiền của một đơn trước khi ghi: mọi con số khách thấy ở trang thanh toán. */
    public record TienDon(BigDecimal tamTinh, BigDecimal phiShip, Long voucherId, String maVoucher,
            BigDecimal giamVoucher, int diemSuDung, BigDecimal giamDiem, BigDecimal tongTien,
            int diemKhaDung, int diemToiDa, int tranPhanTram,
            @JsonProperty("loai_don") String loaiDon, @JsonProperty("phi_co_ban") BigDecimal phiCoBan,
            @JsonProperty("phu_phi_lo") BigDecimal phuPhiLo,
            @JsonProperty("giai_thich") String giaiThich) {

        /** Trần COD gửi kèm để trang thanh toán tự tắt lựa chọn COD khi tổng vượt; server vẫn kiểm lại lúc đặt. */
        @JsonProperty("cod_toi_da")
        public BigDecimal codToiDa() {
            return COD_TOI_DA;
        }
    }

    /** Đơn có tổng thanh toán trên mức này chỉ trả online (VNPay), không cho COD. */
    public static final BigDecimal COD_TOI_DA = new BigDecimal("5000000");
    public static final String LOI_COD_VUOT = "Đơn trên 5.000.000 đ không thanh toán khi nhận hàng được. Vui lòng chọn VNPay.";

    // ---------- Khách ----------

    /**
     * Tính tạm cho trang thanh toán: đọc giỏ, phí ship, kiểm voucher và điểm nhưng KHÔNG ghi gì.
     * Gọi lại mỗi khi khách đổi địa chỉ, voucher hoặc điểm để số tiền luôn khớp server.
     */
    @Transactional(readOnly = true)
    public TienDon tinhTam(OrderPreviewRequest form, String email) {
        long userId = user(email);
        var items = cart.items(userId);
        if (items.isEmpty()) throw ApiException.conflict(null, "Giỏ hàng đang trống.");
        zoneOf(address(form.dia_chi_id(), userId)); // vùng đã đóng thì báo ở ô địa chỉ
        BigDecimal subtotal = subtotal(items);
        return tinhTien(userId, items, subtotal, phiShip(userId), form.voucher_id(),
                form.diem_su_dung() == null ? 0 : form.diem_su_dung());
    }

    /**
     * Đặt đơn từ giỏ. Gửi lại cùng khóa chống trùng thì trả đơn đã tạo, không tạo thêm.
     * READ_COMMITTED: sau khi chờ khóa (voucher, lô), các câu đếm/đọc thấy đơn người khác vừa commit; REPEATABLE READ thì
     * đọc ảnh chụp ở câu đọc đầu, hai khách khác nhau cùng lấy được lượt voucher cuối. Chỉ có hiệu lực khi place là giao dịch ngoài cùng.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long place(PlaceOrderRequest form, String email) {
        cart.khoaGio(email); // câu đầu tiên, trước mọi câu đọc: giỏ -> voucher -> người dùng -> lô
        long userId = user(email);
        var existing = orders.byIdempotencyKey(userId, form.khoa_chong_trung());
        if (existing.isEmpty() && form.voucher_id() != null) {
            vouchers.khoaChoDatHang(form.voucher_id()); // khóa rồi đọc lại: hai lần gửi cùng lúc chỉ một lần tạo đơn
            existing = orders.byIdempotencyKey(userId, form.khoa_chong_trung());
        }
        if (existing.isPresent()) return ((Number) existing.get().get("id")).longValue();

        var items = cart.items(userId);
        if (items.isEmpty()) throw ApiException.conflict(null, "Giỏ hàng đang trống.");
        var address = address(form.dia_chi_id(), userId);
        long zoneId = ((Number) address.get("vung_id")).longValue();
        zoneOf(address); // vùng đã đóng thì báo ở ô địa chỉ

        // Tính tiền hàng từ giá hiện hành và kiểm từng dòng còn bán, đủ tồn; phí ship theo giỏ lúc đặt.
        BigDecimal subtotal = subtotal(items);
        if (form.tam_tinh() != null && form.tam_tinh().compareTo(subtotal) != 0)
            throw ApiException.conflictCode("PRICE_CHANGED", "Giá sản phẩm đã thay đổi. Vui lòng kiểm tra lại tổng tiền.");
        TienDon tien = tinhTien(userId, items, subtotal, phiShip(userId), form.voucher_id(), form.diem());

        boolean online = "online".equals(form.phuong_thuc());
        if (!online && tien.tongTien().compareTo(COD_TOI_DA) > 0) throw ApiException.invalid("phuong_thuc", LOI_COD_VUOT);
        long shopId = people.shopId();
        // Hạn tính từ bean Clock (UTC khi ghi), cùng đồng hồ với PaymentService và job hủy quá hạn.
        LocalDateTime hanThanhToan = online ? TimeUtil.utc(clock).plusMinutes(hanThanhToanPhut) : null;
        String orderNo = DocumentCode.tao("DH");
        // delivery_date bắt buộc trong DB: ghi ngày đặt (giờ Việt Nam), khách không chọn ngày giao.
        LocalDate ngayDat = bayGioVn().toLocalDate();
        long orderId = orders.insertOrder(shopId, orderNo, userId, address, zoneId,
                ngayDat, tien.phiShip(), form.phuong_thuc(), online ? "pending_payment" : "pending_confirm", hanThanhToan, form.khoa_chong_trung(),
                tien.voucherId(), tien.giamVoucher(), tien.diemSuDung(), tien.giamDiem());
        insertItems(orderId, items, tien.giamVoucher().add(tien.giamDiem()));
        points.truDiemKhiDat(userId, orderId, tien.diemSuDung());
        reserve(orderId, items, ngayDat, shopId, userId);
        cart.clear(cart.cartId(userId));
        baoDatDon(orderId, orderNo, userId, hanThanhToan);
        return orderId;
    }

    /** Id đơn của chính khách đã tạo với khóa chống trùng này; rỗng nếu chưa có hoặc khóa thuộc khách khác. */
    @Transactional(readOnly = true)
    public Optional<Long> donTheoKhoa(String khoa, String email) {
        return orders.byIdempotencyKey(user(email), khoa).map(o -> ((Number) o.get("id")).longValue());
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

    /** Lịch sử mua hàng: chỉ đơn của chính tài khoản, mỗi dòng kèm `mon` và hạn thanh toán ISO. */
    public List<Map<String, Object>> lichSuMua(String email) {
        long userId = user(email);
        huyDonQuaHanCua(userId);
        var mon = orders.tomTatMon(userId);
        return orders.list(userId, null).stream().map(row -> voiMon(voiHanIso(row), mon)).toList();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detailForCustomer(long id, String email) {
        long userId = chuDon(id, email);
        huyDonQuaHanCua(userId);
        var order = detail(id);
        var complaintInfo = complaints.thongTinChoDon(id, userId);
        if (complaintInfo != null && !complaintInfo.isEmpty()) order.put("khieu_nai", complaintInfo);
        var items = (List<Map<String, Object>>) order.get("dong");
        if (items != null) {
            reviews.ganTrangThaiChoDonHang(id, Objects.toString(order.get("trang_thai"), ""), items);
        }
        order.put("cod_toi_da", COD_TOI_DA); // trang "Đổi phương thức" tắt COD khi tổng vượt
        return order;
    }

    /**
     * Khách mở danh sách hay chi tiết đơn: đơn online đã quá hạn trả thì hủy ngay (như job), để khách không thấy
     * "Chờ thanh toán" ở đơn không trả được nữa trong lúc chờ lượt job kế tiếp. UPDATE có điều kiện nên job và trang
     * cùng chạy cũng chỉ một bên hủy.
     */
    private void huyDonQuaHanCua(long userId) {
        for (long id : orders.overdueOnlineOfUser(userId, TimeUtil.utc(clock))) huyQuaHan(id);
    }

    /** Khách hủy khi đơn chưa được duyệt. Hoàn điểm đã dùng trong cùng transaction với việc nhả hàng. */
    public void cancel(long id, String reason, String email) {
        long userId = chuDon(id, email);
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

    /** Trạng thái đơn được mua lại: đã kết thúc (hủy, bị từ chối, giao thất bại) hoặc đã nhận hàng. */
    static final Set<String> MUA_LAI_DUOC = Set.of("cancelled", "rejected", "delivery_failed", "delivered", "completed");
    /** Trần số lượng một dòng giỏ, như trang giỏ hàng và gộp giỏ. */
    static final int TOI_DA_MOT_DONG = 99;

    /**
     * Mua lại: cho các món của đơn vào giỏ tài khoản (cộng dồn nếu giỏ đã có), giá là giá bán hiện tại.
     * Món ngừng bán hoặc hết hàng thì bỏ qua; còn ít hơn số cũ thì thêm phần còn lại. Không giữ hàng, không tạo đơn.
     * Trả `{so_dong_da_them, bo_qua: [câu báo]}` để trang đơn hàng báo khách trước khi mở giỏ.
     */
    public Map<String, Object> muaLai(long id, String email) {
        long userId = chuDon(id, email);
        String status = orders.status(id).orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        if (!MUA_LAI_DUOC.contains(status)) throw ApiException.conflict(null, "Chỉ mua lại được đơn đã hủy hoặc đã nhận hàng.");
        long cartId = cart.cartId(userId);
        long shopId = people.shopId();
        int daThem = 0;
        List<String> boQua = new ArrayList<>();
        for (var dong : orders.dongMuaLai(id)) {
            String ten = String.valueOf(dong.get("ten"));
            int soLuong = ((Number) dong.get("so_luong")).intValue();
            if (dong.get("combo_id") != null) {
                long comboId = ((Number) dong.get("combo_id")).longValue();
                var combo = combos.dangBanMot(shopId, comboId);
                if (combo.isEmpty() || combos.thanhPhan(comboId).isEmpty()) {
                    boQua.add(ten + " đã ngừng bán.");
                    continue;
                }
                int tong = Math.min(TOI_DA_MOT_DONG, cart.comboQuantityOf(cartId, comboId) + soLuong);
                cart.upsertCombo(cartId, comboId, tong, combo.get().gia());
                daThem++;
                continue;
            }
            long skuId = ((Number) dong.get("variant_id")).longValue();
            var gia = cart.sellingPrice(skuId);
            if (gia.isEmpty()) {
                boQua.add(ten + " đã ngừng bán.");
                continue;
            }
            int dangCo = cart.quantityOf(cartId, skuId);
            long conThem = Math.min(cart.available(skuId), TOI_DA_MOT_DONG) - dangCo;
            if (conThem <= 0) {
                boQua.add(dangCo > 0 ? ten + " đã có trong giỏ, không thêm được nữa." : ten + " đang tạm hết hàng.");
                continue;
            }
            int them = (int) Math.min(soLuong, conThem);
            cart.upsert(cartId, skuId, dangCo + them, gia.get());
            daThem++;
            if (them < soLuong) boQua.add(ten + " chỉ thêm được " + them + " (kho còn ít hơn đơn cũ).");
        }
        var out = new LinkedHashMap<String, Object>();
        out.put("so_dong_da_them", daThem);
        out.put("bo_qua", boQua);
        return out;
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
                OrderRepository.LY_DO_QUA_HAN, orderPayload(id));
        return true;
    }

    /** Khách xác nhận đã nhận hàng: đơn giao xong thì hoàn tất và được cộng điểm. */
    public void confirmReceived(long id, String email) {
        long userId = chuDon(id, email);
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

    /** Thêm `mon` ("Táo × 2, Cam × 1") để danh sách đơn hiện món mà không phải mở chi tiết. */
    private static Map<String, Object> voiMon(Map<String, Object> row, Map<Long, String> mon) {
        row.put("mon", mon.get(((Number) row.get("id")).longValue()));
        return row;
    }

    /**
     * `han_thanh_toan` (cột UTC) đổi sang chuỗi ISO có múi giờ (`...Z`) để trình duyệt tính đúng giờ Việt Nam ở mọi máy.
     * null với đơn COD.
     */
    static Map<String, Object> voiHanIso(Map<String, Object> row) {
        var out = new LinkedHashMap<>(row);
        out.put("han_thanh_toan", hanIso((LocalDateTime) row.get("han_thanh_toan")));
        return out;
    }

    public static String hanIso(LocalDateTime utc) {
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

    /**
     * Cảnh báo trước khi duyệt: biến thể nào của đơn có ít nhất một lô giá vốn gói vượt giá vốn tối đa đã đặt.
     * Chỉ để chủ shop cân nhắc; duyệt đơn không bị chặn. Rỗng nghĩa là không có gì phải cảnh báo.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> costWarning(long id) {
        orders.status(id).orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        var byVariant = new LinkedHashMap<Object, Map<String, Object>>();
        for (var row : orders.costCeilingLines(id)) {
            var cost = (BigDecimal) row.get("gia_von_goi");
            var ceilingKg = (BigDecimal) row.get("gia_tran");
            var packQty = (BigDecimal) row.get("so_luong");
            // Trần đặt theo kg; đổi ra một gói để so với giá vốn gói đã ghi, và ra đơn vị của biến thể (kg hoặc g) để hiển thị.
            boolean over = cost.compareTo(ceilingKg.multiply((BigDecimal) row.get("kg_moi_goi")).setScale(2, java.math.RoundingMode.HALF_UP)) > 0;
            var entry = byVariant.computeIfAbsent(row.get("variant_id"), k -> {
                var e = new LinkedHashMap<String, Object>();
                e.put("sku", row.get("sku"));
                e.put("ten_san_pham", row.get("ten_san_pham"));
                e.put("quy_cach", packQty.stripTrailingZeros().toPlainString() + " " + row.get("don_vi"));
                e.put("don_vi_gia", row.get("don_vi"));
                e.put("gia_tran", ceilingKg.multiply((BigDecimal) row.get("he_so")).stripTrailingZeros());
                e.put("lo", new java.util.ArrayList<Map<String, Object>>());
                return e;
            });
            @SuppressWarnings("unchecked")
            var lots = (List<Map<String, Object>>) entry.get("lo");
            lots.add(Map.of("ma_lo", row.get("ma_lo"), "so_goi", row.get("so_goi"),
                    "gia_von", cost.divide(packQty, 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros(), "vuot", over));
        }
        return byVariant.values().stream()
                .filter(e -> ((List<?>) e.get("lo")).stream().anyMatch(l -> (Boolean) ((Map<?, ?>) l).get("vuot"))).toList();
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
                ship.loaiDon(), ship.phiCoBan(), ship.phuPhiLo(), ship.giaiThich());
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
            sum = sum.add(lineTotal(item));
        }
        return sum;
    }

    /** Địa chỉ đã chọn của chính khách. */
    private Map<String, Object> address(Long diaChiId, long userId) {
        if (diaChiId == null) throw ApiException.invalid("dia_chi_id", "Chọn địa chỉ giao hàng.");
        return addresses.find(userId, diaChiId).orElseThrow(() -> ApiException.invalid("dia_chi_id", "Địa chỉ không tồn tại."));
    }

    /** Vùng giao của địa chỉ; vùng đã đóng thì báo ở ô địa chỉ. */
    private Map<String, Object> zoneOf(Map<String, Object> address) {
        long zoneId = ((Number) address.get("vung_id")).longValue();
        return addresses.zone(zoneId).orElseThrow(() -> ApiException.conflict("dia_chi_id", "Vùng giao của địa chỉ đã đóng."));
    }

    /** Phí ship theo giỏ hiện tại (SPEC 2.8): 15.000 đ cố định, đơn lô cộng phụ phí lô. Không có miễn phí giao hàng. */
    private ShippingFee.KetQua phiShip(long userId) {
        return ShippingFee.tinh(ShippingFee.tongKgTuHang(orders.khoiLuongGio(userId)), nguongLoKg, phuPhiLo);
    }

    private LocalDateTime bayGioVn() {
        return LocalDateTime.ofInstant(clock.instant(), TimeUtil.VN);
    }

    // ---------- Dùng chung ----------

    /**
     * Giữ tồn: mỗi dòng lấy lần lượt từ lô hạn gần nhất (còn hạn tới ngày đặt) đến khi đủ. Thiếu gói đã đóng thì đóng thêm từ kg thô của lô
     * ngay trong giao dịch này (phiếu đóng gói tạo khi cần), nên nhân viên kho không phải đóng gói trước.
     */
    private void reserve(long orderId, List<Map<String, Object>> items, LocalDate ngayDat, long shopId, long userId) {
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
                    reserveVariant(docId, packDocId, tp.variantId(), need, ngayDat, item.get("ten"), orderId);
                }
            } else {
                long variantId = ((Number) item.get("sku_id")).longValue();
                reserveVariant(docId, packDocId, variantId, soLuong, ngayDat, item.get("ten"), orderId);
            }
        }
    }

    // shortcut: gói đã đóng ngầm mà đơn bị hủy vẫn nằm ở SKU đó (phiếu kho không sửa được), kg thô không trả lại; nâng cấp khi DB tính tồn theo kg.
    private void reserveVariant(long docId, LongSupplier packDocId, long variantId, int need, LocalDate ngayDat, Object ten, long orderId) {
        BigDecimal kgPerUnit = orders.kgPerUnit(variantId);
        for (var lot : orders.lotsFor(variantId, ngayDat)) {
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
        if (need > 0) throw ApiException.conflict("so_luong", ten + " không đủ hàng trong kho.");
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

    /** Id của khách nếu đơn là của khách; đơn người khác thì coi như không có (404). */
    private long chuDon(long id, String email) {
        long userId = user(email);
        if (!orders.ownerOf(id).filter(o -> o == userId).isPresent()) throw ApiException.notFound("Không có đơn này.");
        return userId;
    }
}
