package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.StockOutRequest;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.repository.OrderRepository;
import com.group6.freshfruit.repository.DeliveryRepository;
import com.group6.freshfruit.util.DocumentCode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xuất kho một đơn đã duyệt: nhân viên quét mã QR từng lô trên phiếu nhặt, đúng hết thì kho ghi phiếu xuất,
 * đơn chuyển nhặt hàng rồi đã xuất kho, và tạo vận đơn chờ phân công.
 * LUỒNG: staff/xuat-kho.js -> DeliveryController -> StockOutService -> OrderRepository + DeliveryRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Xuất kho phải đi hai bước confirmed -> picking -> shipped_out; DB chỉ cho tạo vận đơn khi đơn đã ở shipped_out (trigger ORDER_NOT_READY).
 * - Phiếu issue ghi số lượng ÂM để trừ cả tồn thực tế lẫn phần đang giữ. Đổi dấu hoặc loại phiếu sẽ làm lệch tồn.
 * - Spec: .sdd/specs/feat-giao-hang/SPEC.md.
 */
@Service
@Transactional
public class StockOutService {

    private final OrderRepository orders;
    private final DeliveryRepository shipping;
    private final UserRepository users;
    private final NotificationService notifications;

    StockOutService(OrderRepository orders, DeliveryRepository shipping, UserRepository users, NotificationService notifications) {
        this.orders = orders;
        this.shipping = shipping;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> queue() {
        return shipping.exportQueue();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> pickList(long orderId) {
        var order = orders.find(orderId).orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        return Map.of("ma_don", order.get("ma"), "ngay_giao", order.get("ngay_giao"), "dong", shipping.pickLines(orderId));
    }

    /** Trả id vận đơn vừa tạo. Mọi lô trên phiếu nhặt phải có mã QR quét khớp. */
    public long export(long orderId, StockOutRequest form, String email) {
        long userId = users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
        var lines = shipping.pickLines(orderId);
        if (lines.isEmpty()) throw ApiException.conflict(null, "Đơn không còn hàng giữ để xuất, có thể đơn đã xuất.");
        Map<Long, String> scanned = form.quet().stream().collect(Collectors.toMap(StockOutRequest.Quet::lo_id, q -> q.ma_qr().trim(), (a, b) -> b));
        for (var line : lines) {
            long lotId = ((Number) line.get("lo_id")).longValue();
            if (!scanned.containsKey(lotId)) throw ApiException.invalid("ma_qr", "Chưa quét lô " + line.get("ma_lo") + ".");
            if (!scanned.get(lotId).equals(shipping.lotQr(lotId).orElse(null))) {
                throw ApiException.invalid("ma_qr", "Mã QR không khớp lô " + line.get("ma_lo") + ", kiểm tra lại hàng nhặt.");
            }
        }
        // Hai bước trạng thái liền nhau: DB chỉ cho confirmed -> picking -> shipped_out.
        if (orders.changeStatus(orderId, "confirmed", "picking", null, userId) == 0) throw ApiException.conflict(null, "Đơn không ở trạng thái chờ xuất kho.");
        orders.changeStatus(orderId, "picking", "shipped_out", null, userId);

        long docId = orders.insertDoc(users.shopId(), DocumentCode.tao("PK"), "issue", orderId, userId);
        for (var h : orders.holds(orderId)) orders.insertDocLine(docId, h.lotId(), h.variantId(), -h.quantity(), orderId);
        long shipmentId = shipping.insertShipment(orderId, DocumentCode.tao("VD"));
        String ma = orders.find(orderId).map(o -> String.valueOf(o.get("ma"))).orElse("#" + orderId);
        orders.ownerOf(orderId).ifPresent(ownerId -> notifications.gui(ownerId, "order_status",
                "Đơn " + ma + " đã xuất kho",
                "Đơn hàng đã được đóng gói xuất kho và chờ bàn giao vận chuyển.", "{\"order_id\":" + orderId + "}"));
        return shipmentId;
    }
}
