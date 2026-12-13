package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.DongGioHangRequest;
import com.group6.freshfruit.dto.ThemVaoGioComboRequest;
import com.group6.freshfruit.service.GioHangService;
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

/** API giỏ hàng của khách đã đăng nhập (xem config/BaoMatConfig). */
@RestController
@RequestMapping("/api/gio-hang")
class GioHangController {

    private final GioHangService service;

    GioHangController(GioHangService service) {
        this.service = service;
    }

    @GetMapping
    Object items(Principal user) {
        return service.items(user.getName());
    }

    @PostMapping("/dong")
    Object add(@Valid @RequestBody DongGioHangRequest form, Principal user) {
        service.add(form, user.getName());
        return Map.of("ok", true);
    }

    /** Thêm combo đang mở bán vào giỏ; số lượng cộng dồn nếu combo đã có. */
    @PostMapping("/dong/combo")
    Object addCombo(@Valid @RequestBody ThemVaoGioComboRequest form, Principal user) {
        service.addCombo(form, user.getName());
        return Map.of("ok", true);
    }

    @PatchMapping("/dong/{id}")
    Object setQuantity(@PathVariable Long id, @Valid @RequestBody DongGioHangRequest form, Principal user) {
        service.setQuantity(id, form, user.getName());
        return Map.of("ok", true);
    }

    @DeleteMapping("/dong/{id}")
    Object remove(@PathVariable Long id, Principal user) {
        service.remove(id, user.getName());
        return Map.of("ok", true);
    }

    @DeleteMapping
    Object clear(Principal user) {
        service.clear(user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/chap-nhan-gia-moi")
    Object acceptNewPrices(Principal user) {
        service.acceptNewPrices(user.getName());
        return Map.of("ok", true);
    }
}
