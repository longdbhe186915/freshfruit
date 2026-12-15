package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.DatHangRequest;
import com.group6.freshfruit.dto.LyDoRequest;
import com.group6.freshfruit.dto.TinhTamRequest;
import com.group6.freshfruit.service.DonHangService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API đơn hàng của khách (/api/don-hang) và duyệt đơn của shop (/api/quan-tri/don-hang). Quyền ở config/BaoMatConfig. */
@RestController
@RequestMapping
class DonHangController {

    private final DonHangService service;

    DonHangController(DonHangService service) {
        this.service = service;
    }

    /**
     * Tính tạm: giỏ + địa chỉ + voucher + điểm, không ghi gì.
     * JS thanh toán gọi mỗi lần khách đổi địa chỉ, mã giảm giá hay số điểm.
     */
    @PostMapping("/api/dat-hang/tinh-tam")
    Object tinhTam(@RequestBody TinhTamRequest form, Principal user) {
        return service.tinhTam(form, user.getName());
    }

    /** Ngày giao chọn được cho địa chỉ: [{ngay, chon_duoc, ly_do?}]. JS thanh toán gọi khi mở trang và khi đổi địa chỉ. */
    @GetMapping("/api/dat-hang/ngay-giao")
    Object ngayGiao(@RequestParam("dia_chi_id") Long diaChiId, Principal user) {
        return service.ngayGiao(diaChiId, user.getName());
    }

    @PostMapping("/api/don-hang")
    Object place(@Valid @RequestBody DatHangRequest form, Principal user) {
        return Map.of("id", service.place(form, user.getName()));
    }

    /** `gomDonGuest=true` thì thêm đơn giao tới SĐT của khách dù thuộc người khác, cờ `don_guest`. */
    @GetMapping("/api/don-hang")
    Object mine(@RequestParam(value = "gomDonGuest", defaultValue = "false") boolean gomDonGuest, Principal user) {
        return service.lichSuMua(user.getName(), gomDonGuest);
    }

    @GetMapping("/api/don-hang/{id}")
    Object get(@PathVariable Long id, Principal user) {
        return service.detailForCustomer(id, user.getName());
    }

    @PostMapping("/api/don-hang/{id}/huy")
    Object cancel(@PathVariable Long id, @RequestBody(required = false) LyDoRequest form, Principal user) {
        service.cancel(id, form == null ? null : form.ly_do(), user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/don-hang/{id}/xac-nhan-da-nhan")
    Object confirmReceived(@PathVariable Long id, Principal user) {
        service.confirmReceived(id, user.getName());
        return Map.of("ok", true);
    }

    @GetMapping("/api/quan-tri/don-hang")
    Object listForShop(@RequestParam(value = "trangThai", required = false) String status) {
        return service.listForShop(status);
    }

    @GetMapping("/api/quan-tri/don-hang/{id}")
    Object detail(@PathVariable Long id) {
        return service.detail(id);
    }

    @PostMapping("/api/quan-tri/don-hang/{id}/duyet")
    Object approve(@PathVariable Long id, Principal user) {
        service.approve(id, user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/quan-tri/don-hang/{id}/tu-choi")
    Object reject(@PathVariable Long id, @RequestBody LyDoRequest form, Principal user) {
        service.reject(id, form.ly_do(), user.getName());
        return Map.of("ok", true);
    }
}
