package com.group6.freshfruit.controller.auth;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.service.cart.CartService;
import com.group6.freshfruit.service.auth.OtpService;
import com.group6.freshfruit.service.auth.AuthService;
import com.group6.freshfruit.util.GuestCartCookie;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Đăng nhập thành công của khách (SecurityConfig.dangNhapThanhCong): gộp giỏ tạm qua CartService thật, chỉ giả lập tầng DB.
 * Giỏ tạm 100 (cookie ff_guest), giỏ tài khoản 200 của user 5.
 */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthService.class, OtpService.class, CartService.class, LoginCartMergeTest.DongHo.class})
class LoginCartMergeTest {

    @TestConfiguration
    static class DongHo {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    private static final String TOKEN = "a".repeat(64);

    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;
    @MockitoBean UserRepository users;
    @MockitoBean JavaMailSender mail;
    @MockitoBean CartRepository cart;
    @MockitoBean ComboRepository combos;

    @BeforeEach
    void setUp() {
        khach(5, "0900000005", "k@b.vn");
        when(cart.guestCartId(eq(TOKEN), any())).thenReturn(Optional.of(100L));
        when(cart.countLines(100)).thenReturn(1);
        when(cart.lines(100)).thenReturn(List.of(dong(11, 2, "45000")));
        when(cart.cartId(5)).thenReturn(200L);
    }

    private void khach(long id, String phone, String email) {
        when(users.findByLogin(phone)).thenReturn(Optional.of(new UserRepository.Account(id, email, encoder.encode("matkhau123"), "active")));
        when(users.roleCodes(id)).thenReturn(List.of("customer"));
        when(users.userId(email)).thenReturn(Optional.of(id));
    }

    private static Map<String, Object> dong(long variantId, int soLuong, String gia) {
        var r = new HashMap<String, Object>();
        r.put("variant_id", variantId);
        r.put("combo_id", null);
        r.put("quantity", soLuong);
        r.put("unit_price_when_added", new BigDecimal(gia));
        return r;
    }

    private void gioTaiKhoanCoHang() {
        when(cart.userCartId(5)).thenReturn(Optional.of(200L));
        when(cart.countLines(200)).thenReturn(1);
        when(cart.lines(200)).thenReturn(List.of(dong(11, 1, "40000")));
    }

    private MockHttpServletRequestBuilder dangNhap(String phone, MockHttpSession session) {
        return post("/dang-nhap").with(csrf()).session(session).cookie(new Cookie(GuestCartCookie.TEN, TOKEN))
                .param("username", phone).param("password", "matkhau123");
    }

    /** Khách chưa đăng nhập mở một trang cần đăng nhập: Spring lưu yêu cầu vào phiên rồi đưa về "/?required". */
    private MockHttpSession dinhVao(String url) throws Exception {
        var session = new MockHttpSession();
        mvc.perform(get(url).session(session)).andExpect(redirectedUrl("/?required"));
        return session;
    }

    @Test
    void gioTaiKhoanTrongThiChuyenHetXoaCookieVeTrangChu() throws Exception {
        when(cart.userCartId(5)).thenReturn(Optional.empty());
        mvc.perform(dangNhap("0900000005", new MockHttpSession()))
                .andExpect(redirectedUrl("/"))
                .andExpect(header().string("Set-Cookie", containsString(GuestCartCookie.TEN + "=;")))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        verify(cart).upsert(200L, 11L, 2, new BigDecimal("45000"));
        verify(cart).deleteGuestCart(100L);
    }

    @Test
    void diTuThanhToanThiGopXoaCookieVeGioHang() throws Exception {
        gioTaiKhoanCoHang();
        mvc.perform(dangNhap("0900000005", dinhVao("/thanh-toan")))
                .andExpect(redirectedUrl("/gio-hang"))
                .andExpect(header().string("Set-Cookie", containsString(GuestCartCookie.TEN + "=;")));
        verify(cart).upsert(200L, 11L, 3, new BigDecimal("40000"));
        verify(cart).deleteGuestCart(100L);
    }

    @Test
    void haiGioCoHangKhongTuThanhToanThiGiuGioTamVeTrangDinhVao() throws Exception {
        gioTaiKhoanCoHang();
        mvc.perform(dangNhap("0900000005", dinhVao("/don-hang-cua-toi")))
                .andExpect(redirectedUrl("/don-hang-cua-toi"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(cart, never()).upsert(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyInt(), any());
        verify(cart, never()).deleteGuestCart(anyLong());
    }

    @Test
    void dangKyXacNhanOtpRoiDangNhapThiChuyenGioTamVeGioHang() throws Exception {
        var session = dinhVao("/thanh-toan");
        when(users.addRole(anyLong(), anyString())).thenReturn(1);
        mvc.perform(post("/dang-ky").with(csrf()).session(session).param("fullName", "Khách Mới").param("phone", "0912345678")
                        .param("email", "moi@b.vn").param("password", "matkhau123").param("confirmPassword", "matkhau123"))
                .andExpect(redirectedUrl("/xac-nhan-otp?sent"));
        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(message.capture());
        var code = message.getValue().getText().replaceAll("^\\D*(\\d{6}).*$", "$1");
        var stored = ArgumentCaptor.forClass(String.class);
        verify(users).insertOtp(anyLong(), stored.capture(), eq("otp_activate"));
        when(users.pendingId("moi@b.vn")).thenReturn(Optional.of(0L));
        when(users.liveOtp(0, "otp_activate")).thenReturn(Optional.of(new UserRepository.Otp(9, stored.getValue())));
        when(users.takeAttempt(9)).thenReturn(true);
        when(users.consumeOtp(9)).thenReturn(true);
        mvc.perform(post("/xac-nhan-otp").with(csrf()).session(session).param("code", code))
                .andExpect(redirectedUrl("/dang-nhap?registered"));

        khach(0, "0912345678", "moi@b.vn");
        when(cart.userCartId(0)).thenReturn(Optional.empty());
        when(cart.cartId(0)).thenReturn(300L);
        mvc.perform(dangNhap("0912345678", session)).andExpect(redirectedUrl("/gio-hang"));
        verify(cart).upsert(300L, 11L, 2, new BigDecimal("45000"));
    }
}
