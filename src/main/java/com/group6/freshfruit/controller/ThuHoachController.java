package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.ThuHoachRequest.*;
import com.group6.freshfruit.service.ThuHoachService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API đề xuất, thu hoạch, bàn giao, truy xuất của trang trại. GET /lo (kho) vẫn thuộc LoController. */
@RestController
@RequestMapping("/api/quan-tri")
class ThuHoachController {

    private final ThuHoachService service;

    ThuHoachController(ThuHoachService service) {
        this.service = service;
    }

    @GetMapping("/de-xuat-thu-hoach")
    Object proposals(@RequestParam(defaultValue = "1") int trang, @RequestParam(defaultValue = "10") int kichThuoc,
                     @RequestParam(defaultValue = "") String tuKhoa) {
        return service.proposals(trang, kichThuoc, tuKhoa);
    }

    @PostMapping("/mua-vu/{id}/de-xuat-thu-hoach")
    Object propose(@PathVariable long id, @Valid @RequestBody DeXuat form, Principal user) {
        return Map.of("data", Map.of("id", service.propose(id, form, user.getName())));
    }

    @PostMapping("/de-xuat-thu-hoach/{id}/xac-nhan")
    Object decide(@PathVariable long id, @Valid @RequestBody QuyetDinh form, Principal user) {
        service.decide(id, form, user.getName());
        return Map.of("data", Map.of("id", id));
    }

    @GetMapping("/mua-vu/{id}/san-pham")
    Object products(@PathVariable long id) {
        return Map.of("data", service.productsOf(id));
    }

    @PostMapping("/mua-vu/{id}/thu-hoach")
    Object harvest(@PathVariable long id, @Valid @RequestBody ThuHoach form, Principal user) {
        return Map.of("data", Map.of("lot_id", service.harvest(id, form, user.getName())));
    }

    @GetMapping("/lo-thu-hoach")
    Object lots(@RequestParam(defaultValue = "1") int trang, @RequestParam(defaultValue = "10") int kichThuoc,
                @RequestParam(defaultValue = "") String tuKhoa) {
        return service.lots(trang, kichThuoc, tuKhoa);
    }

    @GetMapping("/lo-thu-hoach/{id}")
    Object lot(@PathVariable long id) {
        return Map.of("data", service.lot(id));
    }

    @PostMapping("/lo/{id}/ban-giao")
    Object handOver(@PathVariable long id, @Valid @RequestBody BanGiao form, Principal user) {
        return Map.of("data", Map.of("id", service.handOver(id, form, user.getName())));
    }

    @PostMapping("/ban-giao/{id}/nhan-kho")
    Object receive(@PathVariable long id, @Valid @RequestBody NhanKho form, Principal user) {
        service.receive(id, form.received_kg(), user.getName(), form.rejection_reason());
        return Map.of("data", Map.of("id", id));
    }

    @GetMapping("/lo/{id}/anh-truy-xuat")
    Object photos(@PathVariable long id) {
        return Map.of("data", service.photos(id));
    }

    @PutMapping("/lo/{id}/anh-truy-xuat")
    Object selectPhotos(@PathVariable long id, @Valid @RequestBody AnhTruyXuat form) {
        service.selectPhotos(id, form.photos());
        return Map.of("data", Map.of("id", id));
    }

    @PostMapping("/lo/{id}/qr")
    Object createQr(@PathVariable long id) {
        service.createQr(id);
        return Map.of("data", Map.of("id", id));
    }

    @PatchMapping("/lo/{id}/qr")
    Object publicTrace(@PathVariable long id, @Valid @RequestBody TruyXuat form) {
        service.publicTrace(id, form.is_public_trace());
        return Map.of("data", Map.of("id", id));
    }
}
