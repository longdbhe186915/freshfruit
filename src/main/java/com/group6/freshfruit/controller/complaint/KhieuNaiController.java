package com.group6.freshfruit.controller.complaint;

import com.group6.freshfruit.service.complaint.KhieuNaiService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.group6.freshfruit.dto.complaint.BoSungKhieuNaiRequest;
import com.group6.freshfruit.dto.complaint.TaoKhieuNaiRequest;

@RestController
class KhieuNaiController {
    private final KhieuNaiService service;
    KhieuNaiController(KhieuNaiService service) { this.service = service; }

    @GetMapping("/api/khieu-nai")
    Object mine(Principal user) { return service.mine(user.getName()); }
    @GetMapping("/api/khieu-nai/du-dieu-kien")
    Object eligible(Principal user) { return service.eligible(user.getName()); }
    @GetMapping("/api/khieu-nai/{id}")
    Object detail(@PathVariable long id, Principal user) { return service.customerDetail(id,user.getName()); }
    @PostMapping("/api/khieu-nai")
    Object create(@Valid @RequestBody TaoKhieuNaiRequest form, Principal user) {
        return Map.of("id",service.create(form,user.getName()));
    }
    @PostMapping("/api/khieu-nai/anh")
    Object upload(@RequestParam("file") MultipartFile file, Principal user) {
        return Map.of("url",service.upload(file,user.getName()));
    }
    @PostMapping("/api/khieu-nai/{id}/bo-sung")
    Object supplement(@PathVariable long id, @Valid @RequestBody BoSungKhieuNaiRequest form, Principal user) {
        service.supplement(id,form,user.getName()); return Map.of("ok",true);
    }
    @PostMapping("/api/khieu-nai/{id}/rut")
    Object withdraw(@PathVariable long id, Principal user) {
        service.withdraw(id,user.getName()); return Map.of("ok",true);
    }
    @GetMapping("/api/quan-tri/khieu-nai")
    Object all() { return service.all(); }
    @GetMapping("/api/quan-tri/khieu-nai/{id}")
    Object shopDetail(@PathVariable long id) { return service.shopDetail(id); }
    @PostMapping("/api/quan-tri/khieu-nai/{id}/tiep-nhan")
    Object accept(@PathVariable long id, Principal user) {
        service.process(id,"tiep-nhan",null,user.getName()); return Map.of("ok",true);
    }
    @PostMapping("/api/quan-tri/khieu-nai/{id}/yeu-cau-bo-sung")
    Object request(@PathVariable long id, @Valid @RequestBody BoSungKhieuNaiRequest form, Principal user) {
        service.process(id,"yeu-cau-bo-sung",form.mo_ta(),user.getName()); return Map.of("ok",true);
    }
    @PostMapping("/api/quan-tri/khieu-nai/{id}/tu-choi")
    Object reject(@PathVariable long id, @Valid @RequestBody BoSungKhieuNaiRequest form, Principal user) {
        service.process(id,"tu-choi",form.mo_ta(),user.getName()); return Map.of("ok",true);
    }
}
