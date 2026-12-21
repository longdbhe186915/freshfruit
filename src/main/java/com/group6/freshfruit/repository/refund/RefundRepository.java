package com.group6.freshfruit.repository.refund;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
@Repository
public class RefundRepository {
    private final JdbcClient jdbc;
    RefundRepository(JdbcClient jdbc){this.jdbc=jdbc;}
    // Cổng mô phỏng ghi dấu server trong payload; không biến signature NULL/0 thành chữ ký hợp lệ.
    private static final String ORDER="""
        SELECT o.id AS order_id,o.order_no AS ma_don,o.user_id,o.status_code,o.payment_status_code,o.payment_method_code,
               t.total AS tong_tien,o.ship_fee_snapshot AS phi_ship,s.status_code AS van_don,
               CASE WHEN o.payment_method_code='cod' THEN
                 (SELECT COALESCE(SUM(a.cod_collected),0) FROM delivery_attempts a JOIN shipments sh ON sh.id=a.shipment_id WHERE sh.order_id=o.id AND a.result_code='success')
               ELSE (SELECT COALESCE(SUM(p.amount),0) FROM payment_transactions p
                 WHERE p.order_id=o.id AND p.status_code='success' AND p.exception_code IS NULL
                   AND (p.signature_valid=1 OR (p.signature_valid IS NULL AND p.gateway_code='vnpay'
                     AND JSON_EXTRACT(p.payload,'$.gia_lap')=CAST('true' AS JSON)
                     AND JSON_UNQUOTE(JSON_EXTRACT(p.payload,'$.ket_qua'))='thanh_cong'))) END AS da_thu
        FROM orders o JOIN v_order_totals t ON t.order_id=o.id LEFT JOIN shipments s ON s.order_id=o.id
        """;
    public Optional<Map<String,Object>> order(long id){return jdbc.sql(ORDER+" WHERE o.id=?").param(id).query().listOfRows().stream().findFirst();}
    public void lockOrder(long id){jdbc.sql("SELECT id FROM orders WHERE id=? FOR UPDATE").param(id).query(Long.class).optional().orElseThrow(()->com.group6.freshfruit.config.ApiException.notFound("Không có đơn."));}
    public List<Map<String,Object>> candidates(){return jdbc.sql(ORDER+" WHERE o.payment_status_code='paid' AND NOT EXISTS(SELECT 1 FROM order_refunds r WHERE r.order_id=o.id) ORDER BY o.id DESC").query().listOfRows();}
    public List<Map<String,Object>> complaints(long order){return jdbc.sql("""
        SELECT c.id,c.order_id,c.user_id,c.status_code,c.resolution_type_code,c.refund_amount,
               c.compensated_at,c.description,c.reason_code,
               NOT EXISTS (SELECT 1 FROM order_items oi WHERE oi.order_id=c.order_id
                 AND NOT EXISTS (SELECT 1 FROM complaint_items ci WHERE ci.complaint_id=c.id
                                 AND ci.order_item_id=oi.id AND ci.quantity=oi.quantity)) AS toan_bo_hang,
               (SELECT COALESCE(SUM(FLOOR(ci.quantity*oi.net_paid_snapshot*100/oi.quantity)/100),0)
                FROM complaint_items ci JOIN order_items oi ON oi.id=ci.order_item_id WHERE ci.complaint_id=c.id AND oi.order_id=c.order_id AND ci.quantity<=oi.quantity) AS muc_hoan
        FROM complaints c WHERE c.order_id=? ORDER BY c.id
        """).param(order).query().listOfRows();}
    public Optional<Map<String,Object>> lockComplaint(long id){return jdbc.sql("SELECT id FROM complaints WHERE id=? FOR UPDATE").param(id).query().listOfRows().stream().findFirst();}
    public boolean compensated(long order,Long except){return jdbc.sql("SELECT COUNT(*) FROM complaints WHERE order_id=? AND (compensated_at IS NOT NULL OR (status_code='compensating' AND (? IS NULL OR id<>?)))")
        .params(order,except,except).query(Long.class).single()>0;}
    public Optional<Map<String,Object>> forOrder(long id){return jdbc.sql("SELECT * FROM order_refunds WHERE order_id=?").param(id).query().listOfRows().stream().findFirst();}
    public Optional<Map<String,Object>> find(long id){return jdbc.sql("SELECT * FROM order_refunds WHERE id=?").param(id).query().listOfRows().stream().findFirst();}
    public long insert(long order,Long complaint,BigDecimal amount,String reason,long actor){var key=new GeneratedKeyHolder();jdbc.sql("INSERT INTO order_refunds(order_id,complaint_id,amount,reason,approved_by) VALUES (?,?,?,?,?)").params(order,complaint,amount,reason,actor).update(key);return key.getKey().longValue();}
    public int approveComplaint(long id,BigDecimal amount,String reason){return jdbc.sql("""
        UPDATE complaints SET status_code='compensating',resolution_type_code='refund',refund_amount=?,resolution_note=?
        WHERE id=? AND status_code IN ('submitted','reviewing','awaiting_customer','compensating') AND compensated_at IS NULL
          AND (resolution_type_code IS NULL OR resolution_type_code='refund')
        """).params(amount,reason,id).update();}
    public int resolveComplaint(long id,BigDecimal amount,String proof,long actor){return jdbc.sql("""
        UPDATE complaints SET status_code='resolved',compensated_at=NOW(3),resolved_at=NOW(3),resolved_by=?,compensation_proof_url=?
        WHERE id=? AND status_code='compensating' AND resolution_type_code='refund' AND refund_amount=? AND compensated_at IS NULL
        """).params(actor,proof,id,amount).update();}
    public int complete(long id,String ref,String proof,long actor){return jdbc.sql("UPDATE order_refunds SET status_code='completed',transfer_ref=?,proof_url=?,completed_by=?,completed_at=NOW(3) WHERE id=? AND status_code='approved'").params(ref,proof,actor,id).update();}
    public void complaintEvent(long id,long actor,String type,String note){jdbc.sql("INSERT INTO complaint_events(complaint_id,actor_id,event_type_code,note) VALUES(?,?,?,?)").params(id,actor,type,note).update();}
    public int markRefunded(long order){return jdbc.sql("UPDATE orders SET payment_status_code='refunded_outside' WHERE id=? AND payment_status_code='paid'").param(order).update();}
    public List<Map<String,Object>> list(){return jdbc.sql("""
        SELECT r.id,r.order_id,o.order_no AS ma_don,u.full_name AS khach,r.amount AS so_tien,r.reason AS ly_do,r.status_code AS trang_thai,
               DATE_FORMAT(r.approved_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS duyet_luc,
               DATE_FORMAT(r.completed_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS hoan_luc,r.transfer_ref AS ma_giao_dich,r.proof_url AS bang_chung
        FROM order_refunds r JOIN orders o ON o.id=r.order_id JOIN users u ON u.id=o.user_id ORDER BY r.id DESC
        """).query().listOfRows();}
}
