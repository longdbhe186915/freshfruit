package com.group6.freshfruit.service.refund;
import static org.junit.jupiter.api.Assertions.*;
import com.group6.freshfruit.config.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.inventory.ReceiveReturnRequest;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.dto.refund.ApproveRefundRequest;
import com.group6.freshfruit.dto.refund.ConfirmRefundRequest;
import com.group6.freshfruit.repository.refund.RefundRepository;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.inventory.ReturnToStockService;

@SpringBootTest @Tag("db") @Transactional
class RefundFlowTest {
    @Autowired JdbcClient db;@Autowired RefundService refunds;@Autowired ReturnToStockService returns;
    @Autowired DeliveryService shipping;@Autowired RefundRepository ledger;
    @Autowired org.springframework.transaction.PlatformTransactionManager txManager;
    static final String OWNER="shopowner@freshfruit.test",STAFF="staff@freshfruit.test",DRIVER="giaohang@freshfruit.test";
    long n(String sql,Object...a){return db.sql(sql).params(a).query(Long.class).single();}
    long insert(String sql,Object...a){var k=new GeneratedKeyHolder();db.sql(sql).params(a).update(k);return k.getKey().longValue();}
    void exec(String sql,Object...a){db.sql(sql).params(a).update();}
    record Fixture(long order,long shipment,long lot,long sku,long driver){}
    Fixture fixture(boolean online){
        String key=UUID.randomUUID().toString().replace("-","");
        long shop=n("SELECT id FROM shops ORDER BY id LIMIT 1"),customer=n("SELECT id FROM users WHERE email='khach@freshfruit.test'"),actor=n("SELECT id FROM users WHERE email=?",OWNER),driver=n("SELECT id FROM users WHERE email=?",DRIVER),zone=n("SELECT id FROM delivery_zones WHERE shop_id=? ORDER BY id LIMIT 1",shop);
        var stock=db.sql("SELECT s.lot_id,s.variant_id FROM v_stock_by_lot_variant s JOIN lots l ON l.id=s.lot_id WHERE s.available>=5 AND l.status_code='passed' AND l.expires_on>CURRENT_DATE ORDER BY s.lot_id,s.variant_id LIMIT 1").query().singleRow();
        long lot=((Number)stock.get("lot_id")).longValue(),sku=((Number)stock.get("variant_id")).longValue();
        long order=insert("""
            INSERT INTO orders(shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,delivery_date,ship_fee_snapshot,status_code,payment_method_code,payment_status_code,idempotency_key)
            VALUES(?,?,?,'Khách Test','0900000099','Test',?,CURRENT_DATE,10000,'shipped_out',?,'unpaid',?)
            """,shop,"TEST-REF-"+key.substring(0,12),customer,zone,online?"online":"cod",key);
        insert("INSERT INTO order_items(order_id,variant_id,quantity,unit_price_snapshot,net_paid_snapshot) VALUES(?,?,3,50000,150000)",order,sku);
        long reserve=insert("INSERT INTO stock_documents(shop_id,doc_no,doc_type_code,order_id,created_by) VALUES(?,?,'reserve',?,?)",shop,"TEST-RES-"+key.substring(0,12),order,actor);
        exec("INSERT INTO stock_document_lines(document_id,lot_id,variant_id,quantity_delta,kg_delta,unit_cost_snapshot) VALUES(?,?,?,3,0,10000)",reserve,lot,sku);
        long doc=insert("INSERT INTO stock_documents(shop_id,doc_no,doc_type_code,order_id,created_by) VALUES(?,?,'issue',?,?)",shop,"TEST-ISS-"+key.substring(0,12),order,actor);
        exec("INSERT INTO stock_document_lines(document_id,lot_id,variant_id,quantity_delta,kg_delta,unit_cost_snapshot) VALUES(?,?,?,-3,0,10000)",doc,lot,sku);
        long shipment=insert("INSERT INTO shipments(order_id,tracking_no,status_code) VALUES(?,?,'created')",order,"TEST-VD-"+key.substring(0,12));
        shipping.assign(shipment,driver);
        var at=Instant.parse(db.sql("SELECT DATE_FORMAT(assigned_at,'%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id=?").param(shipment).query(String.class).single());
        shipping.handOver(shipment,driver,at);shipping.start(shipment,DRIVER);
        if(online){exec("UPDATE orders SET payment_status_code='paid' WHERE id=?",order);insert("INSERT INTO payment_transactions(order_id,gateway_code,gateway_txn_ref,amount,status_code,signature_valid,expires_at) VALUES(?,'vnpay',?,160000,'success',1,DATE_ADD(NOW(),INTERVAL 1 DAY))",order,"TEST-PAY-"+key);}
        return new Fixture(order,shipment,lot,sku,driver);
    }
    void failAndReturn(Fixture f){shipping.finish(f.shipment,new CompleteDeliveryRequest("failed","refused",null,"Không nhận",null),DRIVER);shipping.requestReturn(f.shipment,new ReturnToStockRequest("Mang về kho",1L),STAFF);}
    ReceiveReturnRequest receipt(Fixture f,int actual,int good){return new ReceiveReturnRequest(List.of(new ReceiveReturnRequest.Dong(f.lot,f.sku,actual,good)),"Kiểm nhận thực tế");}
    @Test void fullRefundOnlyAfterReceiptWithMoneyProofAndNoDuplicate(){
        var f=fixture(true);failAndReturn(f);
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(f.order,null,null,"Hoàn đơn"),OWNER));
        long before=n("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id=? AND variant_id=?",f.lot,f.sku);
        returns.receive(f.shipment,receipt(f,2,1),STAFF);
        assertEquals(before+1,n("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id=? AND variant_id=?",f.lot,f.sku));
        assertEquals("returned",db.sql("SELECT status_code FROM shipments WHERE id=?").param(f.shipment).query(String.class).single());
        assertThrows(ApiException.class,()->returns.receive(f.shipment,receipt(f,2,1),STAFF));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(f.order,null,new BigDecimal("160001"),"Hoàn"),OWNER));
        long refund=refunds.approve(new ApproveRefundRequest(f.order,null,null,"Không giao được"),OWNER);
        assertEquals(new BigDecimal("160000.00"),ledger.find(refund).orElseThrow().get("amount"));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(f.order,null,null,"Trùng"),OWNER));
        assertThrows(ApiException.class,()->refunds.complete(refund,new ConfirmRefundRequest("FT1","javascript:bad"),OWNER));
        assertEquals("approved",ledger.find(refund).orElseThrow().get("status_code"));
        refunds.complete(refund,new ConfirmRefundRequest("FT1","https://example.test/proof.png"),OWNER);
        assertEquals("refunded_outside",db.sql("SELECT payment_status_code FROM orders WHERE id=?").param(f.order).query(String.class).single());
        assertThrows(ApiException.class,()->refunds.complete(refund,new ConfirmRefundRequest("FT2","https://example.test/proof.png"),OWNER));
        assertEquals(refund,((Number)refunds.forCustomer(f.order,"khach@freshfruit.test").get("id")).longValue());
        assertThrows(ApiException.class,()->refunds.forCustomer(f.order,DRIVER));
    }
    @Test void unpaidCodAllDamagedDoesNotIncreaseStockOrAllowRefund(){
        var f=fixture(false);failAndReturn(f);long before=n("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id=? AND variant_id=?",f.lot,f.sku);
        returns.receive(f.shipment,receipt(f,3,0),STAFF);
        assertEquals(before,n("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id=? AND variant_id=?",f.lot,f.sku));
        assertEquals(0,n("SELECT COUNT(*) FROM stock_documents WHERE order_id=? AND doc_type_code='return_in'",f.order));
        assertEquals(1,n("SELECT COUNT(*) FROM shipment_returns WHERE shipment_id=?",f.shipment));
        assertEquals(0,n("SELECT COUNT(*) FROM loyalty_transactions WHERE order_id=? AND txn_type_code='adjust'",f.order));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(f.order,null,null,"COD chưa thu"),OWNER));
    }
    @Test void codComplaintRefundIsCappedByNetPaidQuantityAndResolvedWithProof(){
        var f=fixture(false);shipping.finish(f.shipment,new CompleteDeliveryRequest("success",null,List.of("/uploads/proof.webp"),null,new BigDecimal("160000")),DRIVER);
        exec("INSERT INTO loyalty_transactions(user_id,order_id,txn_type_code,points) SELECT user_id,?,'earn',15 FROM orders WHERE id=?",f.order,f.order);
        long customer=n("SELECT user_id FROM orders WHERE id=?",f.order);
        long complaint=insert("INSERT INTO complaints(order_id,user_id,reason_code,description,status_code,photos) VALUES(?,?,'other','Hỏng một hộp','submitted','[\"https://example.test/item.jpg\"]')",f.order,customer);
        exec("INSERT INTO complaint_items(complaint_id,order_item_id,quantity) SELECT ?,id,1 FROM order_items WHERE order_id=?",complaint,f.order);
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(f.order,complaint,new BigDecimal("50001"),"Vượt"),OWNER));
        long refund=refunds.approve(new ApproveRefundRequest(f.order,complaint,new BigDecimal("50000"),"Hỏng một hộp"),OWNER);
        refunds.complete(refund,new ConfirmRefundRequest("FT-CLAIM","https://example.test/transfer.jpg"),OWNER);
        assertEquals("resolved",db.sql("SELECT status_code FROM complaints WHERE id=?").param(complaint).query(String.class).single());
        assertEquals(-15,n("SELECT SUM(points) FROM loyalty_transactions WHERE order_id=? AND txn_type_code='adjust'",f.order));
        assertEquals(1,n("SELECT COUNT(*) FROM loyalty_transactions WHERE order_id=? AND txn_type_code='adjust'",f.order));
        assertEquals("paid",db.sql("SELECT payment_status_code FROM orders WHERE id=?").param(f.order).query(String.class).single());
        assertEquals(new BigDecimal("160000.00"),db.sql("SELECT cod_collected FROM delivery_attempts WHERE shipment_id=? AND result_code='success'").param(f.shipment).query(BigDecimal.class).single());
    }
    @Test void returnValidationDoesNotWriteForWrongQuantitiesOrLockedLot(){
        var f=fixture(false);failAndReturn(f);
        assertThrows(ApiException.class,()->returns.receive(f.shipment,receipt(f,4,1),STAFF));
        assertThrows(ApiException.class,()->returns.receive(f.shipment,receipt(f,1,2),STAFF));
        exec("UPDATE lots SET status_code='locked' WHERE id=?",f.lot);
        assertThrows(ApiException.class,()->returns.receive(f.shipment,receipt(f,3,1),STAFF));
        assertEquals(0,n("SELECT COUNT(*) FROM shipment_returns WHERE shipment_id=?",f.shipment));
        assertEquals(0,n("SELECT COUNT(*) FROM stock_documents WHERE order_id=? AND doc_type_code='return_in'",f.order));
    }
    @Test void paidFlagWithoutVerifiedPaymentCannotBeRefunded(){
        var f=fixture(true);failAndReturn(f);returns.receive(f.shipment,receipt(f,3,0),STAFF);
        exec("UPDATE payment_transactions SET signature_valid=0 WHERE order_id=?",f.order);
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(f.order,null,null,"Chưa đối soát"),OWNER));
        assertTrue(ledger.forOrder(f.order).isEmpty());
    }
    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void inventoryAndReceiptRollbackWhenOrderTransitionFails(){
        var orderId=new java.util.concurrent.atomic.AtomicLong();var shipmentId=new java.util.concurrent.atomic.AtomicLong();
        assertThrows(org.springframework.transaction.UnexpectedRollbackException.class,()->new org.springframework.transaction.support.TransactionTemplate(txManager).executeWithoutResult(tx->{
            var f=fixture(false);orderId.set(f.order);shipmentId.set(f.shipment);failAndReturn(f);
            exec("UPDATE orders SET status_code='completed' WHERE id=?",f.order);
            assertThrows(ApiException.class,()->returns.receive(f.shipment,receipt(f,3,3),STAFF));
            assertTrue(tx.isRollbackOnly());
        }));
        assertEquals(0,n("SELECT COUNT(*) FROM shipment_returns WHERE shipment_id=?",shipmentId.get()));
        assertEquals(0,n("SELECT COUNT(*) FROM stock_documents WHERE order_id=?",orderId.get()));
    }
}
