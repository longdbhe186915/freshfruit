package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.DatHangRequest;
import com.group6.freshfruit.repository.DiaChiRepository;
import com.group6.freshfruit.repository.DonHangRepository;
import com.group6.freshfruit.repository.DonHangRepository.Giu;
import com.group6.freshfruit.repository.GioHangRepository;
import com.group6.freshfruit.util.MaChungTu;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vòng đời đơn: đặt hàng từ giỏ (giữ tồn theo lô hạn gần nhất), hủy, duyệt, từ chối.
 * Tồn do sổ kho giữ: đặt đơn ghi phiếu "giữ", hủy hoặc từ chối ghi phiếu "nhả". Trigger DB chặn đổi trạng thái sai.
 * LUỒNG: customer/checkout, customer/order, shop-owner/order -> DonHangController -> DonHangService -> DonHangRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Trạng thái đơn đổi bằng UPDATE có điều kiện "WHERE status_code = trạng thái cũ"; không đổi bằng cách khác. Trigger DB chặn cạnh sai và tự ghi order_status_history, đừng INSERT lịch sử.
 * - Đặt đơn và hủy/từ chối phải ghi phiếu kho giữ/nhả trong CÙNG transaction. Quên nhả hàng khi thêm đường hủy mới sẽ làm hàng bị giữ mãi.
 * - Đơn online đang bị chặn ở place() vì chưa có VNPay và job hủy quá hạn. Mở lại phải làm cả hai cùng lúc.
 * - Thêm voucher, điểm thưởng: tiền giảm phải ghi vào orders.voucher_discount, points_discount lúc INSERT (đơn không sửa được sau đó).
 * - Spec: .sdd/specs/feat-dat-hang/SPEC.md. Đổi hành vi thì cập nhật spec và docs/api/CRMS-API.md.
 */
@Service
@Transactional
public class DonHangService {

    private final DonHangRepository orders;
    private final GioHangRepository cart;
    private final DiaChiRepository addresses;
    private final NguoiDungRepository people;

    DonHangService(DonHangRepository orders, GioHangRepository cart, DiaChiRepository addresses, NguoiDungRepository people) {
        this.people = people;
        this.orders = orders;
        this.cart = cart;
        this.addresses = addresses;
    }

    // ---------- Khách ----------

    /** Đặt đơn từ giỏ. Gửi lại cùng khóa chống trùng thì trả đơn đã tạo, không tạo thêm. */
    public long place(DatHangRequest form, String email) {
        // shortcut: chưa có cổng thanh toán và việc tự hủy đơn quá hạn, nên chưa nhận đơn online; mở lại khi nối VNPay.
        if (!"cod".equals(form.phuong_thuc())) throw LoiApiException.invalid("phuong_thuc", "Chưa mở thanh toán online.");
        long userId = user(email);
        var existing = orders.byIdempotencyKey(userId, form.khoa_chong_trung());
        if (existing.isPresent()) return ((Number) existing.get().get("id")).longValue();

        var items = cart.items(userId);
        if (items.isEmpty()) throw LoiApiException.conflict(null, "Giỏ hàng đang trống.");
        var address = addresses.find(userId, form.dia_chi_id()).orElseThrow(() -> LoiApiException.invalid("dia_chi_id", "Địa chỉ không tồn tại."));
        long zoneId = ((Number) address.get("vung_id")).longValue();
        var zone = addresses.zone(zoneId).orElseThrow(() -> LoiApiException.conflict("dia_chi_id", "Vùng giao của địa chỉ đã đóng."));

        // Ngày giao và khung giờ theo cấu hình vùng.
        var earliest = MaChungTu.homNay().plusDays(((Number) zone.get("so_ngay_chuan_bi")).longValue());
        if (form.ngay_giao().isBefore(earliest)) throw LoiApiException.invalid("ngay_giao", "Vùng này giao sớm nhất ngày " + earliest + ".");
        boolean usesSlots = ((Number) zone.get("dung_khung_gio")).intValue() == 1;
        if (usesSlots) checkSlot(form);
        else if (form.khung_gio_id() != null) throw LoiApiException.invalid("khung_gio_id", "Vùng này không chọn khung giờ.");

        // Tính tiền hàng từ giá hiện hành và kiểm từng dòng còn bán, đủ tồn.
        BigDecimal subtotal = BigDecimal.ZERO;
        for (var item : items) {
            if (!Boolean.TRUE.equals(toBool(item.get("con_ban")))) throw LoiApiException.conflict(null, item.get("ten") + " đã ngừng bán, hãy xóa khỏi giỏ.");
            subtotal = subtotal.add(((BigDecimal) item.get("gia_hien_tai")).multiply(BigDecimal.valueOf(((Number) item.get("so_luong")).longValue())));
        }
        BigDecimal fee = (BigDecimal) zone.get("phi_ship");
        BigDecimal freeFrom = (BigDecimal) zone.get("mien_phi_tu");
        if (freeFrom != null && subtotal.compareTo(freeFrom) >= 0) fee = BigDecimal.ZERO;

        boolean online = "online".equals(form.phuong_thuc());
        long shopId = people.shopId();
        long orderId = orders.insertOrder(shopId, MaChungTu.tao("DH"), userId, address, zoneId, usesSlots ? form.khung_gio_id() : null,
                form.ngay_giao(), fee, form.phuong_thuc(), online ? "pending_payment" : "pending_confirm", online, form.khoa_chong_trung());
        for (var item : items) {
            orders.insertItem(orderId, ((Number) item.get("sku_id")).longValue(), ((Number) item.get("so_luong")).intValue(), (BigDecimal) item.get("gia_hien_tai"));
        }
        reserve(orderId, items, form, shopId, userId);
        cart.clear(cart.cartId(userId));
        return orderId;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine(String email) {
        return orders.list(user(email), null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detailForCustomer(long id, String email) {
        if (!orders.ownerOf(id).filter(o -> o == user(email)).isPresent()) throw LoiApiException.notFound("Không có đơn này.");
        return detail(id);
    }

    /** Khách hủy khi đơn chưa được duyệt. */
    public void cancel(long id, String reason, String email) {
        long userId = user(email);
        if (!orders.ownerOf(id).filter(o -> o == userId).isPresent()) throw LoiApiException.notFound("Không có đơn này.");
        String from = orders.status(id).orElseThrow();
        if (!from.equals("pending_payment") && !from.equals("pending_confirm")) throw LoiApiException.conflict(null, "Đơn đã được duyệt, không hủy được.");
        change(id, from, "cancelled", blank(reason) ? "Khách hủy đơn" : reason.trim(), userId);
        release(id, userId);
    }

    /** Khách xác nhận đã nhận hàng: đơn giao xong thì hoàn tất. */
    public void confirmReceived(long id, String email) {
        long userId = user(email);
        if (!orders.ownerOf(id).filter(o -> o == userId).isPresent()) throw LoiApiException.notFound("Không có đơn này.");
        change(id, "delivered", "completed", null, userId);
    }

    // ---------- Chủ shop / nhân viên ----------

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listForShop(String status) {
        return orders.list(null, blank(status) ? null : status);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long id) {
        var order = new LinkedHashMap<>(orders.find(id).orElseThrow(() -> LoiApiException.notFound("Không có đơn này.")));
        order.put("dong", orders.items(id));
        order.put("lich_su", orders.timeline(id));
        return order;
    }

    public void approve(long id, String email) {
        change(id, "pending_confirm", "confirmed", null, user(email));
    }

    public void reject(long id, String reason, String email) {
        if (blank(reason)) throw LoiApiException.invalid("ly_do", "Cần ghi lý do từ chối.");
        long userId = user(email);
        change(id, "pending_confirm", "rejected", reason.trim(), userId);
        release(id, userId);
    }

    // ---------- Dùng chung ----------

    /** Giữ tồn: mỗi dòng lấy lần lượt từ lô hạn gần nhất đến khi đủ. */
    private void reserve(long orderId, List<Map<String, Object>> items, DatHangRequest form, long shopId, long userId) {
        long docId = orders.insertDoc(shopId, MaChungTu.tao("PK"), "reserve", orderId, userId);
        for (var item : items) {
            long variantId = ((Number) item.get("sku_id")).longValue();
            int need = ((Number) item.get("so_luong")).intValue();
            for (var lot : orders.lotsFor(variantId, form.ngay_giao())) {
                if (need == 0) break;
                int take = (int) Math.min(need, lot.available());
                orders.insertDocLine(docId, lot.lotId(), variantId, take, orderId);
                need -= take;
            }
            if (need > 0) throw LoiApiException.conflict("so_luong", item.get("ten") + " không đủ hàng trong kho cho ngày giao đã chọn.");
        }
    }

    /** Nhả toàn bộ phần đang giữ của đơn (hủy, từ chối). */
    private void release(long orderId, long userId) {
        List<Giu> holds = orders.holds(orderId);
        if (holds.isEmpty()) return;
        long docId = orders.insertDoc(people.shopId(), MaChungTu.tao("PK"), "release", orderId, userId);
        for (var h : holds) orders.insertDocLine(docId, h.lotId(), h.variantId(), -h.quantity(), orderId);
    }

    private void checkSlot(DatHangRequest form) {
        if (form.khung_gio_id() == null) throw LoiApiException.invalid("khung_gio_id", "Vùng này cần chọn khung giờ giao.");
        var load = orders.slotLoad(form.khung_gio_id(), form.ngay_giao());
        if (load == null) throw LoiApiException.invalid("khung_gio_id", "Khung giờ không tồn tại.");
        if (((Number) load.get("da_dat")).intValue() >= ((Number) load.get("toi_da")).intValue()) {
            throw LoiApiException.conflict("khung_gio_id", "Khung giờ này đã đủ đơn, hãy chọn khung khác.");
        }
    }

    /** Đổi trạng thái có kiểm trạng thái hiện tại; đơn đã đổi trước đó thì báo xung đột. */
    private void change(long id, String from, String to, String reason, long userId) {
        orders.status(id).orElseThrow(() -> LoiApiException.notFound("Không có đơn này."));
        if (orders.changeStatus(id, from, to, reason, userId) == 0) throw LoiApiException.conflict(null, "Đơn không còn ở trạng thái phù hợp, hãy tải lại.");
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static Boolean toBool(Object v) {
        return v instanceof Boolean b ? b : v instanceof Number n ? n.intValue() == 1 : null;
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }
}
