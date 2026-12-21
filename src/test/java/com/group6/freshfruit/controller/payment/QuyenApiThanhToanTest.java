package com.group6.freshfruit.controller.payment;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.payment.PaymentService;
import com.group6.freshfruit.service.payment.PaymentService.KetQuaVnpay;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.group6.freshfruit.controller.order.OrderPageController;

/**
 * VNPay gọi IPN và đưa khách về trang trả về mà không cần đăng nhập (chỉ tin chữ ký, kiểm trong PaymentService);
 * các API thanh toán khác vẫn cần đăng nhập và CSRF.
 */
@WebMvcTest({PaymentController.class, OrderPageController.class})
@Import(SecurityConfig.class)
class QuyenApiThanhToanTest {

    @Autowired MockMvc mvc;
    @MockitoBean PaymentService service;

    @Test
    void vnpayGoiIpnKhongCanDangNhap() throws Exception {
        Mockito.when(service.vnpayBaoKetQua(ArgumentMatchers.<Map<String, String>>any()))
                .thenReturn(new KetQuaVnpay("00", "Confirm Success", "TT-261213-ABC123"));
        mvc.perform(get("/api/thanh-toan/vnpay-ipn").param("vnp_TxnRef", "TT261213ABC123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));
    }

    @Test
    void ipnLoiBatNgoTra99() throws Exception {
        Mockito.when(service.vnpayBaoKetQua(ArgumentMatchers.<Map<String, String>>any())).thenThrow(new IllegalStateException());
        mvc.perform(get("/api/thanh-toan/vnpay-ipn")).andExpect(status().isOk()).andExpect(jsonPath("$.RspCode").value("99"));
    }

    @Test
    void trangTraVeChuyenSangKetQuaHoacDonHang() throws Exception {
        Mockito.when(service.vnpayBaoKetQua(ArgumentMatchers.<Map<String, String>>any()))
                .thenReturn(new KetQuaVnpay("00", "Confirm Success", "TT-261213-ABC123"));
        mvc.perform(get("/thanh-toan/vnpay-tra-ve")).andExpect(redirectedUrl("/thanh-toan/ket-qua?ma=TT-261213-ABC123"));
        Mockito.when(service.vnpayBaoKetQua(ArgumentMatchers.<Map<String, String>>any()))
                .thenReturn(new KetQuaVnpay("97", "Invalid Checksum", null));
        mvc.perform(get("/thanh-toan/vnpay-tra-ve")).andExpect(redirectedUrl("/don-hang-cua-toi"));
    }

    @Test
    void layUrlVnpayCanDangNhap() throws Exception {
        mvc.perform(post("/api/thanh-toan/vnpay/TT-1").with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(get("/thanh-toan/vnpay").param("ma", "TT-1")).andExpect(status().is3xxRedirection());
        Mockito.verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "khach@x.vn", roles = "CUSTOMER")
    void khachLayUrlVnpayCanCsrf() throws Exception {
        mvc.perform(post("/api/thanh-toan/vnpay/TT-1")).andExpect(status().isForbidden());
        Mockito.when(service.urlVnpay(ArgumentMatchers.eq("TT-1"), ArgumentMatchers.eq("khach@x.vn"), ArgumentMatchers.anyString()))
                .thenReturn(Map.of("url", "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?x=1"));
        mvc.perform(post("/api/thanh-toan/vnpay/TT-1").with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?x=1"));
    }
}
