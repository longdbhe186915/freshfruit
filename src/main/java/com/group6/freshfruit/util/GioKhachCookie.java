package com.group6.freshfruit.util;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

/**
 * Cookie `ff_guest` giữ mã giỏ tạm của khách chưa đăng nhập (`carts.guest_token`, char(64)). HttpOnly, 7 ngày.
 * LUỒNG: GioHangController đọc/đặt; sau đăng nhập, nơi gọi GioHangService.sauDangNhap() xóa cookie khi
 * kết quả là CHUYEN_HET hoặc GOP_VA_THANH_TOAN (giữ lại khi HOI để trang giỏ hỏi lại).
 */
public final class GioKhachCookie {

    public static final String TEN = "ff_guest";
    public static final Duration HAN = Duration.ofDays(7);
    private static final SecureRandom RANDOM = new SecureRandom();

    private GioKhachCookie() {}

    /** Mã giỏ tạm trong cookie; bỏ qua giá trị không đúng 64 ký tự hex để không truy vấn DB với rác. */
    public static Optional<String> doc(HttpServletRequest request) {
        if (request.getCookies() == null) return Optional.empty();
        for (Cookie c : request.getCookies()) {
            if (TEN.equals(c.getName()) && c.getValue() != null && c.getValue().matches("[0-9a-f]{64}")) {
                return Optional.of(c.getValue());
            }
        }
        return Optional.empty();
    }

    /** 32 byte ngẫu nhiên an toàn → 64 ký tự hex. */
    public static String taoMa() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    public static void dat(HttpServletResponse response, String ma) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(ma, HAN).toString());
    }

    public static void xoa(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
    }

    private static ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(TEN, value).httpOnly(true).path("/").sameSite("Lax").maxAge(maxAge).build();
    }
}
