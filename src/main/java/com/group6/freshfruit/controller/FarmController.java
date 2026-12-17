package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.FarmRequest.*;
import com.group6.freshfruit.repository.FarmRepository.DanhSach;
import com.group6.freshfruit.service.FarmService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API nhà kính, giống cây, quy trình. Gọi từ static/js/farm-owner. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api/quan-tri")
class FarmController {

    private static final Map<String, DanhSach> LISTS = Map.of(
            "nha-kinh", DanhSach.NHA_KINH, "giong-cay", DanhSach.GIONG_CAY, "quy-trinh-canh-tac", DanhSach.QUY_TRINH);

    private final FarmService service;

    FarmController(FarmService service) {
        this.service = service;
    }

    @GetMapping("/{list:nha-kinh|giong-cay|quy-trinh-canh-tac}")
    Object list(@PathVariable String list, @RequestParam(defaultValue = "1") int trang,
                @RequestParam(defaultValue = "10") int kichThuoc, @RequestParam(defaultValue = "") String tuKhoa) {
        return service.page(LISTS.get(list), trang, kichThuoc, tuKhoa);
    }

    @GetMapping("/giong-cay/loai-cay")
    Object types(@RequestParam(defaultValue="1") int trang, @RequestParam(defaultValue="20") int kichThuoc,
                 @RequestParam(defaultValue="") String tuKhoa) {
        return service.page(DanhSach.LOAI_CAY, trang, kichThuoc, tuKhoa);
    }

    @PutMapping("/giong-cay/loai-cay/{id}")
    Object editType(@PathVariable long id, @Valid @RequestBody PlantType type) {
        service.updatePlantType(id, type);
        return Map.of("data", Map.of("id", id));
    }

    @PatchMapping("/giong-cay/loai-cay/{id}/trang-thai")
    Object typeStatus(@PathVariable long id, @Valid @RequestBody TrangThaiGiong form) {
        service.setPlantTypeActive(id, form.is_active());
        return Map.of("data", Map.of("id", id));
    }

    @DeleteMapping("/giong-cay/loai-cay/{id}")
    Object deleteType(@PathVariable long id) {
        service.deletePlantType(id);
        return Map.of("data", Map.of("id", id));
    }

    @DeleteMapping("/giong-cay/{id}")
    Object deleteVariety(@PathVariable long id) {
        service.deleteVariety(id);
        return Map.of("data", Map.of("id", id));
    }

    @PostMapping("/giong-cay/loai-cay")
    Object addType(@Valid @RequestBody PlantType type) {
        return Map.of("data", Map.of("id", service.createPlantType(type)));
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
