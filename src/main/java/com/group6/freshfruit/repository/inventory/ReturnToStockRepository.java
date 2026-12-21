package com.group6.freshfruit.repository.inventory;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
@Repository
public class ReturnToStockRepository {
    private final JdbcClient jdbc;
    ReturnToStockRepository(JdbcClient jdbc){this.jdbc=jdbc;}
    public Optional<Long> orderId(long id){return jdbc.sql("SELECT order_id FROM shipments WHERE id=?").param(id).query(Long.class).optional();}
    public Map<String,Object> lockShipment(long id){return jdbc.sql("SELECT id,order_id,status_code,delivery_staff_id FROM shipments WHERE id=? FOR UPDATE").param(id).query().singleRow();}
    public void lockOrder(long id){jdbc.sql("SELECT id FROM orders WHERE id=? FOR UPDATE").param(id).query(Long.class).single();}
    public List<Map<String,Object>> lines(long orderId){return jdbc.sql("""
        SELECT l.lot_id AS lo_id,l.variant_id AS sku_id,v.sku,lt.lot_code AS ma_lo,p.name AS ten,
               SUM(-l.quantity_delta) AS da_xuat,
               ROUND(SUM(-l.quantity_delta*(%s))/SUM(-l.quantity_delta),2) AS gia_von,
               lt.status_code AS trang_thai_lo,DATE_FORMAT(lt.expires_on,'%%Y-%%m-%%d') AS han_dung
        FROM stock_documents d JOIN stock_document_lines l ON l.document_id=d.id
        JOIN lots lt ON lt.id=l.lot_id JOIN product_variants v ON v.id=l.variant_id JOIN products p ON p.id=v.product_id
        JOIN weight_units u ON u.id=v.weight_unit_id
        WHERE d.order_id=? AND d.doc_type_code='issue' AND l.quantity_delta<0
        GROUP BY l.lot_id,l.variant_id,v.sku,lt.lot_code,p.name,lt.status_code,lt.expires_on ORDER BY l.lot_id,l.variant_id
        """.formatted(StockCostReconciliation.COST_SQL)).param(orderId).query().listOfRows();}
    public Map<String,Object> lockLot(long id){return jdbc.sql("SELECT status_code,DATE_FORMAT(expires_on,'%Y-%m-%d') AS han_dung FROM lots WHERE id=? FOR UPDATE").param(id).query().singleRow();}
    public boolean hasReturn(long orderId){return jdbc.sql("SELECT COUNT(*) FROM stock_documents WHERE order_id=? AND doc_type_code='return_in'").param(orderId).query(Long.class).single()>0;}
    public void save(long id,long actor,String note,String details,Long doc){jdbc.sql("INSERT INTO shipment_returns (shipment_id,received_by,note,line_details,stock_document_id) VALUES (?,?,?,CAST(? AS JSON),?)").params(id,actor,note,details,doc).update();}
    public Optional<Map<String,Object>> receipt(long id){return jdbc.sql("SELECT r.*,u.full_name AS nguoi_nhan FROM shipment_returns r JOIN users u ON u.id=r.received_by WHERE r.shipment_id=?").param(id).query().listOfRows().stream().findFirst();}
    public int complete(long id){return jdbc.sql("UPDATE shipments SET status_code='returned',returned_at=NOW(3) WHERE id=? AND status_code='returning' AND returned_at IS NULL AND handed_over_at IS NOT NULL").param(id).update();}
}
