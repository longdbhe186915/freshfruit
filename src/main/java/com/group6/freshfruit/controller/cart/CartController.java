package com.group6.freshfruit.controller.cart;

import com.group6.freshfruit.dto.cart.CartItemRequest;
import com.group6.freshfruit.dto.cart.AddComboToCartRequest;
import com.group6.freshfruit.service.cart.CartService;
import com.group6.freshfruit.util.GuestCartCookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API giỏ hàng. Chưa đăng nhập: dùng giỏ tạm theo cookie ff_guest (util/GuestCartCookie); đã đăng nhập: giỏ tài khoản.
 * Quyền ở config/SecurityConfig: mọi API giỏ mở cho khách, riêng /gop cần đăng nhập.
 */
@RestController
@RequestMapping("/api/gio-hang")
class CartController {

    private final CartService service;

    CartController(CartService service) {
        this.service = service;
    }

    /** `{dong, can_hoi_gop, so_dong_gio_tam}`. */
    @GetMapping
    Object items(Principal user, HttpServletRequest req) {
        return service.trangThai(email(user), token(req));
    }

    @PostMapping("/dong")
    Object add(@Valid @RequestBody CartItemRequest form, Principal user, HttpServletRequest req, HttpServletResponse res) {
        service.add(form, email(user), tokenDeThem(user, req, res));
        return Map.of("ok", true);
    }

    /** Thêm combo đang mở bán vào giỏ; số lượng cộng dồn nếu combo đã có. */
    @PostMapping("/dong/combo")
    Object addCombo(@Valid @RequestBody AddComboToCartRequest form, Principal user, HttpServletRequest req, HttpServletResponse res) {
        service.addCombo(form, email(user), tokenDeThem(user, req, res));
        return Map.of("ok", true);
    }

    @PatchMapping("/dong/{id}")
    Object setQuantity(@PathVariable Long id, @Valid @RequestBody CartItemRequest form, Principal user, HttpServletRequest req) {
        service.setQuantity(id, form, email(user), token(req));
        return Map.of("ok", true);
    }

    @DeleteMapping("/dong/{id}")
    Object remove(@PathVariable Long id, Principal user, HttpServletRequest req) {
        service.remove(id, email(user), token(req));
        return Map.of("ok", true);
    }

    @DeleteMapping
    Object clear(Principal user, HttpServletRequest req) {
        service.clear(email(user), token(req));
        return Map.of("ok", true);
    }

    @PostMapping("/chap-nhan-gia-moi")
    Object acceptNewPrices(Principal user, HttpServletRequest req) {
        service.acceptNewPrices(email(user), token(req));
        return Map.of("ok", true);
    }

    /** Đã đăng nhập trả lời câu hỏi gộp `{lua_chon: "gop" | "bo"}`; xong thì xóa cookie giỏ tạm. */
    @PostMapping("/gop")
    Object gop(@RequestBody Map<String, String> body, Principal user, HttpServletRequest req, HttpServletResponse res) {
        service.chonGop(body.get("lua_chon"), user.getName(), token(req));
        GuestCartCookie.xoa(res);
        return Map.of("ok", true);
    }

    private static String email(Principal user) {
        return user == null ? null : user.getName();
    }

    private static String token(HttpServletRequest req) {
        return GuestCartCookie.doc(req).orElse(null);
    }

    /** Khách chưa đăng nhập thêm hàng lần đầu: sinh mã và đặt cookie. Mỗi lần thêm đều gia hạn cookie 7 ngày. */
    private static String tokenDeThem(Principal user, HttpServletRequest req, HttpServletResponse res) {
        if (user != null) return null;
        String ma = GuestCartCookie.doc(req).orElseGet(GuestCartCookie::taoMa);
        GuestCartCookie.dat(res, ma);
        return ma;
    }
}
