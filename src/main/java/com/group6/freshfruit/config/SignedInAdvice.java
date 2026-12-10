package com.group6.freshfruit.config;

import java.security.Principal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Cho mọi view biết người xem đã đăng nhập chưa, để header hiện "Đăng nhập" hoặc "Đăng xuất". */
@ControllerAdvice
class SignedInAdvice {

    @ModelAttribute("signedIn")
    boolean signedIn(Principal principal) {
        return principal != null;
    }
}
