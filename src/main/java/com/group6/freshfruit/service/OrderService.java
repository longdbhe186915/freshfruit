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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vòng đời đơn: đặt hàng từ giỏ (giữ tồn theo lô hạn gần nhất), hủy, duyệt, từ chối, xác nhận đã nhận.
 * Tồn do sổ kho giữ: đặt đơn ghi phiếu "giữ", hủy hoặc từ chối ghi phiếu "nhả". Trigger DB chặn đổi trạng thái sai.
 * LUỒNG: customer/checkout, customer/order, shop-owner/order -> OrderController -> OrderService -> OrderRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Trạng thái đơn đổi bằng UPDATE có điều kiện "WHERE status_code = trạng thái cũ"; không đổi bằng cách khác. Trigger DB chặn cạnh sai và tự ghi order_status_history, đừng INSERT lịch sử.
 * - Đặt đơn và hủy/từ chối phải ghi phiếu kho giữ/nhả trong CÙNG transaction. Quên nhả hàng khi thêm đường hủy mới sẽ làm hàng bị giữ mãi.
 * - Đơn online đang bị chặn ở place() vì chưa có VNPay và job hủy quá hạn. Mở lại phải làm cả hai cùng lúc.
 * - Tiền giảm voucher/điểm ghi vào orders.voucher_discount, points_discount, points_used NGAY LÚC INSERT; đơn và dòng đơn không sửa được sau đó. Tiền giảm được chia xuống order_items.discount_snapshot; net_paid_snapshot lưu tiền thực trả sau giảm của dòng.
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

    OrderService(OrderRepository orders, CartRepository cart, AddressRepository addresses, UserRepository people,
            VoucherService vouchers, RewardPointService points, ComboRepository combos) {
        this.orders = orders;
        this.cart = cart;
        this.addresses = addresses;
        this.people = people;
        this.vouchers = vouchers;
        this.points = points;
        this.combos = combos;
    }

    /** Kết quả tính tiền của một đơn trước khi ghi: mọi con số khách thấy ở trang thanh toán. */
    public record TienDon(BigDecimal tamTinh, BigDecimal phiShip, Long voucherId, String maVoucher,
            BigDecimal giamVoucher, int diemSuDung, BigDecimal giamDiem, BigDecimal tongTien,
            int diemKhaDung, int diemToiDa, int tranPhanTram) {
    }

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
        var zone = zoneOf(form.dia_chi_id(), userId);
        BigDecimal subtotal = subtotal(items);
        BigDecimal fee = shipFee(zone, subtotal);
        return tinhTien(userId, items, subtotal, fee, form.voucher_id(),
                form.diem_su_dung() == null ? 0 : form.diem_su_dung());
    }

    /** Đặt đơn từ giỏ. Gửi lại cùng khóa chống trùng thì trả đơn đã tạo, không tạo thêm. */
    public long place(PlaceOrderRequest form, String email) {
        // shortcut: chưa có cổng thanh toán và việc tự hủy đơn quá hạn, nên chưa nhận đơn online; mở lại khi nối VNPay.
        if (!"cod".equals(form.phuong_thuc())) throw ApiException.invalid("phuong_thuc", "Chưa mở thanh toán online.");
        long userId = user(email);
        var existing = orders.byIdempotencyKey(userId, form.khoa_chong_trung());
        if (existing.isPresent()) return ((Number) existing.get().get("id")).longValue();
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

        // Ngày giao và khung giờ theo cấu hình vùng.
        var earliest = DocumentCode.homNay().plusDays(((Number) zone.get("so_ngay_chuan_bi")).longValue());
        if (form.ngay_giao().isBefore(earliest)) throw ApiException.invalid("ngay_giao", "Vùng này giao sớm nhất ngày " + earliest + ".");
        boolean usesSlots = ((Number) zone.get("dung_khung_gio")).intValue() == 1;
        if (usesSlots) checkSlot(form);
        else if (form.khung_gio_id() != null) throw ApiException.invalid("khung_gio_id", "Vùng này không chọn khung giờ.");

        // Tính tiền hàng từ giá hiện hành và kiểm từng dòng còn bán, đủ tồn.
        BigDecimal subtotal = subtotal(items);
        BigDecimal fee = shipFee(zone, subtotal);
        TienDon tien = tinhTien(userId, items, subtotal, fee, form.voucher_id(), form.diem());

        boolean online = "online".equals(form.phuong_thuc());
        long shopId = people.shopId();
        long orderId = orders.insertOrder(shopId, DocumentCode.tao("DH"), userId, address, zoneId, usesSlots ? form.khung_gio_id() : null,
                form.ngay_giao(), fee, form.phuong_thuc(), online ? "pending_payment" : "pending_confirm", online, form.khoa_chong_trung(),
                tien.voucherId(), tien.giamVoucher(), tien.diemSuDung(), tien.giamDiem());
        insertItems(orderId, items, subtotal, tien.giamVoucher().add(tien.giamDiem()));
        points.truDiemKhiDat(userId, orderId, tien.diemSuDung());
        reserve(orderId, items, form, shopId, userId);
        cart.clear(cart.cartId(userId));
        return orderId;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine(String email) {
        return orders.list(user(email), null);
    }

    /**
     * Lịch sử mua hàng. `gomDonGuest` = true thì thêm các đơn giao tới SĐT của khách dù thuộc người khác,
     * gắn cờ `don_guest = 1`. Chỉ đọc, không đổi chủ đơn (schema bắt orders.user_id NOT NULL).
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> lichSuMua(String email, boolean gomDonGuest) {
        long userId = user(email);
        if (!gomDonGuest) return orders.list(userId, null);
        String phone = people.phoneOf(userId).orElse("");
        if (phone.isBlank()) return orders.list(userId, null);
        return orders.lichSuMuaGomGuest(userId, phone).stream()
                .map(row -> {
                    var copy = new LinkedHashMap<>(row);
                    copy.put("don_guest", ((Number) row.get("don_guest")).intValue() == 1);
                    return (Map<String, Object>) copy;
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
        change(id, from, "cancelled", blank(reason) ? "Khách hủy đơn" : reason.trim(), userId);
        release(id, userId);
        points.hoanDiemKhiHuy(id);
    }

    /** Khách xác nhận đã nhận hàng: đơn giao xong thì hoàn tất và được cộng điểm. */
    public void confirmReceived(long id, String email) {
        long userId = user(email);
        if (!orders.ownerOf(id).filter(o -> o == userId).isPresent()) throw ApiException.notFound("Không có đơn này.");
        // Đang ở delivered (hoặc đã completed do job tự hoàn tất): chuyển tiếp rồi mới tích điểm.
        String from = orders.status(id).orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        if ("delivered".equals(from)) change(id, "delivered", "completed", null, userId);
        else if (!"completed".equals(from)) throw ApiException.conflict(null, "Chỉ xác nhận được đơn đã giao.");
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
        var order = new LinkedHashMap<>(orders.find(id).orElseThrow(() -> ApiException.notFound("Không có đơn này.")));
        order.put("dong", orders.items(id));
        order.put("lich_su", orders.timeline(id));
        return order;
    }

    public void approve(long id, String email) {
        change(id, "pending_confirm", "confirmed", null, user(email));
    }

    /** Từ chối đơn: nhả hàng đang giữ và hoàn điểm nếu khách đã dùng. */
    public void reject(long id, String reason, String email) {
        if (blank(reason)) throw ApiException.invalid("ly_do", "Cần ghi lý do từ chối.");
        long userId = user(email);
        change(id, "pending_confirm", "rejected", reason.trim(), userId);
        release(id, userId);
        points.hoanDiemKhiHuy(id);
    }

    // ---------- Tính tiền ----------

    /**
     * Tính toàn bộ con số của đơn. Voucher kiểm trước, điểm tính trên tiền hàng SAU voucher để trần %
     * không cho khách dùng điểm nhiều hơn giá trị còn lại.
     */
    private TienDon tinhTien(long userId, List<Map<String, Object>> items, BigDecimal subtotal, BigDecimal fee,
            Long voucherId, int diemMuonDung) {
        var voucher = vouchers.kiemTra(userId, voucherId, subtotal);
        BigDecimal giamVoucher = voucher == null ? BigDecimal.ZERO : voucher.tienGiam();
        BigDecimal conLai = subtotal.subtract(giamVoucher);
        var diem = points.tinhDiem(userId, conLai, Math.max(0, diemMuonDung));
        BigDecimal tong = conLai.subtract(diem.tienGiam()).add(fee).max(BigDecimal.ZERO).setScale(0, RoundingMode.DOWN);
        return new TienDon(subtotal.setScale(0, RoundingMode.DOWN), fee.setScale(0, RoundingMode.DOWN),
                voucher == null ? null : voucher.voucher().id(), voucher == null ? null : voucher.voucher().ma(),
                giamVoucher, diem.diemSuDung(), diem.tienGiam(), tong,
                diem.diemKhaDung(), points.tranDiemToiDa(conLai), diem.tranPhanTram());
    }

    /**
     * Chia tổng tiền giảm xuống từng dòng theo tỷ lệ thành tiền; phần dư do làm tròn dồn vào dòng cuối
     * để tổng giảm của các dòng bằng đúng tổng giảm của đơn.
     */
    private void insertItems(long orderId, List<Map<String, Object>> items, BigDecimal subtotal, BigDecimal tongGiam) {
        BigDecimal daChia = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            BigDecimal donGia = (BigDecimal) item.get("gia_hien_tai");
            int soLuong = ((Number) item.get("so_luong")).intValue();
            BigDecimal thanhTien = donGia.multiply(BigDecimal.valueOf(soLuong)).setScale(0, RoundingMode.DOWN);
            BigDecimal giamDong = i == items.size() - 1
                    ? tongGiam.subtract(daChia)
                    : tongGiam.multiply(thanhTien).divide(subtotal, 0, RoundingMode.DOWN);
            giamDong = giamDong.min(thanhTien);
            daChia = daChia.add(giamDong);
            Object comboId = item.get("combo_id");
            if (comboId != null) {
                orders.insertComboItem(orderId, ((Number) comboId).longValue(), soLuong, donGia, giamDong);
            } else {
                orders.insertItem(orderId, ((Number) item.get("sku_id")).longValue(), soLuong, donGia, giamDong);
            }
        }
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

    private static BigDecimal shipFee(Map<String, Object> zone, BigDecimal subtotal) {
        BigDecimal fee = (BigDecimal) zone.get("phi_ship");
        BigDecimal freeFrom = (BigDecimal) zone.get("mien_phi_tu");
        return freeFrom != null && subtotal.compareTo(freeFrom) >= 0 ? BigDecimal.ZERO : fee;
    }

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

    private void checkSlot(PlaceOrderRequest form) {
        if (form.khung_gio_id() == null) throw ApiException.invalid("khung_gio_id", "Vùng này cần chọn khung giờ giao.");
        var load = orders.slotLoad(form.khung_gio_id(), form.ngay_giao());
        if (load == null) throw ApiException.invalid("khung_gio_id", "Khung giờ không tồn tại.");
        if (((Number) load.get("da_dat")).intValue() >= ((Number) load.get("toi_da")).intValue()) {
            throw ApiException.conflict("khung_gio_id", "Khung giờ này đã đủ đơn, hãy chọn khung khác.");
        }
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

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
