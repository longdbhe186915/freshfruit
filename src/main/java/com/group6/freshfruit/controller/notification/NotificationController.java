package com.group6.freshfruit.controller.notification;

import com.group6.freshfruit.service.notification.NotificationService;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API hộp thông báo dùng chung cho mọi actor đã đăng nhập. JS: static/js/shared/thong-bao.js. */
@RestController
@RequestMapping("/api/thong-bao")
class NotificationController {

    private final NotificationService service;

    NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    Object list(Principal user) {
        return service.list(user.getName());
    }

    @GetMapping("/so-chua-doc")
    Object unreadCount(Principal user) {
        return Map.of("so_chua_doc", service.unreadCount(user.getName()));
    }

    @GetMapping("/{id}")
    Object detail(@PathVariable long id, Principal user) {
        return service.detail(id, user.getName());
    }

    @PatchMapping("/{id}/da-doc")
    Object markRead(@PathVariable long id, Principal user) {
        service.markRead(id, user.getName());
        return Map.of("ok", true);
    }

    @PatchMapping("/doc-tat-ca")
    Object markAllRead(Principal user) {
        service.markAllRead(user.getName());
        return Map.of("ok", true);
    }
}
