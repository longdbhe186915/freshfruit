package com.group6.freshfruit.controller.promotion;

import com.group6.freshfruit.dto.complaint.GrantCompensationVoucherRequest;
import com.group6.freshfruit.dto.promotion.UpdateVoucherRequest;
import com.group6.freshfruit.dto.promotion.CreateVoucherRequest;
import com.group6.freshfruit.service.promotion.ShopVoucherService;
import jakarta.validation.Valid;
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
 * API voucher phía chủ shop, gọi từ static/js/shop-owner/voucher.js.
 * Quyền: `/api/quan-tri/**` chỉ `ROLE_SHOP_OWNER` (xem config/SecurityConfig), CSRF do Spring Security giữ.
 */
@RestController
@RequestMapping("/api/quan-tri/voucher")
class ShopVoucherController {

    private final ShopVoucherService service;

    ShopVoucherController(ShopVoucherService service) {
        this.service = service;
    }

    /** Danh sách voucher của shop, lọc theo `trangThai` (scheduled/active/paused/ended) và `tuKhoa` (mã hoặc tên). */
    @GetMapping
    Object list(@RequestParam(required = false) String trangThai, @RequestParam(required = false) String tuKhoa) {
        return service.list(trangThai, tuKhoa);
    }

    @GetMapping("/{id}")
    Object detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Object create(@Valid @RequestBody CreateVoucherRequest form) {
        return Map.of("id", service.create(form));
    }

    /** Sửa thông tin; trường bỏ trống giữ nguyên. */
    @PatchMapping("/{id}")
    Object update(@PathVariable long id, @Valid @RequestBody UpdateVoucherRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }

    /** Đổi trạng thái: `{"trang_thai": "active" | "paused" | "ended"}`. */
    @PatchMapping("/{id}/trang-thai")
    Object changeStatus(@PathVariable long id, @RequestBody Map<String, String> body) {
        service.doiTrangThai(id, body.get("trang_thai"));
        return Map.of("ok", true);
    }

    /** Số lượt đã lưu, đã dùng, còn lại và tổng tiền đã giảm của voucher. */
    @GetMapping("/{id}/thong-ke")
    Object stats(@PathVariable long id) {
        return service.thongKe(id);
    }

    /** Tạo voucher riêng (số lượng 1) và cấp ngay vào kho voucher của khách. */
    @PostMapping("/boi-thuong")
    @ResponseStatus(HttpStatus.CREATED)
    Object compensate(@Valid @RequestBody GrantCompensationVoucherRequest form) {
        return Map.of("id", service.capBoiThuong(form));
    }

    /** Khách đang hoạt động để chọn người nhận voucher bồi thường. */
    @GetMapping("/khach")
    Object customers(@RequestParam(required = false) String tuKhoa) {
        return service.khach(tuKhoa);
    }
}
