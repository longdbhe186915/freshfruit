package com.group6.freshfruit.service.delivery;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.delivery.RescheduleDeliveryRequest;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import com.group6.freshfruit.util.ImageStorage;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.service.notification.NotificationService;

/**
 * Giao hàng: kho phân công vận đơn, kho xác nhận bàn giao cho nhân viên giao, nhân viên giao bắt đầu giao rồi ghi kết quả.
 * Giao thành công: đơn sang "đã giao", COD thì ghi đã thu tiền. Giao thất bại: vận đơn sang "thất bại", có thể giao lại.
 * LUỒNG: staff/giao-hang.js, field-staff/giao-hang.js -> DeliveryController -> DeliveryService -> DeliveryRepository + OrderRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Giao thành công cần ảnh, thất bại cần lý do: trigger DB kiểm, đừng bỏ kiểm ở service để "cho chạy".
 * - COD ghi paid ngay khi giao thành công (câu hỏi Q2 trong shared_context.md chưa chốt). Người phụ trách giao hàng sửa chỗ này nếu quy ước khác.
 * - Vận đơn returned và hoàn hàng nhập kho chưa làm.
 */
@Service
@Transactional
public class DeliveryService {

    private final DeliveryRepository shipping;
    private final OrderRepository orders;
    private final UserRepository users;
    private final ObjectMapper json;
    private final NotificationService notifications;

    DeliveryService(DeliveryRepository shipping, OrderRepository orders, UserRepository users,
            ObjectMapper json, NotificationService notifications) {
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

    @Transactional(readOnly = true)
    public Map<String, Object> detailForShop(long id) {
        return detail(find(id));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detailForStaff(long id, String email) {
        var shipment = shipping.shipmentForStaff(id, user(email))
                .orElseThrow(() -> ApiException.notFound("Không có vận đơn này."));
        return detail(shipment);
    }

    private Map<String, Object> detail(Map<String, Object> shipment) {
        long id = ((Number) shipment.get("id")).longValue();
        var info = new LinkedHashMap<>(shipment);
        info.putAll(shipping.milestones(id));
        info.putAll(shipping.returnReceipt(id));
        String returnLines=(String)info.get("bien_ban_dong");
        info.put("bien_ban_dong",returnLines==null?List.of():Arrays.asList(json.readValue(returnLines,Map[].class)));
        var attempts = shipping.attempts(id).stream().map(row -> {
            var result = new LinkedHashMap<>(row);
            String photos = (String) row.get("anh");
            result.put("anh", photos == null ? List.of() : Arrays.asList(json.readValue(photos, String[].class)));
            return result;
        }).toList();
        return Map.of("van_don", info, "dong_hang", shipping.shipmentItems(id), "lich_su", attempts,
                "lich_hen", shipping.schedulingHistory(id));
    }

    /** Vận đơn của nhân viên giao hàng đang đăng nhập. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine(String email) {
        return mine(email, false);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine(String email, boolean includeHistory) {
        return shipping.shipments(null, user(email)).stream()
                .filter(s -> includeHistory || !List.of("delivered", "returned").contains(s.get("trang_thai"))).toList();
    }

    public void assign(long shipmentId, long staffId) {
        if (!shipping.isDeliveryStaff(staffId)) throw ApiException.invalid("nhan_vien_id", "Không phải nhân viên giao hàng đang hoạt động.");
        var shipment = find(shipmentId);
        String status = (String) shipment.get("trang_thai");
        if (status.equals("created")) {
            if (shipping.moveShipment(shipmentId, "created", "assigned") == 0) {
                throw ApiException.conflict(null, "Vận đơn đã đổi trạng thái, hãy tải lại.");
            }
        } else if (!status.equals("assigned")) {
            throw ApiException.conflict(null, "Vận đơn đã giao đi, không đổi người được.");
        }
        if (shipping.assign(shipmentId, staffId) == 0) {
            throw ApiException.conflict(null, "Vận đơn đã bàn giao hoặc đã giao đi, không đổi người được.");
        }

        notifications.gui(staffId, "order_status", "Được phân công vận đơn " + shipment.get("ma_van_don"),
                "Bạn được phân công giao đơn " + shipment.get("ma_don") + ".",
                "{\"order_id\":" + shipment.get("don_id") + "}");
    }

    /** Kho xác nhận đã bàn giao vận đơn đang ở trạng thái assigned cho nhân viên được phân công. */
    public void handOver(long shipmentId, long expectedStaffId, Instant expectedAssignedAt) {
        if (expectedStaffId <= 0 || expectedAssignedAt == null) {
            throw ApiException.invalid(null, "Cần xác nhận người giao và mốc phân công đang hiển thị.");
        }
        var shipment = find(shipmentId);
        String status = (String) shipment.get("trang_thai");
        if ("handed_over".equals(status) || ("assigned".equals(status) && shipment.get("ban_giao_luc") != null)) {
            throw ApiException.conflict(null, "Vận đơn đã được bàn giao trước đó.");
        }
        if (!"assigned".equals(status)) {
            throw ApiException.conflict(null, "Vận đơn không ở trạng thái chờ bàn giao.");
        }
        if (shipment.get("nhan_vien_id") == null || shipment.get("phan_cong_luc") == null) {
            throw ApiException.conflict(null, "Vận đơn chưa được phân công nhân viên giao.");
        }
        if (shipping.handOver(shipmentId, expectedStaffId, expectedAssignedAt) == 0) {
            throw ApiException.conflict(null, "Phân công đã thay đổi hoặc vận đơn đã được bàn giao. Vui lòng tải lại danh sách và xác nhận lại.");
        }
    }

    public void reschedule(long shipmentId, RescheduleDeliveryRequest form, String email) {
        if (form.hen_lai_luc() == null || !form.hen_lai_luc().isAfter(Instant.now())
                || form.hen_lai_luc().isAfter(Instant.parse("9999-12-31T23:59:59Z"))) {
            throw ApiException.invalid("hen_lai_luc", "Chọn thời gian giao lại trong tương lai.");
        }
        if (blank(form.ly_do()) || form.ly_do().length() > 500 || form.lan_giao() == null || form.lan_giao() <= 0) {
            throw ApiException.invalid(null, "Nhập lý do tối đa 500 ký tự và số lần giao đang hiển thị.");
        }
        var shipment = find(shipmentId);
        if ("refused".equals(shipment.get("ly_do_that_bai"))) {
            throw ApiException.conflict(null, "Kh\u00e1ch \u0111\u00e3 t\u1eeb ch\u1ed1i nh\u1eadn h\u00e0ng, kh\u00f4ng th\u1ec3 h\u1eb9n giao l\u1ea1i. Vui l\u00f2ng y\u00eau c\u1ea7u ho\u00e0n kho.");
        }
        var appointment = form.hen_lai_luc().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        if (shipping.reschedule(shipmentId, form.lan_giao(), appointment) == 0) {
            throw ApiException.conflict(null, "Vận đơn/lần giao đã thay đổi, chưa bàn giao hoặc lịch hẹn đã qua. Hãy tải lại.");
        }
        String reason = form.ly_do().trim();
        String payload = json.writeValueAsString(Map.of("event", "delivery_rescheduled", "shipment_id", shipmentId,
                "order_id", shipment.get("don_id"), "hen_lai_luc", appointment.toString(), "ly_do", reason,
                "nguoi_hen", email, "lan_giao", form.lan_giao()));
        String time = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).format(appointment);
        notifications.gui(((Number) shipment.get("nhan_vien_id")).longValue(), "order_status", "Lịch giao lại " + shipment.get("ma_van_don"),
                "Giao lại lúc " + time + " (giờ Việt Nam). Lý do: " + reason, payload);
    }

    /** Kho/chủ shop yêu cầu hoàn kho cho vận đơn giao thất bại; giữ người giao, lịch sử và COD. */
    public void requestReturn(long shipmentId, ReturnToStockRequest form, String email) {
        if (form == null || blank(form.ly_do()) || form.ly_do().length() > 500) {
            throw ApiException.invalid("ly_do", "Nhập lý do hoàn kho tối đa 500 ký tự.");
        }
        if (form.lan_giao() == null || form.lan_giao() <= 0) {
            throw ApiException.invalid("lan_giao", "Thiếu số lần giao đang xác nhận.");
        }
        var shipment = find(shipmentId);
        String status = (String) shipment.get("trang_thai");
        if ("returning".equals(status) || "returned".equals(status)) {
            throw ApiException.conflict(null, "Vận đơn đã có yêu cầu hoàn kho trước đó.");
        }
        if (!"failed".equals(status)) {
            throw ApiException.conflict(null, "Chỉ yêu cầu hoàn kho cho vận đơn đang ở trạng thái giao thất bại.");
        }
        Object staff = shipment.get("nhan_vien_id");
        if (staff == null) {
            throw ApiException.conflict(null, "Vận đơn chưa có nhân viên giao.");
        }
        if (shipping.requestReturn(shipmentId, form.lan_giao()) == 0) {
            throw ApiException.conflict(null, "Vận đơn hoặc lần giao đã thay đổi, hãy tải lại danh sách.");
        }
        String reason = form.ly_do().trim();
        String payload = json.writeValueAsString(Map.of(
                "event", "delivery_return_requested",
                "shipment_id", shipmentId,
                "order_id", shipment.get("don_id"),
                "ly_do", reason,
                "nguoi_yeu_cau", email,
                "lan_giao", form.lan_giao()));
        notifications.gui(((Number) staff).longValue(), "order_status",
                "Yêu cầu hoàn kho vận đơn " + shipment.get("ma_van_don"),
                "Vận đơn " + shipment.get("ma_van_don") + " (đơn " + shipment.get("ma_don")
                        + ") cần mang hàng về kho. Lý do: " + reason,
                payload);
    }

    /** Bắt đầu từ đã bàn giao hoặc lịch giao lại đã đến giờ. */
    public void start(long shipmentId, String email) {
        long userId = user(email);
        var shipment = own(shipmentId, userId);
        String status = (String) shipment.get("trang_thai");
        if ("assigned".equals(status)) {
            throw ApiException.conflict(null, "Vận đơn chưa được kho xác nhận bàn giao.");
        }
        if ("returning".equals(status) || "returned".equals(status)) {
            throw ApiException.conflict(null, "Vận đơn đang chờ hoàn kho hoặc đã hoàn kho, không thể bắt đầu giao.");
        }
        if (!"handed_over".equals(status) && !"rescheduled".equals(status)) {
            throw ApiException.conflict(null, "Vận đơn chưa sẵn sàng. Giao thất bại cần kho hẹn lịch giao lại.");
        }
        if (shipment.get("ban_giao_luc") == null || shipment.get("phan_cong_luc") == null) {
            throw ApiException.conflict(null, "Vận đơn chưa có xác nhận bàn giao hợp lệ.");
        }
        if (shipping.startDelivery(shipmentId, userId, status) == 0) {
            throw ApiException.conflict(null, "Vận đơn đã đổi trạng thái, chưa bàn giao hoặc chưa đến giờ hẹn giao lại. Hãy tải lại.");
        }
        shipping.startAttempt(shipmentId, userId);
        long orderId = ((Number) shipment.get("don_id")).longValue();
        // Lần giao đầu đổi đơn sang đang giao; giao lại thì đơn đã ở đó.
        if (orders.status(orderId).filter("shipped_out"::equals).isPresent()
                && orders.changeStatus(orderId, "shipped_out", "delivering", null, userId) == 0) {
            throw ApiException.conflict(null, "Đơn đã đổi trạng thái, hãy tải lại.");
        }
        orders.ownerOf(orderId).ifPresent(ownerId -> notifications.gui(ownerId, "order_status",
                "Đơn " + shipment.get("ma_don") + " đang được giao",
                "Nhân viên giao hàng đang trên đường giao đơn đến bạn.",
                "{\"order_id\":" + orderId + "}"));
    }

    public void finish(long shipmentId, CompleteDeliveryRequest form, String email) {
        long userId = user(email);
        var shipment = own(shipmentId, userId);
        if (!shipment.get("trang_thai").equals("in_transit")) throw ApiException.conflict(null, "Vận đơn chưa bắt đầu giao.");
        if (!"success".equals(form.ket_qua()) && !"failed".equals(form.ket_qua())) {
            throw ApiException.invalid("ket_qua", "Kết quả giao hàng không hợp lệ.");
        }
        boolean success = "success".equals(form.ket_qua());
        long orderId = ((Number) shipment.get("don_id")).longValue();
        boolean cod = shipment.get("phuong_thuc").equals("cod");
        BigDecimal collected = form.cod_thu();
        if (success && cod) {
            if (collected == null) throw ApiException.invalid("cod_thu", "Nhập số tiền COD thực tế đã thu.");
            if (collected.signum() < 0 || collected.compareTo((BigDecimal) shipment.get("tong_tien")) != 0) {
                throw ApiException.invalid("cod_thu", "Số tiền COD thực thu phải bằng tổng tiền cần thu của đơn hàng.");
            }
        } else if (collected != null) {
            throw ApiException.invalid("cod_thu", "Chỉ nhập tiền COD khi giao thành công đơn thanh toán COD.");
        }
        if (success && (form.anh() == null || form.anh().isEmpty()
                || form.anh().stream().anyMatch(a -> a == null || a.isBlank()))) {
            throw ApiException.invalid("anh", "Cần ít nhất một ảnh bằng chứng giao hàng.");
        }
        if (!success && (form.ly_do_that_bai() == null || !List.of("customer_absent", "wrong_address", "refused", "other").contains(form.ly_do_that_bai()))) {
            throw ApiException.invalid("ly_do_that_bai", "Chọn lý do giao thất bại hợp lệ.");
        }
        String photos = form.anh() == null ? null : json.writeValueAsString(form.anh());
        // Trigger DB tiếp tục kiểm bằng chứng/lý do; toàn bộ cập nhật cùng transaction với tiền COD.
        if (shipping.finishAttempt(shipmentId, form.ket_qua(), success ? null : form.ly_do_that_bai(), collected, photos, form.ghi_chu()) == 0) {
            throw ApiException.conflict(null, "Không có lần giao đang mở.");
        }
        if (shipping.moveShipment(shipmentId, "in_transit", success ? "delivered" : "failed") == 0) {
            throw ApiException.conflict(null, "Vận đơn đã đổi trạng thái, hãy tải lại.");
        }
        if (success) {
            if (orders.changeStatus(orderId, "delivering", "delivered", null, userId) == 0) throw ApiException.conflict(null, "Đơn không ở trạng thái đang giao.");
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
            notifications.guiChoVaiTro("shop_owner", "order_status", "Giao thất bại đơn " + shipment.get("ma_don"),
                    "Vận đơn " + shipment.get("ma_van_don") + " giao không thành công, cần hẹn giao lại hoặc hoàn kho.",
                    "{\"order_id\":" + orderId + "}");
        }
    }

    /** Lưu ảnh bằng chứng giao hàng, trả đường dẫn để gửi kèm kết quả. */
    public String saveProof(MultipartFile file) {
        return ImageStorage.luu(file);
    }

    private Map<String, Object> find(long id) {
        return shipping.shipment(id).orElseThrow(() -> ApiException.notFound("Không có vận đơn này."));
    }

    /** Vận đơn phải được phân công cho chính người đang đăng nhập. */
    private Map<String, Object> own(long id, long userId) {
        var shipment = find(id);
        Object staff = shipment.get("nhan_vien_id");
        if (staff == null || ((Number) staff).longValue() != userId) throw ApiException.notFound("Không có vận đơn này.");
        return shipment;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private long user(String email) {
        return users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
