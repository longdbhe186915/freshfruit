package com.group6.freshfruit.service.inventory;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.StockOutRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import com.group6.freshfruit.util.DocumentCode;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.notification.NotificationService;

/**
 * Xuất kho một đơn đã duyệt: nhân viên kiểm tra phiếu nhặt rồi xác nhận ghi phiếu xuất,
 * đơn chuyển nhặt hàng rồi đã xuất kho, và tạo vận đơn chờ phân công.
 * LUỒNG: shared/giao-hang-quan-ly.js (màn xuất kho và giao hàng) -> DeliveryController -> StockOutService -> OrderRepository + DeliveryRepository.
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

    /** Trả id vận đơn vừa tạo. Lô và số lượng xuất lấy từ hàng đang giữ trong DB. */
    public long export(long orderId, StockOutRequest form, String email) {
        long userId = users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
        var lines = shipping.pickLines(orderId);
        if (lines.isEmpty()) throw ApiException.conflict(null, "Đơn không còn hàng giữ để xuất, có thể đơn đã xuất.");
        // Hai bước trạng thái liền nhau: DB chỉ cho confirmed -> picking -> shipped_out.
        if (orders.changeStatus(orderId, "confirmed", "picking", null, userId) == 0) throw ApiException.conflict(null, "Đơn không ở trạng thái chờ xuất kho.");
        if (orders.changeStatus(orderId, "picking", "shipped_out", null, userId) == 0) throw ApiException.conflict(null, "Trạng thái đơn đã thay đổi, tải lại trước khi xuất.");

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
