package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.HoanTatGiaoRequest;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.DonHangRepository;
import com.group6.freshfruit.repository.GiaoHangRepository;
import com.group6.freshfruit.util.LuuAnh;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

/**
 * Giao hàng: nhân viên kho phân công vận đơn, nhân viên giao hàng bắt đầu giao rồi ghi kết quả.
 * Giao thành công: đơn sang "đã giao", COD thì ghi đã thu tiền. Giao thất bại: vận đơn sang "thất bại", có thể giao lại.
 * LUỒNG: staff/giao-hang.js, field-staff/giao-hang.js -> GiaoHangController -> GiaoHangService -> GiaoHangRepository + DonHangRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Giao thành công cần ảnh, thất bại cần lý do: trigger DB kiểm, đừng bỏ kiểm ở service để "cho chạy".
 * - COD ghi paid ngay khi giao thành công (câu hỏi Q2 trong shared_context.md chưa chốt). Người phụ trách giao hàng sửa chỗ này nếu quy ước khác.
 * - Vận đơn returned và hoàn hàng nhập kho chưa làm.
 */
@Service
@Transactional
public class GiaoHangService {

    private final GiaoHangRepository shipping;
    private final DonHangRepository orders;
    private final NguoiDungRepository users;
    private final ObjectMapper json;
    private final ThongBaoService notifications;

    GiaoHangService(GiaoHangRepository shipping, DonHangRepository orders, NguoiDungRepository users,
            ObjectMapper json, ThongBaoService notifications) {
        this.shipping = shipping;
        this.orders = orders;
        this.users = users;
        this.json = json;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> all(String status) {
        return shipping.shipments(blank(status) ? null : status, null);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> deliveryStaff() {
        return shipping.deliveryStaff();
    }

    /** Vận đơn của nhân viên giao hàng đang đăng nhập. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine(String email) {
        return shipping.shipments(null, user(email)).stream()
                .filter(s -> !s.get("trang_thai").equals("delivered") && !s.get("trang_thai").equals("returned")).toList();
    }

    public void assign(long shipmentId, long staffId) {
        if (!shipping.isDeliveryStaff(staffId)) throw LoiApiException.invalid("nhan_vien_id", "Không phải nhân viên giao hàng đang hoạt động.");
        var shipment = find(shipmentId);
        String status = (String) shipment.get("trang_thai");
        if (status.equals("created")) {
            shipping.moveShipment(shipmentId, "created", "assigned");
        } else if (!status.equals("assigned")) {
            throw LoiApiException.conflict(null, "Vận đơn đã giao đi, không đổi người được.");
        }
        shipping.assign(shipmentId, staffId);
        notifications.gui(staffId, "order_status", "Được phân công vận đơn " + shipment.get("ma_van_don"),
                "Bạn được phân công giao đơn " + shipment.get("ma_don") + ".",
                "{\"order_id\":" + shipment.get("don_id") + "}");
    }

    /** Bắt đầu một lần giao (cả giao lại sau thất bại): vận đơn sang đang giao, đơn sang đang giao. */
    public void start(long shipmentId, String email) {
        var shipment = own(shipmentId, user(email));
        String status = (String) shipment.get("trang_thai");
        if (!status.equals("assigned") && !status.equals("failed")) throw LoiApiException.conflict(null, "Vận đơn không ở trạng thái bắt đầu giao được.");
        shipping.moveShipment(shipmentId, status, "in_transit");
        shipping.markHandedOver(shipmentId);
        shipping.startAttempt(shipmentId, user(email));
        long orderId = ((Number) shipment.get("don_id")).longValue();
        // Lần giao đầu đổi đơn sang đang giao; giao lại thì đơn đã ở đó.
        if (orders.status(orderId).filter("shipped_out"::equals).isPresent()
                && orders.changeStatus(orderId, "shipped_out", "delivering", null, user(email)) == 0) {
            throw LoiApiException.conflict(null, "Đơn đã đổi trạng thái, hãy tải lại.");
        }
        orders.ownerOf(orderId).ifPresent(ownerId -> notifications.gui(ownerId, "order_status",
                "Đơn " + shipment.get("ma_don") + " đang được giao",
                "Nhân viên giao hàng đang trên đường giao đơn đến bạn.",
                "{\"order_id\":" + orderId + "}"));
    }

    public void finish(long shipmentId, HoanTatGiaoRequest form, String email) {
        long userId = user(email);
        var shipment = own(shipmentId, userId);
        if (!shipment.get("trang_thai").equals("in_transit")) throw LoiApiException.conflict(null, "Vận đơn chưa bắt đầu giao.");
        boolean success = form.ket_qua().equals("success");
        long orderId = ((Number) shipment.get("don_id")).longValue();
        boolean cod = shipment.get("phuong_thuc").equals("cod");
        BigDecimal collected = success && cod ? (BigDecimal) shipment.get("tong_tien") : null;
        String photos = form.anh() == null ? null : json.writeValueAsString(form.anh());
        // Trigger DB đòi ảnh khi thành công và lý do khi thất bại; lỗi hiện nguyên văn ở API.
        if (shipping.finishAttempt(shipmentId, form.ket_qua(), success ? null : form.ly_do_that_bai(), collected, photos, form.ghi_chu()) == 0) {
            throw LoiApiException.conflict(null, "Không có lần giao đang mở.");
        }
        shipping.moveShipment(shipmentId, "in_transit", success ? "delivered" : "failed");
        if (success) {
            if (orders.changeStatus(orderId, "delivering", "delivered", null, userId) == 0) throw LoiApiException.conflict(null, "Đơn không ở trạng thái đang giao.");
            if (cod) orders.setPaymentStatus(orderId, "paid");
            orders.ownerOf(orderId).ifPresent(ownerId -> notifications.gui(ownerId, "order_status",
                    "Đơn " + shipment.get("ma_don") + " đã giao thành công",
                    "Đơn hàng đã được giao tới bạn. Hãy xác nhận đã nhận hàng để tích điểm nhé!",
                    "{\"order_id\":" + orderId + "}"));
        } else {
            orders.ownerOf(orderId).ifPresent(ownerId -> notifications.gui(ownerId, "order_status",
                    "Giao đơn " + shipment.get("ma_don") + " chưa thành công",
                    "Nhân viên giao hàng sẽ liên hệ để giao lại cho bạn.",
                    "{\"order_id\":" + orderId + "}"));
        }
    }

    /** Lưu ảnh bằng chứng giao hàng, trả đường dẫn để gửi kèm kết quả. */
    public String saveProof(MultipartFile file) {
        return LuuAnh.luu(file);
    }

    private Map<String, Object> find(long id) {
        return shipping.shipment(id).orElseThrow(() -> LoiApiException.notFound("Không có vận đơn này."));
    }

    /** Vận đơn phải được phân công cho chính người đang đăng nhập. */
    private Map<String, Object> own(long id, long userId) {
        var shipment = find(id);
        Object staff = shipment.get("nhan_vien_id");
        if (staff == null || ((Number) staff).longValue() != userId) throw LoiApiException.notFound("Không có vận đơn này.");
        return shipment;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private long user(String email) {
        return users.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }
}
