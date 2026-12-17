package com.group6.freshfruit.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.dto.ConfirmRefundRequest;
import com.group6.freshfruit.repository.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;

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
}
