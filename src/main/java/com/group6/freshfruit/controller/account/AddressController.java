package com.group6.freshfruit.controller.account;

import com.group6.freshfruit.dto.account.AddressRequest;
import com.group6.freshfruit.service.account.AddressService;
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

/** API địa chỉ của khách và tuỳ chọn giao hàng. Chỉ khách đã đăng nhập (xem config/SecurityConfig). */
@RestController
@RequestMapping("/api/ho-so")
class AddressController {

    private final AddressService service;

    AddressController(AddressService service) {
        this.service = service;
    }

    @GetMapping("/dia-chi")
    Object list(Principal user) {
        return service.list(user.getName());
    }

    @GetMapping("/tuy-chon-giao-hang")
    Object options() {
        return service.deliveryOptions();
    }

    @GetMapping("/danh-muc-dia-chi")
    Object addressCatalog() {
        return service.profileDeliveryOptions();
    }

    @PostMapping("/dia-chi")
    Object create(@Valid @RequestBody AddressRequest form, Principal user) {
        return Map.of("id", service.create(form, user.getName()));
    }

    @PatchMapping("/dia-chi/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody AddressRequest form, Principal user) {
        service.update(id, form, user.getName());
        return Map.of("ok", true);
    }

    @DeleteMapping("/dia-chi/{id}")
    Object delete(@PathVariable Long id, Principal user) {
        service.delete(id, user.getName());
        return Map.of("ok", true);
    }

    @PatchMapping("/dia-chi/{id}/mac-dinh")
    Object makeDefault(@PathVariable Long id, Principal user) {
        service.makeDefault(id, user.getName());
        return Map.of("ok", true);
    }
}
