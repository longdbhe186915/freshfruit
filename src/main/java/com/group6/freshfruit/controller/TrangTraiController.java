package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.TrangTraiRequest.*;
import com.group6.freshfruit.repository.TrangTraiRepository.DanhSach;
import com.group6.freshfruit.service.TrangTraiService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API nhà kính, giống cây, quy trình. Gọi từ static/js/farm-owner. Quyền kiểm ở config/BaoMatConfig. */
@RestController
@RequestMapping("/api/quan-tri")
class TrangTraiController {

    private static final Map<String, DanhSach> LISTS = Map.of(
            "nha-kinh", DanhSach.NHA_KINH, "giong-cay", DanhSach.GIONG_CAY, "quy-trinh-canh-tac", DanhSach.QUY_TRINH);

    private final TrangTraiService service;

    TrangTraiController(TrangTraiService service) {
        this.service = service;
    }

    @GetMapping("/{list:nha-kinh|giong-cay|quy-trinh-canh-tac}")
    Object list(@PathVariable String list, @RequestParam(defaultValue = "1") int trang,
                @RequestParam(defaultValue = "10") int kichThuoc, @RequestParam(defaultValue = "") String tuKhoa) {
        return service.page(LISTS.get(list), trang, kichThuoc, tuKhoa);
    }

    @PostMapping("/nha-kinh")
    Object createGreenhouse(@Valid @RequestBody NhaKinh form) {
        return Map.of("data", Map.of("id", service.createGreenhouse(form)));
    }

    @PutMapping("/nha-kinh/{id}")
    Object updateGreenhouse(@PathVariable long id, @Valid @RequestBody NhaKinh form) {
        service.updateGreenhouse(id, form);
        return Map.of("data", Map.of("id", id));
    }

    @PatchMapping("/nha-kinh/{id}/trang-thai")
    Object greenhouseStatus(@PathVariable long id, @Valid @RequestBody TrangThaiNhaKinh form) {
        service.setGreenhouseStatus(id, form.status_code());
        return Map.of("data", Map.of("id", id));
    }

    @PostMapping("/giong-cay")
    Object createVariety(@Valid @RequestBody GiongCay form) {
        return Map.of("data", Map.of("id", service.createVariety(form)));
    }

    @PutMapping("/giong-cay/{id}")
    Object updateVariety(@PathVariable long id, @Valid @RequestBody GiongCay form) {
        service.updateVariety(id, form);
        return Map.of("data", Map.of("id", id));
    }

    @PatchMapping("/giong-cay/{id}/trang-thai")
    Object varietyStatus(@PathVariable long id, @Valid @RequestBody TrangThaiGiong form) {
        service.setVarietyActive(id, form.is_active());
        return Map.of("data", Map.of("id", id));
    }

    @GetMapping("/quy-trinh-canh-tac/{id}")
    Object procedure(@PathVariable long id) {
        return Map.of("data", service.procedure(id));
    }

    @PostMapping("/quy-trinh-canh-tac")
    Object createProcedure(@Valid @RequestBody QuyTrinh form) {
        return Map.of("data", Map.of("id", service.createProcedure(form)));
    }

    @DeleteMapping("/quy-trinh-canh-tac/{id}")
    Object deleteProcedure(@PathVariable long id) {
        service.deleteProcedure(id);
        return Map.of("data", Map.of("id", id));
    }

    @PutMapping("/quy-trinh-canh-tac/{id}")
    Object updateProcedure(@PathVariable long id, @Valid @RequestBody QuyTrinh form) {
        service.updateProcedure(id, form);
        return Map.of("data", Map.of("id", id));
    }
}
