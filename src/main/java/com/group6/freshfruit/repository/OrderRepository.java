package com.group6.freshfruit.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Đơn hàng, dòng đơn, lịch sử trạng thái và giữ/xuất tồn theo lô. Trigger DB kiểm chuyển trạng thái và tồn. *
 * LƯU Ý KHI SỬA:
 * - lotsFor() khóa các lô (FOR UPDATE) trước khi đọc tồn để hai đơn cùng lúc không giữ trùng hàng. Bỏ khóa là bán quá tồn; chỉ gọi trong transaction của service.
 */
@Repository
public class OrderRepository {

    /** Một lô còn hàng của biến thể, xếp hạn dùng gần nhất trước. */
    public record LoCon(long lotId, long available, BigDecimal rawKg, boolean hasCost) {}

    /** Số lượng đang giữ cho đơn theo lô và biến thể. */
    public record Giu(long lotId, long variantId, int quantity) {}

    private static final String HEADER = """
            SELECT o.id, o.user_id, o.order_no AS ma, o.status_code AS trang_thai, o.status_reason AS ly_do,
                   o.payment_method_code AS phuong_thuc, o.payment_status_code AS thanh_toan, o.payment_due_at AS han_thanh_toan,
                   o.ship_to_name AS nguoi_nhan, o.ship_to_phone AS sdt, o.ship_to_line AS dia_chi, z.name AS ten_vung,
                   o.delivery_date AS ngay_giao, CONCAT(TIME_FORMAT(s.start_time, '%H:%i'), '-', TIME_FORMAT(s.end_time, '%H:%i')) AS khung_gio,
                   t.subtotal AS tam_tinh, t.ship_fee_snapshot AS phi_ship, t.voucher_discount AS giam_voucher,
                   t.points_discount AS giam_diem, t.total AS tong_tien, o.voucher_id, o.points_used, o.created_at AS ngay_dat,
                   u.full_name AS khach, u.phone AS sdt_khach
            FROM orders o
            JOIN v_order_totals t ON t.order_id = o.id
            JOIN delivery_zones z ON z.id = o.zone_id
            LEFT JOIN delivery_slots s ON s.id = o.slot_id
            LEFT JOIN users u ON u.id = o.user_id""";

    private final JdbcClient jdbc;

    OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Map<String, Object>> byIdempotencyKey(long userId, String key) {
        return jdbc.sql(HEADER + " WHERE o.user_id = ? AND o.idempotency_key = ?").params(userId, key).query().listOfRows().stream().findFirst();
    }

    /** Đơn của khách (userId khác null) hoặc toàn shop lọc theo trạng thái (userId null). */
    public List<Map<String, Object>> list(Long userId, String status) {
        return jdbc.sql(HEADER + " WHERE (? IS NULL OR o.user_id = ?) AND (? IS NULL OR o.status_code = ?) ORDER BY o.id DESC")
                .params(userId, userId, status, status).query().listOfRows();
    }

    /**
     * Đơn của khách cộng các đơn giao tới SĐT của khách nhưng thuộc người khác (đơn khách vãng lai).
     * Chỉ đọc: schema bắt `orders.user_id` NOT NULL nên không gán lại chủ đơn (xem SPEC).
     * Trả kèm `don_guest` = 1 cho đơn không phải của chính khách.
     */
    public List<Map<String, Object>> lichSuMuaGomGuest(long userId, String phone) {
        return jdbc.sql("SELECT h.*, (h.user_id <> ?) AS don_guest FROM (" + HEADER + """
                 WHERE (o.user_id = ? OR (o.ship_to_phone = ? AND o.user_id <> ?))) h
                 ORDER BY h.id DESC""")
                .params(userId, userId, phone, userId).query().listOfRows();
    }

    public Optional<Map<String, Object>> find(long id) {
        return jdbc.sql(HEADER + " WHERE o.id = ?").param(id).query().listOfRows().stream().findFirst();
    }

    public Optional<Long> ownerOf(long orderId) {
        return jdbc.sql("SELECT user_id FROM orders WHERE id = ?").param(orderId).query(Long.class).optional();
    }

    public List<Map<String, Object>> items(long orderId) {
        return jdbc.sql("""
                SELECT oi.id, v.sku, COALESCE(p.name, c.name) AS ten, oi.quantity AS so_luong, oi.unit_price_snapshot AS don_gia,
                       oi.quantity * oi.unit_price_snapshot - oi.discount_snapshot AS thanh_tien
                FROM order_items oi
                LEFT JOIN product_variants v ON v.id = oi.variant_id
                LEFT JOIN products p ON p.id = v.product_id
                LEFT JOIN combos c ON c.id = oi.combo_id
                WHERE oi.order_id = ? ORDER BY oi.id""").param(orderId).query().listOfRows();
    }

    /** Dòng SKU của sản phẩm trong các đơn đã giao hoặc hoàn tất, mới nhất trước. Dòng combo chưa tính. */
    public List<Map<String, Object>> salesOfProduct(long productId) {
        return jdbc.sql("""
                SELECT o.id AS don_id, o.order_no AS ma_don, DATE_FORMAT(DATE_ADD(o.created_at, INTERVAL 7 HOUR), '%Y-%m-%d') AS ngay_dat,
                       u.full_name AS khach, v.sku, oi.quantity AS so_luong, oi.unit_price_snapshot AS don_gia,
                       oi.net_paid_snapshot AS thuc_tra, o.status_code AS trang_thai
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                JOIN users u ON u.id = o.user_id
                JOIN product_variants v ON v.id = oi.variant_id
                WHERE v.product_id = ? AND o.status_code IN ('delivered', 'completed')
                ORDER BY o.id DESC, oi.id""").param(productId).query().listOfRows();
    }

    public List<Map<String, Object>> timeline(long orderId) {
        return jdbc.sql("""
                SELECT h.to_code AS trang_thai, h.reason AS ly_do, h.changed_at AS thoi_diem, u.full_name AS nguoi_doi
                FROM order_status_history h LEFT JOIN users u ON u.id = h.changed_by
                WHERE h.order_id = ? ORDER BY h.id""").param(orderId).query().listOfRows();
    }

    /**
     * Ghi đơn với snapshot giảm giá NGAY LÚC INSERT: đơn và dòng đơn là bảng bất biến,
     * thêm voucher/điểm sau khi insert là không thể.
     */
    public long insertOrder(long shopId, String orderNo, long userId, Map<String, Object> address, long zoneId, Long slotId, LocalDate date,
            BigDecimal shipFee, String method, String status, boolean holdPayment, String key,
            Long voucherId, BigDecimal voucherDiscount, int pointsUsed, BigDecimal pointsDiscount) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO orders (shop_id, order_no, user_id, ship_to_name, ship_to_phone, ship_to_line, zone_id, slot_id, delivery_date,
                                    ship_fee_snapshot, voucher_id, voucher_discount, points_used, points_discount,
                                    status_code, status_changed_by, payment_method_code, payment_status_code,
                                    payment_due_at, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'unpaid',
                        IF(?, DATE_ADD(NOW(3), INTERVAL fn_setting_int(?, 'order_hold_minutes') MINUTE), NULL), ?)""")
                .params(shopId, orderNo, userId, address.get("ten_nguoi_nhan"), address.get("sdt"), address.get("dia_chi"), zoneId, slotId, date,
                        shipFee, voucherId, voucherDiscount, pointsUsed, pointsDiscount, status, userId, method,
                        holdPayment, shopId, key).update(keys);
        return keys.getKey().longValue();
    }

    /**
     * Một dòng đơn. `netPaid` là tiền hàng thực trả của dòng (đã chia voucher và điểm),
     * KHÔNG gồm phí ship — đây là cơ sở tích điểm. CHECK của DB đòi netPaid ≤ thành tiền − giảm giá.
     */
    public void insertItem(long orderId, long variantId, int quantity, BigDecimal price, BigDecimal discount) {
        jdbc.sql("""
                INSERT INTO order_items (order_id, variant_id, quantity, unit_price_snapshot, discount_snapshot, net_paid_snapshot)
                VALUES (?, ?, ?, ?, ?, ?)""")
                .params(orderId, variantId, quantity, price, discount,
                        price.multiply(BigDecimal.valueOf(quantity)).subtract(discount)).update();
    }

    /** Một dòng combo trong đơn; `combo_id` dùng chung cho mọi thành phần của combo đó. */
    public void insertComboItem(long orderId, long comboId, int quantity, BigDecimal price, BigDecimal discount) {
        jdbc.sql("""
                INSERT INTO order_items (order_id, combo_id, quantity, unit_price_snapshot, discount_snapshot, net_paid_snapshot)
                VALUES (?, ?, ?, ?, ?, ?)""")
                .params(orderId, comboId, quantity, price, discount,
                        price.multiply(BigDecimal.valueOf(quantity)).subtract(discount)).update();
    }

    /** Tổng tiền hàng thực trả của đơn (không gồm ship) — cơ sở tích điểm khi đơn hoàn tất. */
    public BigDecimal netPaidTotal(long orderId) {
        return jdbc.sql("SELECT COALESCE(SUM(quantity * unit_price_snapshot - discount_snapshot), 0) FROM order_items WHERE order_id = ?")
                .param(orderId).query(BigDecimal.class).single();
    }

    /** Số đơn đang giữ khung giờ và mức tối đa của khung đó trong ngày. */
    public Map<String, Object> slotLoad(long slotId, LocalDate date) {
        return jdbc.sql("""
                SELECT COALESCE((SELECT order_count FROM v_slot_usage WHERE slot_id = s.id AND delivery_date = ?), 0) AS da_dat,
                       COALESCE(s.max_orders, fn_setting_int(s.shop_id, 'max_orders_per_slot')) AS toi_da
                FROM delivery_slots s WHERE s.id = ? AND s.is_active = 1""").params(date, slotId).query().listOfRows().stream().findFirst().orElse(null);
    }

    /**
     * Lô đạt, chưa hết hạn trước ngày giao của sản phẩm chứa biến thể; hạn gần nhất trước (FEFO).
     * Mỗi lô kèm số gói đã đóng còn rảnh của biến thể, kg thô còn lại và lô đã có giá nhập chưa (chưa có thì không đóng thêm được).
     */
    public List<LoCon> lotsFor(long variantId, LocalDate deliveryDate) {
        // Khóa các lô của sản phẩm tới hết giao dịch: đơn đặt cùng lúc phải chờ rồi đọc tồn đã trừ.
        jdbc.sql("SELECT lt.id FROM lots lt JOIN product_variants v ON v.product_id = lt.product_id WHERE v.id = ? AND lt.status_code = 'passed' FOR UPDATE")
                .param(variantId).query().listOfRows();
        return jdbc.sql("""
                SELECT lt.id, COALESCE(s.available, 0), fn_lot_raw_kg(lt.id), (lt.unit_cost_per_kg IS NOT NULL)
                FROM lots lt JOIN product_variants v ON v.product_id = lt.product_id
                LEFT JOIN v_stock_by_lot_variant s ON s.lot_id = lt.id AND s.variant_id = v.id
                WHERE v.id = ? AND lt.status_code = 'passed' AND lt.expires_on >= ?
                ORDER BY lt.expires_on, lt.id""").params(variantId, deliveryDate)
                .query((rs, n) -> new LoCon(rs.getLong(1), rs.getLong(2), rs.getBigDecimal(3), rs.getBoolean(4))).list();
    }

    /** Kg của một đơn vị bán: quy cách nhân hệ số đổi ra kg. */
    public BigDecimal kgPerUnit(long variantId) {
        return jdbc.sql("SELECT v.quantity * u.factor_to_kg FROM product_variants v JOIN weight_units u ON u.id = v.weight_unit_id WHERE v.id = ?")
                .param(variantId).query(BigDecimal.class).single();
    }

    /** Dòng phiếu đóng gói: tăng số gói, trừ kg thô của lô; giá vốn một gói = giá nhập mỗi kg nhân kg mỗi gói. */
    public void insertPackLine(long docId, long lotId, long variantId, int quantity) {
        jdbc.sql("""
                INSERT INTO stock_document_lines (document_id, lot_id, variant_id, quantity_delta, kg_delta, unit_cost_snapshot)
                SELECT ?, lt.id, v.id, ?, ? * v.quantity * u.factor_to_kg, ROUND(lt.unit_cost_per_kg * v.quantity * u.factor_to_kg, 2)
                FROM lots lt, product_variants v JOIN weight_units u ON u.id = v.weight_unit_id WHERE lt.id = ? AND v.id = ?""")
                .params(docId, quantity, quantity, lotId, variantId).update();
    }

    /** Số đang giữ của đơn còn lại sau khi trừ phần đã nhả hoặc đã xuất. */
    public List<Giu> holds(long orderId) {
        return jdbc.sql("""
                SELECT l.lot_id, l.variant_id, SUM(l.quantity_delta) FROM stock_document_lines l JOIN stock_documents d ON d.id = l.document_id
                WHERE d.order_id = ? AND d.doc_type_code IN ('reserve', 'release', 'issue')
                GROUP BY l.lot_id, l.variant_id HAVING SUM(l.quantity_delta) > 0""").param(orderId)
                .query((rs, n) -> new Giu(rs.getLong(1), rs.getLong(2), rs.getInt(3))).list();
    }

    /** orderId = null cho phiếu không gắn đơn (đóng gói). */
    public long insertDoc(long shopId, String docNo, String type, Long orderId, long userId) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO stock_documents (shop_id, doc_no, doc_type_code, order_id, created_by) VALUES (?, ?, ?, ?, ?)")
                .params(shopId, docNo, type, orderId, userId).update(keys);
        return keys.getKey().longValue();
    }

    /** Dòng phiếu giữ/nhả/xuất; giá vốn lấy từ giá nhập mỗi kg của lô nhân kg mỗi đơn vị, giá bán lấy từ dòng đơn. */
    public void insertDocLine(long docId, long lotId, long variantId, int delta, long orderId) {
        jdbc.sql("""
                INSERT INTO stock_document_lines (document_id, lot_id, variant_id, quantity_delta, kg_delta, unit_cost_snapshot, unit_price_snapshot)
                SELECT ?, lt.id, v.id, ?, 0, ROUND(COALESCE(lt.unit_cost_per_kg, 0) * v.quantity, 2),
                       (SELECT oi.unit_price_snapshot FROM order_items oi WHERE oi.order_id = ? AND oi.variant_id = v.id LIMIT 1)
                FROM lots lt, product_variants v WHERE lt.id = ? AND v.id = ?""")
                .params(docId, delta, orderId, lotId, variantId).update();
    }

    /** Đổi trạng thái đơn; trigger DB chặn chuyển không hợp lệ và ghi lịch sử. Trả 0 nếu đơn không còn ở trạng thái cũ. */
    public int changeStatus(long orderId, String from, String to, String reason, long userId) {
        return jdbc.sql("UPDATE orders SET status_code = ?, status_reason = ?, status_changed_by = ? WHERE id = ? AND status_code = ?")
                .params(to, reason, userId, orderId, from).update();
    }

    public void setPaymentStatus(long orderId, String status) {
        jdbc.sql("UPDATE orders SET payment_status_code = ? WHERE id = ?").params(status, orderId).update();
    }

    public Optional<String> status(long orderId) {
        return jdbc.sql("SELECT status_code FROM orders WHERE id = ?").param(orderId).query(String.class).optional();
    }
}
