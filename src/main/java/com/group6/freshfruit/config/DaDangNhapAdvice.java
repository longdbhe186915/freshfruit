package com.group6.freshfruit.config;

import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Cho mọi view biết người xem đã đăng nhập chưa, để header hiện "Đăng nhập" hoặc "Đăng xuất". */
@ControllerAdvice
class DaDangNhapAdvice {

    @ModelAttribute("signedIn")
    boolean signedIn(Principal principal) {
        return principal != null;
    }

    /** Hộp thông báo của đúng khu vực đang xem, để link trên menu không đưa nhân viên sang trang khách. */
    @ModelAttribute("notificationUrl")
    String notificationUrl(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (request.isUserInRole("FIELD_STAFF") && path.startsWith("/field-staff/")) return "/thong-bao";
        for (String area : new String[] {"/admin", "/shop-owner", "/staff", "/field-staff"}) {
            if (path.startsWith(area + "/")) return area + "/thong-bao";
        }
        return "/thong-bao";
    }
}
