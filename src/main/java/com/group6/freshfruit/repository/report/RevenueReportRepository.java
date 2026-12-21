package com.group6.freshfruit.repository.report;

import java.math.BigDecimal;
import com.group6.freshfruit.dto.report.RevenueReportDto.CostReconciliation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import com.group6.freshfruit.repository.inventory.StockCostReconciliation;

/** Truy vấn chỉ đọc tách lớp cho báo cáo doanh thu / lãi lỗ gộp, tránh nhân dòng khi JOIN nhiều bảng. */
@Repository
public class RevenueReportRepository {

    public record DeliveredOrderRow(
            long orderId,
            String orderNo,
            String statusCode,
            BigDecimal shipFee,
            LocalDateTime deliveredAtUtc) {}

    public record OrderItemRow(
            long id,
            long orderId,
            Long variantId,
            String sku,
            Long productId,
            String productName,
            BigDecimal packQty,
            String unitCode,
            Long comboId,
            String comboName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal netPaid) {}

    public record IssueLineRow(
            long docId,
            String docNo,
            LocalDateTime createdAtUtc,
            long orderId,
            long lotId,
            String lotCode,
            BigDecimal lotCostPerKg,
            long variantId,
            String sku,
            long productId,
            String productName,
            BigDecimal packQty,
            String unitCode,
            BigDecimal factorToKg,
            int quantityDelta,
            BigDecimal unitCostSnapshot) {}

    public record ComboComponentRow(long comboId, long variantId, int qtyInCombo) {}

    public record RefundRow(
            long id,
            long orderId,
            String orderNo,
            Long complaintId,
            BigDecimal amount,
            String reason,
            String statusCode,
            LocalDateTime approvedAtUtc,
            LocalDateTime completedAtUtc,
            String transferRef,
            String orderStatus,
            BigDecimal shipFee,
            String shipmentStatus,
            LocalDateTime deliveredAtUtc,
            BigDecimal itemsNetPaid) {}

    public record ComplaintItemRow(
            long complaintId,
            long complaintItemId,
            long orderItemId,
            int claimQty,
            long orderId,
            Long variantId,
            String sku,
            String productName,
            BigDecimal packQty,
            String unitCode,
            Long comboId,
            String comboName,
            int orderQty,
            BigDecimal netPaidSnapshot) {}

    public record ShipmentReturnRow(
            long returnId,
            long shipmentId,
            long orderId,
            String orderNo,
            LocalDateTime receivedAtUtc,
            String note,
            String lineDetailsJson,
            Long stockDocumentId,
            String returnDocNo) {}

    public record VariantInfoRow(
            long variantId,
            String sku,
            long productId,
            String productName,
            BigDecimal packQty,
            String unitCode,
            BigDecimal factorToKg) {}

    public record WarehouseLossRow(
            long docId,
            String docNo,
            String docTypeCode,
            LocalDateTime createdAtUtc,
            String reason,
            long lotId,
            String lotCode,
            long productId,
            String productName,
            BigDecimal lotCostPerKg,
            Long variantId,
            String sku,
            BigDecimal packQty,
            String unitCode,
            BigDecimal factorToKg,
            int quantityDelta,
            BigDecimal kgDelta,
            BigDecimal unitCostSnapshot) {}

    public record InTransitLineRow(
            long orderId,
            String orderNo,
            String shipmentStatus,
            int quantityDelta,
            BigDecimal unitCostSnapshot,
            BigDecimal lotCostPerKg,
            BigDecimal packQty,
            BigDecimal factorToKg,
            String lotCode,
            String docNo,
            String sku,
            String productName,
            String unitCode) {}

    public record CashInRow(long orderId, String orderNo, BigDecimal shipFee, BigDecimal amount) {}

    public record PrepaidOrderRow(
            long orderId, String orderNo, BigDecimal netPrepaidAmount, LocalDateTime paidAtUtc) {}

    public record LegacyComplaintRow(long complaintId, String orderNo, String statusCode, BigDecimal amount) {}

    public record LockedStockRow(
            String lotCode, String productName, String sku, long onHand, LocalDate expiresOn, String lotStatus) {}

    private static final String VERIFIED_ONLINE_FILTER = """
             p.status_code = 'success' AND p.exception_code IS NULL
            AND (p.signature_valid = 1 OR (p.signature_valid IS NULL AND p.gateway_code = 'vnpay'
                 AND JSON_EXTRACT(p.payload, '$.gia_lap') = CAST('true' AS JSON)
                 AND JSON_UNQUOTE(JSON_EXTRACT(p.payload, '$.ket_qua')) = 'thanh_cong'))\s""";

    private final JdbcClient jdbc;

    RevenueReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Đơn đã giao / hoàn tất theo lần chuyển trạng thái sang delivered đầu tiên trong kỳ UTC. */
    public List<DeliveredOrderRow> deliveredOrders(long shopId, LocalDateTime fromUtc, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT o.id, o.order_no, o.status_code, o.ship_fee_snapshot, d.delivered_at
                FROM orders o
                JOIN (
                    SELECT order_id, MIN(changed_at) AS delivered_at
                    FROM order_status_history
                    WHERE to_code = 'delivered'
                    GROUP BY order_id
                ) d ON d.order_id = o.id
                WHERE o.shop_id = ?
                  AND o.status_code IN ('delivered', 'completed')
                  AND d.delivered_at >= ?
                  AND d.delivered_at < ?
                ORDER BY d.delivered_at DESC, o.id DESC""")
                .params(shopId, fromUtc, toUtc)
                .query((rs, n) -> new DeliveredOrderRow(
                        rs.getLong("id"),
                        rs.getString("order_no"),
                        rs.getString("status_code"),
                        rs.getBigDecimal("ship_fee_snapshot"),
                        utc(rs.getTimestamp("delivered_at"))))
                .list();
    }

    /** Kiểm tra xem có đơn delivered/completed nhưng thiếu lịch sử to_code = 'delivered' hay không. */
    public List<String> deliveredOrdersWithoutHistory(long shopId) {
        return jdbc.sql("""
                SELECT o.order_no FROM orders o
                WHERE o.shop_id = ? AND o.status_code IN ('delivered', 'completed')
                  AND NOT EXISTS (SELECT 1 FROM order_status_history h WHERE h.order_id = o.id AND h.to_code = 'delivered')
                ORDER BY o.id""")
                .param(shopId)
                .query(String.class)
                .list();
    }

    public List<OrderItemRow> orderItems(Collection<Long> orderIds) {
        if (orderIds.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT oi.id, oi.order_id, oi.variant_id, v.sku, p.id AS product_id, p.name AS product_name,
                       v.quantity AS pack_qty, u.code AS unit_code, oi.combo_id, c.name AS combo_name,
                       oi.quantity, oi.unit_price_snapshot, oi.net_paid_snapshot
                FROM order_items oi
                LEFT JOIN product_variants v ON v.id = oi.variant_id
                LEFT JOIN products p ON p.id = v.product_id
                LEFT JOIN weight_units u ON u.id = v.weight_unit_id
                LEFT JOIN combos c ON c.id = oi.combo_id
                WHERE oi.order_id IN (:ids)
                ORDER BY oi.order_id, oi.id""")
                .param("ids", orderIds)
                .query((rs, n) -> new OrderItemRow(
                        rs.getLong("id"),
                        rs.getLong("order_id"),
                        optLong(rs, "variant_id"),
                        rs.getString("sku"),
                        optLong(rs, "product_id"),
                        rs.getString("product_name"),
                        rs.getBigDecimal("pack_qty"),
                        rs.getString("unit_code"),
                        optLong(rs, "combo_id"),
                        rs.getString("combo_name"),
                        rs.getInt("quantity"),
                        rs.getBigDecimal("unit_price_snapshot"),
                        rs.getBigDecimal("net_paid_snapshot")))
                .list();
    }

    public List<IssueLineRow> issueLines(Collection<Long> orderIds) {
        if (orderIds.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT d.id AS doc_id, d.doc_no, d.created_at, d.order_id, l.lot_id, lt.lot_code, lt.unit_cost_per_kg,
                       l.variant_id, v.sku, p.id AS product_id, p.name AS product_name,
                       v.quantity AS pack_qty, u.code AS unit_code, u.factor_to_kg,
                       l.quantity_delta, %s AS unit_cost_snapshot
                FROM stock_documents d
                JOIN stock_document_lines l ON l.document_id = d.id
                JOIN lots lt ON lt.id = l.lot_id
                JOIN product_variants v ON v.id = l.variant_id
                JOIN products p ON p.id = v.product_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE d.order_id IN (:ids) AND d.doc_type_code = 'issue' AND l.quantity_delta < 0
                ORDER BY d.order_id, d.id, l.id""".formatted(StockCostReconciliation.COST_SQL))
                .param("ids", orderIds)
                .query((rs, n) -> new IssueLineRow(
                        rs.getLong("doc_id"),
                        rs.getString("doc_no"),
                        utc(rs.getTimestamp("created_at")),
                        rs.getLong("order_id"),
                        rs.getLong("lot_id"),
                        rs.getString("lot_code"),
                        rs.getBigDecimal("unit_cost_per_kg"),
                        rs.getLong("variant_id"),
                        rs.getString("sku"),
                        rs.getLong("product_id"),
                        rs.getString("product_name"),
                        rs.getBigDecimal("pack_qty"),
                        rs.getString("unit_code"),
                        rs.getBigDecimal("factor_to_kg"),
                        rs.getInt("quantity_delta"),
                        rs.getBigDecimal("unit_cost_snapshot")))
                .list();
    }

    public List<ComboComponentRow> comboComponents(Collection<Long> comboIds) {
        if (comboIds.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT ci.combo_id, ci.variant_id, ci.quantity AS qty_in_combo
                FROM combo_items ci
                WHERE ci.combo_id IN (:ids)
                ORDER BY ci.combo_id, ci.variant_id""")
                .param("ids", comboIds)
                .query((rs, n) -> new ComboComponentRow(
                        rs.getLong("combo_id"), rs.getLong("variant_id"), rs.getInt("qty_in_combo")))
                .list();
    }

    public List<RefundRow> refunds(long shopId, LocalDateTime fromUtc, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT r.id, r.order_id, o.order_no, r.complaint_id, r.amount, r.reason, r.status_code,
                       r.approved_at, r.completed_at, r.transfer_ref, o.status_code AS order_status,
                       o.ship_fee_snapshot, s.status_code AS shipment_status,
                       (SELECT MIN(h.changed_at) FROM order_status_history h WHERE h.order_id = o.id AND h.to_code = 'delivered') AS delivered_at,
                       COALESCE((SELECT SUM(oi.net_paid_snapshot) FROM order_items oi WHERE oi.order_id = o.id), 0) AS items_net_paid
                FROM order_refunds r
                JOIN orders o ON o.id = r.order_id
                LEFT JOIN shipments s ON s.order_id = o.id
                WHERE o.shop_id = ?
                  AND ((r.status_code = 'completed' AND r.completed_at >= ? AND r.completed_at < ?)
                    OR (r.status_code = 'approved' AND r.approved_at < ?))
                ORDER BY COALESCE(r.completed_at, r.approved_at) DESC, r.id DESC""")
                .params(shopId, fromUtc, toUtc, toUtc)
                .query((rs, n) -> new RefundRow(
                        rs.getLong("id"),
                        rs.getLong("order_id"),
                        rs.getString("order_no"),
                        optLong(rs, "complaint_id"),
                        rs.getBigDecimal("amount"),
                        rs.getString("reason"),
                        rs.getString("status_code"),
                        utc(rs.getTimestamp("approved_at")),
                        utc(rs.getTimestamp("completed_at")),
                        rs.getString("transfer_ref"),
                        rs.getString("order_status"),
                        rs.getBigDecimal("ship_fee_snapshot"),
                        rs.getString("shipment_status"),
                        utc(rs.getTimestamp("delivered_at")),
                        rs.getBigDecimal("items_net_paid")))
                .list();
    }

    public List<ComplaintItemRow> complaintItems(Collection<Long> complaintIds) {
        if (complaintIds.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT ci.complaint_id, ci.id AS complaint_item_id, ci.order_item_id, ci.quantity AS claim_qty,
                       oi.order_id, oi.variant_id, v.sku, p.name AS product_name, v.quantity AS pack_qty, u.code AS unit_code,
                       oi.combo_id, c.name AS combo_name, oi.quantity AS order_qty, oi.net_paid_snapshot
                FROM complaint_items ci
                JOIN order_items oi ON oi.id = ci.order_item_id
                LEFT JOIN product_variants v ON v.id = oi.variant_id
                LEFT JOIN products p ON p.id = v.product_id
                LEFT JOIN weight_units u ON u.id = v.weight_unit_id
                LEFT JOIN combos c ON c.id = oi.combo_id
                WHERE ci.complaint_id IN (:ids)
                ORDER BY ci.complaint_id, ci.id""")
                .param("ids", complaintIds)
                .query((rs, n) -> new ComplaintItemRow(
                        rs.getLong("complaint_id"),
                        rs.getLong("complaint_item_id"),
                        rs.getLong("order_item_id"),
                        rs.getInt("claim_qty"),
                        rs.getLong("order_id"),
                        optLong(rs, "variant_id"),
                        rs.getString("sku"),
                        rs.getString("product_name"),
                        rs.getBigDecimal("pack_qty"),
                        rs.getString("unit_code"),
                        optLong(rs, "combo_id"),
                        rs.getString("combo_name"),
                        rs.getInt("order_qty"),
                        rs.getBigDecimal("net_paid_snapshot")))
                .list();
    }

    public List<ShipmentReturnRow> shipmentReturns(long shopId, LocalDateTime fromUtc, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT sr.id AS return_id, sr.shipment_id, s.order_id, o.order_no, sr.received_at, sr.note,
                       CAST(sr.line_details AS CHAR) AS line_details, sr.stock_document_id, d.doc_no AS return_doc_no
                FROM shipment_returns sr
                JOIN shipments s ON s.id = sr.shipment_id
                JOIN orders o ON o.id = s.order_id
                LEFT JOIN stock_documents d ON d.id = sr.stock_document_id
                WHERE o.shop_id = ? AND sr.received_at >= ? AND sr.received_at < ?
                ORDER BY sr.received_at DESC, sr.id DESC""")
                .params(shopId, fromUtc, toUtc)
                .query((rs, n) -> new ShipmentReturnRow(
                        rs.getLong("return_id"),
                        rs.getLong("shipment_id"),
                        rs.getLong("order_id"),
                        rs.getString("order_no"),
                        utc(rs.getTimestamp("received_at")),
                        rs.getString("note"),
                        rs.getString("line_details"),
                        optLong(rs, "stock_document_id"),
                        rs.getString("return_doc_no")))
                .list();
    }

    public List<VariantInfoRow> variantInfos(Collection<Long> variantIds) {
        if (variantIds.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT v.id, v.sku, p.id AS product_id, p.name AS product_name,
                       v.quantity AS pack_qty, u.code AS unit_code, u.factor_to_kg
                FROM product_variants v
                JOIN products p ON p.id = v.product_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE v.id IN (:ids)""")
                .param("ids", variantIds)
                .query((rs, n) -> new VariantInfoRow(
                        rs.getLong("id"),
                        rs.getString("sku"),
                        rs.getLong("product_id"),
                        rs.getString("product_name"),
                        rs.getBigDecimal("pack_qty"),
                        rs.getString("unit_code"),
                        rs.getBigDecimal("factor_to_kg")))
                .list();
    }

    public List<WarehouseLossRow> warehouseLosses(long shopId, LocalDateTime fromUtc, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT d.id AS doc_id, d.doc_no, d.doc_type_code, d.created_at, d.reason,
                       l.lot_id, lt.lot_code, lt.product_id, p.name AS product_name, lt.unit_cost_per_kg,
                       l.variant_id, v.sku, v.quantity AS pack_qty, u.code AS unit_code, u.factor_to_kg,
                       l.quantity_delta, l.kg_delta, l.unit_cost_snapshot
                FROM stock_documents d
                JOIN stock_document_lines l ON l.document_id = d.id
                JOIN lots lt ON lt.id = l.lot_id
                JOIN products p ON p.id = lt.product_id
                LEFT JOIN product_variants v ON v.id = l.variant_id
                LEFT JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE d.shop_id = ?
                  AND d.doc_type_code IN ('disposal', 'loss')
                  AND d.created_at >= ?
                  AND d.created_at < ?
                ORDER BY d.created_at DESC, d.id DESC, l.id""")
                .params(shopId, fromUtc, toUtc)
                .query((rs, n) -> new WarehouseLossRow(
                        rs.getLong("doc_id"),
                        rs.getString("doc_no"),
                        rs.getString("doc_type_code"),
                        utc(rs.getTimestamp("created_at")),
                        rs.getString("reason"),
                        rs.getLong("lot_id"),
                        rs.getString("lot_code"),
                        rs.getLong("product_id"),
                        rs.getString("product_name"),
                        rs.getBigDecimal("unit_cost_per_kg"),
                        optLong(rs, "variant_id"),
                        rs.getString("sku"),
                        rs.getBigDecimal("pack_qty"),
                        rs.getString("unit_code"),
                        rs.getBigDecimal("factor_to_kg"),
                        rs.getInt("quantity_delta"),
                        rs.getBigDecimal("kg_delta"),
                        rs.getBigDecimal("unit_cost_snapshot")))
                .list();
    }

    /** Hàng đã xuất kho nhưng vận đơn chưa delivered và chưa hoàn kho tính tới cuối kỳ. */
    public List<InTransitLineRow> inTransitIssuedLines(long shopId, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT o.id AS order_id, o.order_no, s.status_code AS shipment_status, l.quantity_delta,
                       %s AS unit_cost_snapshot, lt.unit_cost_per_kg, v.quantity AS pack_qty, u.factor_to_kg,
                       lt.lot_code, d.doc_no, v.sku, p.name AS product_name, u.code AS unit_code
                FROM stock_documents d
                JOIN stock_document_lines l ON l.document_id = d.id
                JOIN orders o ON o.id = d.order_id
                JOIN shipments s ON s.order_id = o.id
                JOIN lots lt ON lt.id = l.lot_id
                JOIN product_variants v ON v.id = l.variant_id
                JOIN products p ON p.id = v.product_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE o.shop_id = ?
                  AND d.doc_type_code = 'issue'
                  AND l.quantity_delta < 0
                  AND d.created_at < ?
                  AND s.status_code NOT IN ('delivered', 'returned')
                  AND o.status_code NOT IN ('delivered', 'completed', 'cancelled', 'rejected', 'delivery_failed')
                  AND NOT EXISTS (SELECT 1 FROM shipment_returns sr WHERE sr.shipment_id = s.id)
                ORDER BY o.id, d.id, l.id""".formatted(StockCostReconciliation.COST_SQL))
                .params(shopId, toUtc)
                .query((rs, n) -> new InTransitLineRow(
                        rs.getLong("order_id"),
                        rs.getString("order_no"),
                        rs.getString("shipment_status"),
                        rs.getInt("quantity_delta"),
                        rs.getBigDecimal("unit_cost_snapshot"),
                        rs.getBigDecimal("unit_cost_per_kg"),
                        rs.getBigDecimal("pack_qty"),
                        rs.getBigDecimal("factor_to_kg"),
                        rs.getString("lot_code"),
                        rs.getString("doc_no"),
                        rs.getString("sku"),
                        rs.getString("product_name"),
                        rs.getString("unit_code")))
                .list();
    }

    public List<CostReconciliation> costReconciliations(long shopId, Collection<String> docNos) {
        if (docNos.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT d.doc_no, lt.lot_code, v.sku, l.unit_cost_snapshot AS original_cost,
                       %s AS reconciled_cost
                FROM stock_document_lines l JOIN stock_documents d ON d.id=l.document_id
                JOIN lots lt ON lt.id=l.lot_id
                JOIN product_variants v ON v.id=l.variant_id
                JOIN weight_units u ON u.id=v.weight_unit_id
                WHERE d.shop_id=:shop AND d.doc_no IN (:docs)
                HAVING reconciled_cost<>original_cost
                ORDER BY d.id,l.id""".formatted(StockCostReconciliation.COST_SQL))
                .param("shop",shopId).param("docs",docNos)
                .query((rs,n) -> new CostReconciliation(rs.getString("doc_no"),rs.getString("lot_code"),
                        rs.getString("sku"),rs.getBigDecimal("original_cost"),rs.getBigDecimal("reconciled_cost")))
                .list();
    }

    public List<CashInRow> cashInCod(long shopId, LocalDateTime fromUtc, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT o.id AS order_id, o.order_no, o.ship_fee_snapshot, SUM(a.cod_collected) AS amount
                FROM delivery_attempts a
                JOIN shipments s ON s.id = a.shipment_id
                JOIN orders o ON o.id = s.order_id
                WHERE o.shop_id = ?
                  AND o.payment_method_code = 'cod'
                  AND o.payment_status_code IN ('paid', 'refunded_outside')
                  AND a.result_code = 'success'
                  AND a.cod_collected > 0
                  AND a.ended_at >= ?
                  AND a.ended_at < ?
                GROUP BY o.id, o.order_no, o.ship_fee_snapshot""")
                .params(shopId, fromUtc, toUtc)
                .query((rs, n) -> new CashInRow(
                        rs.getLong("order_id"),
                        rs.getString("order_no"),
                        rs.getBigDecimal("ship_fee_snapshot"),
                        rs.getBigDecimal("amount")))
                .list();
    }

    public List<CashInRow> cashInOnline(long shopId, LocalDateTime fromUtc, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT t.order_id, t.order_no, t.ship_fee_snapshot, t.paid_amount AS amount
                FROM (
                    SELECT o.id AS order_id, o.order_no, o.ship_fee_snapshot, pt.paid_amount,
                           COALESCE(pc.paid_at, o.created_at) AS paid_at
                    FROM orders o
                    JOIN (
                        SELECT p.order_id, SUM(p.amount) AS paid_amount
                        FROM payment_transactions p
                        WHERE """ + VERIFIED_ONLINE_FILTER + """
                         GROUP BY p.order_id
                    ) pt ON pt.order_id = o.id
                    LEFT JOIN (
                        SELECT order_id, MIN(changed_at) AS paid_at
                        FROM order_status_history
                        WHERE to_code = 'pending_confirm'
                        GROUP BY order_id
                    ) pc ON pc.order_id = o.id
                    WHERE o.shop_id = ?
                      AND o.payment_method_code = 'online'
                      AND o.payment_status_code IN ('paid', 'refunded_outside')
                ) t
                WHERE t.paid_at >= ? AND t.paid_at < ?""")
                .params(shopId, fromUtc, toUtc)
                .query((rs, n) -> new CashInRow(
                        rs.getLong("order_id"),
                        rs.getString("order_no"),
                        rs.getBigDecimal("ship_fee_snapshot"),
                        rs.getBigDecimal("amount")))
                .list();
    }

    public List<PrepaidOrderRow> prepaidUndeliveredOrders(long shopId, LocalDateTime toUtc) {
        return jdbc.sql("""
                SELECT t.order_id, t.order_no,
                       GREATEST(0, t.paid_amount - t.refunded_amount) AS net_prepaid,
                       t.paid_at
                FROM (
                    SELECT o.id AS order_id, o.order_no, pt.paid_amount,
                           COALESCE(pc.paid_at, o.created_at) AS paid_at,
                           dl.delivered_at,
                           COALESCE((SELECT r.amount FROM order_refunds r
                                     WHERE r.order_id = o.id AND r.status_code = 'completed' AND r.completed_at < ?), 0) AS refunded_amount
                    FROM orders o
                    JOIN (
                        SELECT p.order_id, SUM(p.amount) AS paid_amount
                        FROM payment_transactions p
                        WHERE """ + VERIFIED_ONLINE_FILTER + """
                         GROUP BY p.order_id
                    ) pt ON pt.order_id = o.id
                    LEFT JOIN (
                        SELECT order_id, MIN(changed_at) AS paid_at
                        FROM order_status_history
                        WHERE to_code = 'pending_confirm'
                        GROUP BY order_id
                    ) pc ON pc.order_id = o.id
                    LEFT JOIN (
                        SELECT order_id, MIN(changed_at) AS delivered_at
                        FROM order_status_history
                        WHERE to_code = 'delivered'
                        GROUP BY order_id
                    ) dl ON dl.order_id = o.id
                    WHERE o.shop_id = ?
                      AND o.payment_method_code = 'online'
                      AND o.payment_status_code IN ('paid', 'refunded_outside')
                      AND o.status_code NOT IN ('delivered', 'completed')
                ) t
                WHERE t.paid_at < ?
                  AND (t.delivered_at IS NULL OR t.delivered_at >= ?)
                  AND GREATEST(0, t.paid_amount - t.refunded_amount) > 0""")
                .params(toUtc, shopId, toUtc, toUtc)
                .query((rs, n) -> new PrepaidOrderRow(
                        rs.getLong("order_id"),
                        rs.getString("order_no"),
                        rs.getBigDecimal("net_prepaid"),
                        utc(rs.getTimestamp("paid_at"))))
                .list();
    }

    public List<LegacyComplaintRow> legacyRefundComplaints(long shopId) {
        return jdbc.sql("""
                SELECT c.id, o.order_no, c.status_code, c.refund_amount
                FROM complaints c
                JOIN orders o ON o.id = c.order_id
                WHERE o.shop_id = ?
                  AND c.resolution_type_code = 'refund'
                  AND (c.status_code = 'compensating' OR c.compensated_at IS NOT NULL)
                  AND NOT EXISTS (SELECT 1 FROM order_refunds r WHERE r.complaint_id = c.id)
                ORDER BY c.id""")
                .param(shopId)
                .query((rs, n) -> new LegacyComplaintRow(
                        rs.getLong("id"),
                        rs.getString("order_no"),
                        rs.getString("status_code"),
                        rs.getBigDecimal("refund_amount")))
                .list();
    }

    public List<LockedStockRow> lockedOrExpiredStock(long shopId, LocalDate todayVn) {
        return jdbc.sql("""
                SELECT lt.lot_code, p.name AS product_name, v.sku, s.on_hand, lt.expires_on, lt.status_code
                FROM v_stock_by_lot_variant s
                JOIN lots lt ON lt.id = s.lot_id
                JOIN products p ON p.id = lt.product_id
                JOIN product_variants v ON v.id = s.variant_id
                WHERE lt.shop_id = ? AND s.on_hand > 0 AND (lt.status_code = 'locked' OR lt.expires_on < ?)
                ORDER BY lt.expires_on, lt.id, v.id""")
                .params(shopId, todayVn)
                .query((rs, n) -> new LockedStockRow(
                        rs.getString("lot_code"),
                        rs.getString("product_name"),
                        rs.getString("sku"),
                        rs.getLong("on_hand"),
                        rs.getObject("expires_on", LocalDate.class),
                        rs.getString("status_code")))
                .list();
    }

    private static LocalDateTime utc(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    private static Long optLong(ResultSet rs, String col) throws SQLException {
        Object v = rs.getObject(col);
        return v == null ? null : ((Number) v).longValue();
    }
}
