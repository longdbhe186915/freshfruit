package com.group6.freshfruit.controller.farm;

import com.group6.freshfruit.dto.farm.CropSeasonRequest;
import com.group6.freshfruit.service.farm.CropSeasonService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API mùa vụ. Gọi từ static/js/farm-owner và field-staff. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api/quan-tri/mua-vu")
class CropSeasonController {

    private final CropSeasonService service;

    CropSeasonController(CropSeasonService service) {
        this.service = service;
    }

    @GetMapping({"", "/tien-do"})
    Object list(@RequestParam(defaultValue = "1") int trang, @RequestParam(defaultValue = "10") int kichThuoc,
                @RequestParam(defaultValue = "") String tuKhoa) {
        return service.page(trang, kichThuoc, tuKhoa);
    }

    @GetMapping("/{id}/ho-so-canh-tac")
    Object detail(@PathVariable long id) {
        return Map.of("data", service.detail(id));
    }

    @PostMapping
    Object create(@Valid @RequestBody CropSeasonRequest form) {
        return Map.of("data", Map.of("id", service.create(form)));
    }

    @PostMapping("/tao-nhieu")
    Object createMany(@Valid @RequestBody CropSeasonRequest.NhieuNhaKinh form) {
        return Map.of("data", service.createMany(form.plans()));
    }

    @PutMapping("/{id}")
    Object update(@PathVariable long id, @Valid @RequestBody CropSeasonRequest form) {
        service.update(id, form);
        return Map.of("data", Map.of("id", id));
    }

    record DuyetNhieu(@jakarta.validation.constraints.NotEmpty java.util.List<@jakarta.validation.constraints.NotNull Long> ids) {}

    @PostMapping("/duyet-nhieu")
    Object approveMany(@Valid @RequestBody DuyetNhieu form, Principal user) {
        service.approveMany(form.ids(), user.getName());
        return Map.of("data", form.ids());
    }

    @PostMapping("/{id}/duyet")
    Object approve(@PathVariable long id, Principal user) {
        service.approve(id, user.getName());
        return Map.of("data", Map.of("id", id));
    }
}
