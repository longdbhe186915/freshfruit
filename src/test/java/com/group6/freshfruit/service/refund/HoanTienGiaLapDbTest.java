package com.group6.freshfruit.service.refund;

import com.group6.freshfruit.service.order.OrderFlowTest;
import static org.junit.jupiter.api.Assertions.*;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.refund.RefundRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.dto.complaint.TaoKhieuNaiRequest;
import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.refund.ApproveRefundRequest;
import com.group6.freshfruit.dto.refund.ConfirmRefundRequest;
import com.group6.freshfruit.service.complaint.KhieuNaiService;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.order.OrderService;
import com.group6.freshfruit.service.payment.CongVnpay;
import com.group6.freshfruit.service.payment.PaymentService;

@SpringBootTest(properties = "freshfruit.vnpay.hash-secret=" + OrderFlowTest.VNPAY_BI_MAT_TEST)
@Tag("db")
@Transactional
class HoanTienGiaLapDbTest {
    @Autowired JdbcClient db;
    @Autowired PaymentService payments;
    @Autowired OrderService orders;
    @Autowired DeliveryService shipping;
    @Autowired KhieuNaiService complaints;
    @Autowired RefundService refunds;
    @Autowired RefundRepository ledger;
    static final String CUSTOMER="khach@freshfruit.test", OWNER="shopowner@freshfruit.test", DRIVER="giaohang@freshfruit.test";
    static final BigDecimal TOTAL=new BigDecimal("160000.00");

    long n(String sql,Object...args){return db.sql(sql).params(args).query(Long.class).single();}
    void exec(String sql,Object...args){db.sql(sql).params(args).update();}
    long insert(String sql,Object...args){var key=new GeneratedKeyHolder();db.sql(sql).params(args).update(key);return key.getKey().longValue();}
    long pendingOrder(){
        String key=UUID.randomUUID().toString().replace("-","");
        long shop=n("SELECT id FROM shops ORDER BY id LIMIT 1"),customer=n("SELECT id FROM users WHERE email=?",CUSTOMER);
        long zone=n("SELECT id FROM delivery_zones WHERE shop_id=? ORDER BY id LIMIT 1",shop);
        long sku=n("SELECT id FROM product_variants ORDER BY id LIMIT 1");
        long order=insert("""
            INSERT INTO orders(shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,
                delivery_date,ship_fee_snapshot,status_code,payment_method_code,payment_status_code,payment_due_at,idempotency_key)
            VALUES(?,?,?,'Khách Test','0900000099','Địa chỉ Test',?,CURRENT_DATE,10000,'pending_payment','online','unpaid',
                TIMESTAMPADD(HOUR,1,UTC_TIMESTAMP(3)),?)
            """,shop,"TEST-FP-"+key.substring(0,12),customer,zone,key);
        insert("INSERT INTO order_items(order_id,variant_id,quantity,unit_price_snapshot,net_paid_snapshot) VALUES(?,?,3,50000,150000)",order,sku);
        return order;
    }
    /** VNPay báo "đã trả" cho giao dịch `ref`, ký bằng bí mật test (như OrderFlowTest). */
    Map<String,String> ipnDaTra(String ref){
        String soTien=CongVnpay.soTienGui(db.sql("SELECT amount FROM payment_transactions WHERE gateway_txn_ref=?").param(ref).query(BigDecimal.class).single());
        var bao=new TreeMap<String,String>(Map.of("vnp_TxnRef",CongVnpay.txnRef(ref),"vnp_Amount",soTien,"vnp_ResponseCode","00","vnp_TransactionStatus","00"));
        bao.put("vnp_SecureHash",CongVnpay.ky(bao,OrderFlowTest.VNPAY_BI_MAT_TEST));
        return bao;
    }
    String pay(long order){
        String ref=payments.taoLink(order,CUSTOMER).get("ma_giao_dich");
        assertEquals("00",payments.vnpayBaoKetQua(ipnDaTra(ref)).rspCode());
        assertEquals(1,n("SELECT COUNT(*) FROM payment_transactions WHERE order_id=? AND status_code='success' AND signature_valid=1",order));
        assertEquals(TOTAL,ledger.order(order).orElseThrow().get("da_thu"));
        return ref;
    }
    boolean eligible(long order){return refunds.eligible().stream().anyMatch(c->((Number)c.get("don_id")).longValue()==order);}

    @Test void simulatedPaymentThenCustomerCancelCanRefundExactlyOnce(){
        long order=pendingOrder();String ref=pay(order);
        assertEquals("02",payments.vnpayBaoKetQua(ipnDaTra(ref)).rspCode()); // báo lại: không xử lý lần hai
        assertEquals(TOTAL,ledger.order(order).orElseThrow().get("da_thu"));
        assertFalse(eligible(order));
        orders.cancel(order,"Đặt nhầm",CUSTOMER);
        assertTrue(eligible(order));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(order,null,TOTAL.add(BigDecimal.ONE),"Vượt tổng"),OWNER));
        long refund=refunds.approve(new ApproveRefundRequest(order,null,null,"Hoàn đơn hủy"),OWNER);
        assertEquals(TOTAL,ledger.find(refund).orElseThrow().get("amount"));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(order,null,null,"Trùng"),OWNER));
        refunds.complete(refund,new ConfirmRefundRequest("TEST-FP-FT","https://example.test/transfer.png"),OWNER);
        assertEquals("refunded_outside",ledger.order(order).orElseThrow().get("payment_status_code"));
        assertThrows(ApiException.class,()->refunds.complete(refund,new ConfirmRefundRequest("TEST-FP-FT2","https://example.test/transfer.png"),OWNER));
        assertEquals(1,n("SELECT COUNT(*) FROM order_refunds WHERE order_id=?",order));
    }

    @Test void simulatedPaidDeliveryAndRealComplaintCanRefundPartOfTheGoods(){
        long order=pendingOrder();pay(order);
        orders.approve(order,OWNER);
        // Fixture hoàn tất khâu kho; test này kiểm thanh toán -> giao hàng -> khiếu nại -> hoàn tiền.
        exec("UPDATE orders SET status_code='shipped_out' WHERE id=?",order);
        long shipment=insert("INSERT INTO shipments(order_id,tracking_no,status_code) VALUES(?,?,'created')",order,"TEST-FP-VD-"+order);
        long driver=n("SELECT id FROM users WHERE email=?",DRIVER);
        shipping.assign(shipment,driver);
        Instant at=Instant.parse(db.sql("SELECT DATE_FORMAT(assigned_at,'%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id=?").param(shipment).query(String.class).single());
        shipping.handOver(shipment,driver,at);shipping.start(shipment,DRIVER);
        shipping.finish(shipment,new CompleteDeliveryRequest("success",null,List.of("/images/hero-fruit-basket.webp"),null,null),DRIVER);
        long item=n("SELECT id FROM order_items WHERE order_id=?",order);
        long complaint=complaints.create(new TaoKhieuNaiRequest(order,"missing","Thiếu một hộp",List.of(new TaoKhieuNaiRequest.Dong(item,1)),List.of()),CUSTOMER);
        assertTrue(eligible(order));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(order,complaint,new BigDecimal("50001"),"Vượt phần hàng"),OWNER));
        long refund=refunds.approve(new ApproveRefundRequest(order,complaint,new BigDecimal("50000"),"Hoàn hộp thiếu"),OWNER);
        refunds.complete(refund,new ConfirmRefundRequest("TEST-FP-PART","https://example.test/transfer.png"),OWNER);
        assertEquals("paid",ledger.order(order).orElseThrow().get("payment_status_code"));
        assertEquals("resolved",db.sql("SELECT status_code FROM complaints WHERE id=?").param(complaint).query(String.class).single());
        assertEquals(TOTAL,ledger.order(order).orElseThrow().get("da_thu"));
    }

    @Test void unverifiedFailedExceptionalAndMalformedSourcesNeverCountAsCollected(){
        long order=pendingOrder();
        // Cờ paid riêng lẻ không chứng minh đã thu tiền.
        exec("UPDATE orders SET status_code='cancelled',payment_status_code='paid' WHERE id=?",order);
        String valid="{\"gia_lap\":true,\"ket_qua\":\"thanh_cong\"}";
        long txn=insert("INSERT INTO payment_transactions(order_id,gateway_code,gateway_txn_ref,amount,status_code,expires_at) VALUES(?,'vnpay',?,160000,'created',TIMESTAMPADD(HOUR,1,UTC_TIMESTAMP(3)))",order,"TEST-FP-SOURCE-"+order);
        record Source(String status,Integer signature,String payload,String exception,String gateway){}
        var bad=List.of(new Source("success",null,null,null,"vnpay"),
            new Source("success",null,"{\"gia_lap\":\"true\",\"ket_qua\":\"thanh_cong\"}",null,"vnpay"),
            new Source("success",null,"{\"gia_lap\":1,\"ket_qua\":\"thanh_cong\"}",null,"vnpay"),
            new Source("success",null,"{\"gia_lap\":true,\"ket_qua\":\"that_bai\"}",null,"vnpay"),
            new Source("success",0,valid,null,"vnpay"),new Source("failed",null,valid,null,"vnpay"),
            new Source("created",null,valid,null,"vnpay"),new Source("success",null,valid,"late_payment","vnpay"),
            new Source("success",null,valid,"paid_after_cancel","vnpay"),new Source("success",null,valid,null,"momo"),
            new Source("success",1,null,"late_payment","vnpay"));
        for(var source:bad){
            exec("UPDATE payment_transactions SET status_code=?,signature_valid=?,payload=CAST(? AS JSON),exception_code=?,gateway_code=? WHERE id=?",source.status,source.signature,source.payload,source.exception,source.gateway,txn);
            assertEquals(0,((BigDecimal)ledger.order(order).orElseThrow().get("da_thu")).signum(),source.toString());
            assertFalse(eligible(order));
            assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(order,null,null,"Không đủ chứng cứ thu"),OWNER));
        }
        assertEquals(0,n("SELECT COUNT(*) FROM order_refunds WHERE order_id=?",order));
    }

    @Test void simulatedProofStillRequiresPaidFlagAndEnoughCollectedMoney(){
        long order=pendingOrder();String ref=pay(order);orders.cancel(order,"Hủy",CUSTOMER);
        exec("UPDATE payment_transactions SET amount=159999 WHERE gateway_txn_ref=?",ref);
        assertFalse(eligible(order));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(order,null,null,"Thiếu tiền"),OWNER));
        exec("UPDATE payment_transactions SET amount=160000 WHERE gateway_txn_ref=?",ref);
        exec("UPDATE orders SET payment_status_code='unpaid' WHERE id=?",order);
        assertFalse(eligible(order));
        assertThrows(ApiException.class,()->refunds.approve(new ApproveRefundRequest(order,null,null,"Chưa trả"),OWNER));
        assertTrue(ledger.forOrder(order).isEmpty());
    }
}
