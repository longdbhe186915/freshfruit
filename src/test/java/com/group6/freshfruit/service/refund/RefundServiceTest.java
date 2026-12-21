package com.group6.freshfruit.service.refund;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.dto.refund.ConfirmRefundRequest;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import com.group6.freshfruit.dto.refund.ApproveRefundRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.refund.RefundRepository;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.reward.RewardPointService;

class RefundServiceTest {
    @Test void notificationFailureRollsBackRefundAndPaymentWrites(){
        var repo=mock(RefundRepository.class);var users=mock(UserRepository.class);var notice=mock(NotificationService.class);var points=mock(RewardPointService.class);
        var total=new BigDecimal("100.00");
        when(repo.find(1)).thenReturn(Optional.of(Map.of("order_id",1L,"amount",total,"status_code","approved")));
        when(repo.order(1)).thenReturn(Optional.of(Map.of("user_id",5L,"tong_tien",total,"da_thu",total,"payment_status_code","paid","ma_don","DH1")));
        when(users.userId("owner@test")).thenReturn(Optional.of(7L));
        when(repo.complete(1,"FT1","https://example.test/proof",7)).thenReturn(1);when(repo.markRefunded(1)).thenReturn(1);
        doThrow(new IllegalStateException("notification failed")).when(notice).gui(anyLong(),anyString(),anyString(),anyString(),anyString());
        var tx=mock(PlatformTransactionManager.class);when(tx.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        var proxy=new ProxyFactory(new RefundService(repo,users,notice,points));proxy.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));
        var service=(RefundService)proxy.getProxy();
        assertThrows(IllegalStateException.class,()->service.complete(1,new ConfirmRefundRequest("FT1","https://example.test/proof"),"owner@test"));
        verify(repo).complete(1,"FT1","https://example.test/proof",7);verify(repo).markRefunded(1);verify(points).thuHoiDiemKhiHoanTat(1);verify(tx).rollback(any(TransactionStatus.class));verify(tx,never()).commit(any());
    }
    @Test void proofRejectsUnsafeProtocolsMissingUploadsAndCredentialUrls(){
        assertTrue(RefundService.validProof("https://example.test/proof"));
        for(String proof:List.of("javascript:alert(1)","http://example.test/proof","https://user:pass@example.test/proof","https://","/uploads/00000000-0000-0000-0000-000000000000.png",""))assertFalse(RefundService.validProof(proof));
    }

    record Case(RefundRepository repo,RefundService service,Map<String,Object> order,Map<String,Object> complaint){}
    Case complaintCase(boolean full,String reason,String goods){
        var repo=mock(RefundRepository.class);var users=mock(UserRepository.class);
        var o=new HashMap<String,Object>(Map.of("order_id",1L,"user_id",5L,"ma_don","DH1","status_code","completed","payment_status_code","paid","tong_tien",new BigDecimal("175000.00"),"da_thu",new BigDecimal("175000.00"),"phi_ship",new BigDecimal("25000.00")));
        var c=new HashMap<String,Object>(Map.of("id",2L,"user_id",5L,"status_code","reviewing","muc_hoan",new BigDecimal(goods),"reason_code",reason,"toan_bo_hang",full));
        when(repo.order(1)).thenReturn(Optional.of(o));when(repo.candidates()).thenReturn(List.of(o));when(repo.complaints(1)).thenReturn(List.of(c));
        when(repo.lockComplaint(2)).thenReturn(Optional.of(Map.of("id",2L)));when(users.userId("owner@test")).thenReturn(Optional.of(7L));
        when(repo.approveComplaint(anyLong(),any(),anyString())).thenReturn(1);
        return new Case(repo,new RefundService(repo,users,mock(NotificationService.class),mock(RewardPointService.class)),o,c);
    }
    @Test void fullDamagedOrderIncludesShipButComplaintStoresOnlyGoods(){
        var f=complaintCase(true,"damaged","150000.00");
        var candidate=f.service.eligible().getFirst();
        assertEquals(new BigDecimal("175000.00"),candidate.get("muc_hoan"));
        assertEquals(new BigDecimal("25000.00"),candidate.get("phi_ship_hoan"));
        f.service.approve(new com.group6.freshfruit.dto.refund.ApproveRefundRequest(1L,2L,new BigDecimal("175000.00"),"Full refund"),"owner@test");
        verify(f.repo).approveComplaint(2L,new BigDecimal("150000.00"),"Full refund");
        verify(f.repo).insert(1L,2L,new BigDecimal("175000.00"),"Full refund",7L);
    }
    @Test void partialComplaintAndOtherReasonCannotRefundShipping(){
        for(var f:List.of(complaintCase(false,"damaged","75000.00"),complaintCase(true,"other","150000.00"))){
            assertEquals(f.complaint.get("muc_hoan"),f.service.eligible().getFirst().get("muc_hoan"));
            assertThrows(com.group6.freshfruit.config.ApiException.class,()->f.service.approve(new com.group6.freshfruit.dto.refund.ApproveRefundRequest(1L,2L,new BigDecimal("175000.00"),"Invalid"),"owner@test"));
            verify(f.repo,never()).insert(anyLong(),any(),any(),anyString(),anyLong());
        }
    }
    @Test void partialPayoutCannotIncludeSomeShippingAndOverpaymentIsBlocked(){
        var f=complaintCase(true,"wrong_item","150000.00");
        for(String amount:List.of("160000.00","175000.01"))assertThrows(com.group6.freshfruit.config.ApiException.class,()->f.service.approve(new com.group6.freshfruit.dto.refund.ApproveRefundRequest(1L,2L,new BigDecimal(amount),"Invalid"),"owner@test"));
        f.service.approve(new com.group6.freshfruit.dto.refund.ApproveRefundRequest(1L,2L,new BigDecimal("100000.00"),"Partial"),"owner@test");
        verify(f.repo).approveComplaint(2L,new BigDecimal("100000.00"),"Partial");
    }
    @Test void completingFullRefundRecordsGoodsAndMarksPaymentRefunded(){
        var f=complaintCase(true,"damaged","150000.00");
        when(f.repo.find(8L)).thenReturn(Optional.of(Map.of("order_id",1L,"complaint_id",2L,"amount",new BigDecimal("175000.00"),"status_code","approved")));
        when(f.repo.resolveComplaint(eq(2L),eq(new BigDecimal("150000.00")),anyString(),eq(7L))).thenReturn(1);
        when(f.repo.complete(eq(8L),anyString(),anyString(),eq(7L))).thenReturn(1);when(f.repo.markRefunded(1L)).thenReturn(1);
        f.service.complete(8L,new ConfirmRefundRequest("FT1","https://example.test/proof"),"owner@test");
        verify(f.repo).resolveComplaint(2L,new BigDecimal("150000.00"),"https://example.test/proof",7L);verify(f.repo).markRefunded(1L);
    }
    @Test void existingRefundBlocksAnotherShippingRefund(){
        var f=complaintCase(true,"damaged","150000.00");when(f.repo.forOrder(1L)).thenReturn(Optional.of(Map.of("id",8L)));
        assertThrows(com.group6.freshfruit.config.ApiException.class,()->f.service.approve(new com.group6.freshfruit.dto.refund.ApproveRefundRequest(1L,2L,new BigDecimal("175000.00"),"Again"),"owner@test"));
        verify(f.repo,never()).insert(anyLong(),any(),any(),anyString(),anyLong());
    }
}
