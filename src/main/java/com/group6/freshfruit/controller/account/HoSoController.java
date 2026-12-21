package com.group6.freshfruit.controller.account;

import com.group6.freshfruit.dto.auth.DoiMatKhauRequest;
import com.group6.freshfruit.dto.account.HoSoRequest;
import com.group6.freshfruit.service.account.HoSoService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** API hồ sơ người đang đăng nhập. JS: static/js/customer/ho-so.js. */
@RestController
class HoSoController {

    private final HoSoService service;

    HoSoController(HoSoService service) {
        this.service = service;
    }

    @GetMapping("/api/ho-so")
    Object get(Principal user) {
        return service.get(user.getName());
    }

    @PatchMapping("/api/ho-so")
    Object update(@Valid @RequestBody HoSoRequest form, Principal user) {
        service.update(user.getName(), form);
        return Map.of("ok", true);
    }

    @PostMapping("/api/mat-khau/doi")
    Object changePassword(@Valid @RequestBody DoiMatKhauRequest form, Principal user) {
        service.changePassword(user.getName(), form);
        return Map.of("ok", true);
    }
}
