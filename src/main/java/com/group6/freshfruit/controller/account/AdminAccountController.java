package com.group6.freshfruit.controller.account;

import com.group6.freshfruit.dto.account.ChangeRoleRequest;
import com.group6.freshfruit.dto.account.ChangeStatusRequest;
import com.group6.freshfruit.dto.account.CreateAccountRequest;
import com.group6.freshfruit.dto.account.CreateShopAccountRequest;
import com.group6.freshfruit.service.account.AdminAccountService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API quản trị tài khoản, gọi từ static/js/admin/tai-khoan.js và admin/khach-hang.js.
 * Quyền `ROLE_ADMIN` khai báo ở config/SecurityConfig; CSRF do Spring Security giữ.
 */
@RestController
@RequestMapping("/api/quan-tri")
class AdminAccountController {

    private final AdminAccountService service;

    AdminAccountController(AdminAccountService service) {
        this.service = service;
    }

    @GetMapping("/nguoi-dung")
    Object list(@RequestParam(value = "tuKhoa", required = false) String tuKhoa,
                @RequestParam(value = "vaiTro", required = false) String vaiTro,
                @RequestParam(value = "trangThai", required = false) String trangThai,
                @RequestParam(value = "trang", defaultValue = "1") int trang,
                @RequestParam(value = "kichThuoc", defaultValue = "10") int kichThuoc) {
        var result = service.list(tuKhoa, vaiTro, trangThai, trang, kichThuoc);
        return Map.of(
                "data", result.dong(),
                "meta", Map.of("trang", result.trang(), "kichThuoc", result.kichThuoc(), "tong", result.tong()));
    }

    @GetMapping("/nguoi-dung/{id}")
    Object detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PostMapping("/nguoi-dung")
    @ResponseStatus(HttpStatus.CREATED)
    Object create(@Valid @RequestBody CreateAccountRequest form) {
        return service.create(form);
    }

    @PatchMapping("/nguoi-dung/{id}/trang-thai")
    Object changeStatus(@PathVariable long id, @Valid @RequestBody ChangeStatusRequest form, Principal actor) {
        service.changeStatus(id, form.trangThai(), actor.getName());
        return Map.of("ok", true);
    }

    @PatchMapping("/nguoi-dung/{id}/quyen")
    Object changeRole(@PathVariable long id, @Valid @RequestBody ChangeRoleRequest form, Principal actor) {
        service.changeRole(id, form.vaiTro(), actor.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/tai-khoan-shop")
    @ResponseStatus(HttpStatus.CREATED)
    Object createShopOwner(@Valid @RequestBody CreateShopAccountRequest form) {
        return service.createShopOwner(form);
    }

    @PostMapping("/nguoi-dung/{id}/gui-loi-moi")
    Object resend(@PathVariable long id, Principal actor) {
        return service.resendInvitation(id, actor.getName());
    }

    /** Danh sách vai trò gán được, cho ô chọn ở giao diện. */
    @GetMapping("/vai-tro")
    Object roles() {
        return service.assignableRoles();
    }
}
