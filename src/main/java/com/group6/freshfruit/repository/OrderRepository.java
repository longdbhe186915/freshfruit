package com.group6.freshfruit.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Đơn hàng, dòng đơn, lịch sử trạng thái và giữ/xuất tồn theo lô. Trigger DB kiểm tồn và tự ghi lịch sử; cạnh chuyển trạng thái do service kiểm. *
 * LƯU Ý KHI SỬA:
 * - lotsFor() khóa các lô (FOR UPDATE) trước khi đọc tồn để hai đơn cùng lúc không giữ trùng hàng. Bỏ khóa là bán quá tồn; chỉ gọi trong transaction của service.
 * - Đơn mới không ghi khung giờ (slot_id = NULL); delivery_date = ngày đặt (OrderService.place).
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
                   t.points_discount AS giam_diem, t.total AS tong_tien, o.voucher_id, o.points_used, DATE_FORMAT(o.created_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS ngay_dat,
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

    /** Tóm tắt món của mọi đơn một khách, cho danh sách Đơn hàng của tôi: order_id -> "Táo × 2, Cam × 1". */
    public Map<Long, String> tomTatMon(long userId) {
        var out = new java.util.HashMap<Long, String>();
        jdbc.sql("""
                SELECT oi.order_id, GROUP_CONCAT(CONCAT(COALESCE(p.name, c.name), ' × ', oi.quantity) ORDER BY oi.id SEPARATOR ', ') AS mon
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                LEFT JOIN product_variants v ON v.id = oi.variant_id
                LEFT JOIN products p ON p.id = v.product_id
                LEFT JOIN combos c ON c.id = oi.combo_id
                WHERE o.user_id = ? GROUP BY oi.order_id""").param(userId).query()
                .listOfRows().forEach(r -> out.put(((Number) r.get("order_id")).longValue(), String.valueOf(r.get("mon"))));
        return out;
    }

    public Optional<Map<String, Object>> find(long id) {
        return jdbc.sql(HEADER + " WHERE o.id = ?").param(id).query().listOfRows().stream().findFirst();
    }

    public Optional<Long> ownerOf(long orderId) {
        return jdbc.sql("SELECT user_id FROM orders WHERE id = ?").param(orderId).query(Long.class).optional();
    }

    public List<Map<String, Object>> items(long orderId) {
        return jdbc.sql("""
                SELECT oi.id, oi.combo_id, oi.variant_id, v.product_id, v.sku, COALESCE(p.name, c.name) AS ten,
                       (SELECT i.url FROM product_images i WHERE i.product_id = p.id ORDER BY i.is_primary DESC, i.id LIMIT 1) AS anh,
                       oi.quantity AS so_luong, oi.unit_price_snapshot AS don_gia,
                       oi.quantity * oi.unit_price_snapshot - oi.discount_snapshot AS thanh_tien
                FROM order_items oi
                LEFT JOIN product_variants v ON v.id = oi.variant_id
                LEFT JOIN products p ON p.id = v.product_id
                LEFT JOIN combos c ON c.id = oi.combo_id
                WHERE oi.order_id = ? ORDER BY oi.id""").param(orderId).query().listOfRows();
    }

    /** Dòng đơn để mua lại: `variant_id` hoặc `combo_id`, `so_luong`, `ten` (tên sản phẩm hoặc combo). */
    public List<Map<String, Object>> dongMuaLai(long orderId) {
        return jdbc.sql("""
                SELECT oi.variant_id, oi.combo_id, oi.quantity AS so_luong, COALESCE(p.name, c.name) AS ten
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
                SELECT h.to_code AS trang_thai, h.reason AS ly_do, DATE_FORMAT(h.changed_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS thoi_diem, u.full_name AS nguoi_doi
                FROM order_status_history h LEFT JOIN users u ON u.id = h.changed_by
                WHERE h.order_id = ? ORDER BY h.id""").param(orderId).query().listOfRows();
    }

    /**
     * Ghi đơn với snapshot giảm giá NGAY LÚC INSERT: đơn và dòng đơn là bảng bất biến,
     * thêm voucher/điểm sau khi insert là không thể.
     */
    public long insertOrder(long shopId, String orderNo, long userId, Map<String, Object> address, long zoneId, LocalDate date,
            BigDecimal shipFee, String method, String status, LocalDateTime paymentDueAt, String key,
            Long voucherId, BigDecimal voucherDiscount, int pointsUsed, BigDecimal pointsDiscount) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO orders (shop_id, order_no, user_id, ship_to_name, ship_to_phone, ship_to_line, zone_id, slot_id, delivery_date,
                                    ship_fee_snapshot, voucher_id, voucher_discount, points_used, points_discount,
                                    status_code, status_changed_by, payment_method_code, payment_status_code,
                                    payment_due_at, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'unpaid', ?, ?)""")
                .params(shopId, orderNo, userId, address.get("ten_nguoi_nhan"), address.get("sdt"), address.get("dia_chi"), zoneId, date,
                        shipFee, voucherId, voucherDiscount, pointsUsed, pointsDiscount, status, userId, method,
                        paymentDueAt, key).update(keys);
        return keys.getKey().longValue();
    }

    /**
     * Một dòng đơn. `discount_snapshot` = 0 vì chưa có giảm giá theo dòng: giảm voucher và điểm đã nằm ở
     * orders.voucher_discount / points_discount, view v_order_totals trừ chúng một lần ở cấp đơn.
     * `netPaid` là tiền hàng thực trả của dòng sau khi chia voucher và điểm, KHÔNG gồm phí ship;
     * là cơ sở tích điểm và trần hoàn tiền khiếu nại. CHECK của DB đòi 0 ≤ netPaid ≤ số lượng × đơn giá.
     */
    public void insertItem(long orderId, long variantId, int quantity, BigDecimal price, BigDecimal netPaid) {
        jdbc.sql("""
                INSERT INTO order_items (order_id, variant_id, quantity, unit_price_snapshot, discount_snapshot, net_paid_snapshot)
                VALUES (?, ?, ?, ?, 0, ?)""")
                .params(orderId, variantId, quantity, price, netPaid).update();
    }

    /** Một dòng combo trong đơn; tiền như insertItem(). */
    public void insertComboItem(long orderId, long comboId, int quantity, BigDecimal price, BigDecimal netPaid) {
        jdbc.sql("""
                INSERT INTO order_items (order_id, combo_id, quantity, unit_price_snapshot, discount_snapshot, net_paid_snapshot)
                VALUES (?, ?, ?, ?, 0, ?)""")
                .params(orderId, comboId, quantity, price, netPaid).update();
    }

    /** Tổng tiền hàng thực trả của đơn (không gồm ship), cơ sở tích điểm khi đơn hoàn tất. */
    public BigDecimal netPaidTotal(long orderId) {
        return jdbc.sql("SELECT COALESCE(SUM(net_paid_snapshot), 0) FROM order_items WHERE order_id = ?")
                .param(orderId).query(BigDecimal.class).single();
    }

    /** Đơn đã có khoản hoàn tiền hoàn tất; không cộng earn nếu đơn được xác nhận sau khi đã hoàn. */
    public boolean hasCompletedRefund(long orderId) {
        return jdbc.sql("SELECT EXISTS(SELECT 1 FROM order_refunds WHERE order_id = ? AND status_code = 'completed')")
                .param(orderId).query(Boolean.class).single();
    }

    /**
     * Khối lượng giỏ của khách, mỗi biến thể một dòng: `so_luong_gio`, `so_luong_moi_phan` (1 với dòng SKU,
     * số biến thể trong một combo với dòng combo), `quy_cach`, `he_so_kg` (g quy về kg).
     */
    public List<Map<String, Object>> khoiLuongGio(long userId) {
        return jdbc.sql("""
                SELECT ci.quantity AS so_luong_gio, 1 AS so_luong_moi_phan, v.quantity AS quy_cach, u.factor_to_kg AS he_so_kg
                FROM carts c JOIN cart_items ci ON ci.cart_id = c.id
                JOIN product_variants v ON v.id = ci.variant_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE c.user_id = ?
                UNION ALL
                SELECT ci.quantity, cb.quantity, v.quantity, u.factor_to_kg
                FROM carts c JOIN cart_items ci ON ci.cart_id = c.id
                JOIN combo_items cb ON cb.combo_id = ci.combo_id
                JOIN product_variants v ON v.id = cb.variant_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE c.user_id = ?""").params(userId, userId).query().listOfRows();
    }

    /** Ngưỡng miễn phí ship mặc định của shop (`app_settings.free_ship_threshold`), đọc như các cấu hình khác. */
    public Optional<BigDecimal> nguongMienPhiMacDinh(long shopId) {
        return Optional.ofNullable(jdbc.sql("SELECT fn_setting_int(?, 'free_ship_threshold')")
                .param(shopId).query(Integer.class).single()).map(BigDecimal::valueOf);
    }

    /**
     * Lô đạt, không tạm dừng bán, chưa hết hạn trước ngày `deliveryDate` (đơn mới: ngày đặt) của sản phẩm chứa biến thể; hạn gần nhất trước (FEFO).
     * Mỗi lô kèm số gói đã đóng còn rảnh của biến thể, kg thô còn lại và lô đã có giá nhập chưa (chưa có thì không đóng thêm được).
     */
    public List<LoCon> lotsFor(long variantId, LocalDate deliveryDate) {
        // Khóa các lô của sản phẩm tới hết giao dịch: đơn đặt cùng lúc phải chờ rồi đọc tồn đã trừ.
        jdbc.sql("SELECT lt.id FROM lots lt JOIN product_variants v ON v.product_id = lt.product_id WHERE v.id = ? AND lt.status_code = 'passed' AND lt.sales_paused = 0 FOR UPDATE")
                .param(variantId).query().listOfRows();
        return jdbc.sql("""
                SELECT lt.id, COALESCE(s.available, 0), fn_lot_raw_kg(lt.id), (lt.unit_cost_per_kg IS NOT NULL)
                FROM lots lt JOIN product_variants v ON v.product_id = lt.product_id
                LEFT JOIN v_stock_by_lot_variant s ON s.lot_id = lt.id AND s.variant_id = v.id
                WHERE v.id = ? AND lt.status_code = 'passed' AND lt.sales_paused = 0 AND lt.expires_on >= ?
                ORDER BY lt.expires_on, lt.id""").params(variantId, deliveryDate)
                .query((rs, n) -> new LoCon(rs.getLong(1), rs.getLong(2), rs.getBigDecimal(3), rs.getBoolean(4))).list();
    }

    /** Kg của một đơn vị bán: biến thể nhân hệ số đổi ra kg. */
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
                SELECT ?, lt.id, v.id, ?, 0, ROUND(lt.unit_cost_per_kg * v.quantity * u.factor_to_kg, 2),
                       (SELECT oi.unit_price_snapshot FROM order_items oi WHERE oi.order_id = ? AND oi.variant_id = v.id LIMIT 1)
                FROM lots lt, product_variants v JOIN weight_units u ON u.id = v.weight_unit_id WHERE lt.id = ? AND v.id = ?""")
                .params(docId, delta, orderId, lotId, variantId).update();
    }

    /** Các dòng đang giữ của đơn thuộc biến thể đã đặt giá vốn tối đa (đ/kg), mỗi lô một dòng kèm giá vốn gói của lô. */
    public List<Map<String, Object>> costCeilingLines(long orderId) {
        return jdbc.sql("""
                SELECT l.variant_id, v.sku, v.quantity AS so_luong, u.code AS don_vi, u.factor_to_kg AS he_so,
                       v.quantity * u.factor_to_kg AS kg_moi_goi, p.name AS ten_san_pham, lt.lot_code AS ma_lo, SUM(l.quantity_delta) AS so_goi,
                       MAX(""" + StockCostReconciliation.COST_SQL + """
                       ) AS gia_von_goi, CAST(ce.value_text AS DECIMAL(14,2)) AS gia_tran
                FROM stock_documents d JOIN stock_document_lines l ON l.document_id = d.id
                JOIN lots lt ON lt.id = l.lot_id JOIN product_variants v ON v.id = l.variant_id
                JOIN products p ON p.id = v.product_id JOIN weight_units u ON u.id = v.weight_unit_id
                JOIN app_settings ce ON ce.shop_id = d.shop_id AND ce.setting_key = CONCAT('cost_ceiling_variant_', l.variant_id)
                     AND ce.value_text REGEXP '^[0-9]+([.][0-9]+)?$'
                WHERE d.order_id = ? AND d.doc_type_code IN ('reserve', 'release', 'issue')
                GROUP BY l.variant_id, v.sku, v.quantity, u.code, u.factor_to_kg, p.name, lt.id, lt.lot_code, lt.expires_on, ce.value_text
                HAVING SUM(l.quantity_delta) > 0
                ORDER BY l.variant_id, lt.expires_on, lt.id""").param(orderId).query().listOfRows();
    }

    /** Đổi trạng thái đơn có điều kiện trạng thái cũ; trigger DB tự ghi lịch sử. Trả 0 nếu đơn không còn ở trạng thái cũ. */
    public int changeStatus(long orderId, String from, String to, String reason, long userId) {
        return jdbc.sql("UPDATE orders SET status_code = ?, status_reason = ?, status_changed_by = ? WHERE id = ? AND status_code = ?")
                .params(to, reason, userId, orderId, from).update();
    }

    /**
     * Thanh toán online thành công: một câu UPDATE đổi cả trạng thái đơn và trạng thái tiền, có điều kiện
     * đơn còn `pending_payment`; `status_changed_by` = NULL (hệ thống). Trả 0 nếu đơn đã đổi trạng thái.
     */
    public int xacNhanDaThanhToan(long orderId) {
        return jdbc.sql("""
                UPDATE orders SET status_code = 'pending_confirm', payment_status_code = 'paid',
                       status_reason = 'Đã thanh toán online', status_changed_by = NULL
                WHERE id = ? AND status_code = 'pending_payment'""").param(orderId).update();
    }

    /**
     * Đơn online chưa trả đổi sang COD (PaymentService.doiSangCod): bỏ hạn thanh toán, vào hàng chờ xác nhận.
     * Có điều kiện còn `pending_payment`; trigger DB ghi lịch sử. Trả 0 nếu đơn đã đổi trạng thái.
     */
    public int doiSangCod(long orderId) {
        return jdbc.sql("""
                UPDATE orders SET payment_method_code = 'cod', payment_due_at = NULL, status_code = 'pending_confirm',
                       status_reason = 'Khách đổi sang thanh toán khi nhận hàng', status_changed_by = user_id
                WHERE id = ? AND status_code = 'pending_payment'""").param(orderId).update();
    }

    /** Đơn online quá hạn còn chờ trả, hạn cũ nhất trước. `now` (UTC) lấy từ bean Clock, không dùng NOW() của DB. */
    public List<Long> overdueOnline(LocalDateTime now, int limit) {
        return jdbc.sql("""
                SELECT id FROM orders
                WHERE status_code = 'pending_payment' AND payment_method_code = 'online' AND payment_due_at < ?
                ORDER BY payment_due_at LIMIT ?""").params(now, limit).query(Long.class).list();
    }

    /** Đơn online quá hạn còn chờ trả của một khách: trang Đơn hàng của tôi hủy luôn, không chờ job. */
    public List<Long> overdueOnlineOfUser(long userId, LocalDateTime now) {
        return jdbc.sql("""
                SELECT id FROM orders
                WHERE user_id = ? AND status_code = 'pending_payment' AND payment_method_code = 'online' AND payment_due_at < ?""")
                .params(userId, now).query(Long.class).list();
    }

    /**
     * Hủy đơn quá hạn: một UPDATE có điều kiện còn `pending_payment` và đã quá hạn, nên đơn vừa được thanh toán
     * (PaymentService khóa đơn trước) không bị hủy. `status_changed_by` = NULL (hệ thống). Trả 0 nếu không hủy.
     */
    public int cancelOverdue(long orderId, LocalDateTime now) {
        return jdbc.sql("""
                UPDATE orders SET status_code = 'cancelled', payment_status_code = 'expired',
                       status_reason = ?, status_changed_by = NULL
                WHERE id = ? AND status_code = 'pending_payment' AND payment_due_at < ?""").params(LY_DO_QUA_HAN, orderId, now).update();
    }

    /** Lý do lưu khi hệ thống hủy đơn quá hạn thanh toán; khách thấy ở danh sách và chi tiết đơn. */
    public static final String LY_DO_QUA_HAN = "Thanh toán quá hạn";

    public void setPaymentStatus(long orderId, String status) {
        jdbc.sql("UPDATE orders SET payment_status_code = ? WHERE id = ?").params(status, orderId).update();
    }

    public Optional<String> status(long orderId) {
        return jdbc.sql("SELECT status_code FROM orders WHERE id = ?").param(orderId).query(String.class).optional();
    }
}
