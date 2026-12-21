package com.group6.freshfruit.controller.farm;

import com.group6.freshfruit.dto.farm.FarmLogRequest;
import com.group6.freshfruit.service.farm.FarmLogService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API nhật ký, tình trạng, sự cố. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api/quan-tri")
class FarmLogController {

    private final FarmLogService service;

    FarmLogController(FarmLogService service) {
        this.service = service;
    }

    @GetMapping("/mua-vu/{id}/{kind:nhat-ky|tinh-trang}")
    Object records(@PathVariable long id, @PathVariable String kind, @RequestParam(defaultValue = "1") int trang,
                   @RequestParam(defaultValue = "10") int kichThuoc) {
        return service.page(id, "nhat-ky".equals(kind) ? "log" : "condition", trang, kichThuoc, "");
    }

    @PostMapping("/mua-vu/{id}/giai-doan/{stageId}")
    Object transition(@PathVariable long id, @PathVariable long stageId, @Valid @RequestBody FarmLogRequest.Transition form) {
        service.transition(id, stageId, form);
        return Map.of("data", Map.of("id", stageId));
    }

    @PostMapping("/mua-vu/{id}/nhat-ky")
    Object diary(@PathVariable long id, @Valid @RequestBody FarmLogRequest form, Principal user) {
        return Map.of("data", Map.of("id", service.diary(id, form, user.getName())));
    }

    @PostMapping("/mua-vu/nhat-ky-nhieu")
    Object batch(@Valid @RequestBody FarmLogRequest.Nhieu form, Principal user) {
        service.batch(form.entries(), user.getName());
        return Map.of("data", form.entries().size());
    }

    @PostMapping("/mua-vu/{id}/mat-mua/{incidentId}")
    Object loss(@PathVariable long incidentId, @PathVariable long id, @Valid @RequestBody FarmLogRequest form, Principal user) {
        service.loss(id, incidentId, form, user.getName());
        return Map.of("data", id);
    }

    @PostMapping("/mua-vu/{id}/ket-thuc")
    Object close(@PathVariable long id, @Valid @RequestBody FarmLogRequest form, Principal user) {
        service.close(id, form, user.getName());
        return Map.of("data", id);
    }

    @PostMapping("/mua-vu/{id}/tinh-trang")
    Object condition(@PathVariable long id, @Valid @RequestBody FarmLogRequest form, Principal user) {
        return Map.of("data", Map.of("id", service.condition(id, form, user.getName())));
    }

    @PostMapping("/mua-vu/{id}/su-co")
    Object report(@PathVariable long id, @Valid @RequestBody FarmLogRequest form, Principal user) {
        return Map.of("data", Map.of("id", service.report(id, form, user.getName())));
    }

    @GetMapping("/su-co")
    Object incidents(@RequestParam(defaultValue = "1") int trang, @RequestParam(defaultValue = "10") int kichThuoc,
                     @RequestParam(defaultValue = "") String tuKhoa) {
        return service.page(null, "incident", trang, kichThuoc, tuKhoa);
    }

    @GetMapping("/su-co/{id}")
    Object incident(@PathVariable long id) {
        return Map.of("data", service.incident(id));
    }

    @PatchMapping("/su-co/{id}/xu-ly")
    Object handle(@PathVariable long id, @Valid @RequestBody FarmLogRequest form, Principal user) {
        service.handle(id, form, user.getName());
        return Map.of("data", Map.of("id", id));
    }

    @PostMapping("/su-co/{id}/phan-hoi")
    Object comment(@PathVariable long id, @Valid @RequestBody FarmLogRequest form, Principal user) {
        service.comment(id, form, user.getName());
        return Map.of("data", Map.of("id", id));
    }
}
