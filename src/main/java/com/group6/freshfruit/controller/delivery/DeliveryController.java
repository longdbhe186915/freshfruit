package com.group6.freshfruit.controller.delivery;

import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.delivery.HandoverRequest;
import com.group6.freshfruit.dto.delivery.RescheduleDeliveryRequest;
import com.group6.freshfruit.dto.delivery.AssignRequest;
import com.group6.freshfruit.dto.inventory.StockOutRequest;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.inventory.StockOutService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API xuất kho và giao hàng. Nhân viên kho dùng /api/quan-tri/*, nhân viên giao hàng dùng /api/giao-hang/*; quyền ở config/SecurityConfig. */
@RestController
public class DeliveryController {

    private final StockOutService export;
    private final DeliveryService delivery;

    DeliveryController(StockOutService export, DeliveryService delivery) {
        this.export = export;
        this.delivery = delivery;
    }

    // ----- Nhân viên kho -----

    @GetMapping("/api/quan-tri/hang-doi-xuat")
    Object queue() {
        return export.queue();
    }

    @GetMapping("/api/quan-tri/don-hang/{id}/phieu-nhat")
    Object pickList(@PathVariable Long id) {
        return export.pickList(id);
    }

    @PostMapping("/api/quan-tri/don-hang/{id}/xuat-kho")
    Object export(@PathVariable Long id, @Valid @RequestBody StockOutRequest form, Principal user) {
        return Map.of("van_don_id", export.export(id, form, user.getName()));
    }

    @GetMapping("/api/quan-tri/van-don")
    Object shipments(@RequestParam(value = "trangThai", required = false) String status) {
        return delivery.all(status);
    }

    @GetMapping("/api/quan-tri/nhan-vien-giao-hang")
    Object deliveryStaff() {
        return delivery.deliveryStaff();
    }

    @PostMapping("/api/quan-tri/van-don/{id}/phan-cong")
    Object assign(@PathVariable Long id, @Valid @RequestBody AssignRequest form) {
        delivery.assign(id, form.nhan_vien_id());
        return Map.of("ok", true);
    }

    @PostMapping("/api/quan-tri/van-don/{id}/ban-giao")
    Object handOver(@PathVariable Long id, @Valid @RequestBody HandoverRequest form) {
        delivery.handOver(id, form.nhan_vien_id(), form.phan_cong_luc());
        return Map.of("ok", true);
    }

    @PostMapping("/api/quan-tri/van-don/{id}/giao-lai")
    Object reschedule(@PathVariable Long id, @Valid @RequestBody RescheduleDeliveryRequest form, Principal user) {
        delivery.reschedule(id, form, user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/quan-tri/van-don/{id}/hoan-kho")
    Object requestReturn(@PathVariable Long id, @Valid @RequestBody ReturnToStockRequest form, Principal user) {
        delivery.requestReturn(id, form, user.getName());
        return Map.of("ok", true);
    }

    // ----- Nhân viên giao hàng -----

    @GetMapping("/api/quan-tri/van-don/{id}")
    Object detailForShop(@PathVariable Long id) {
        return delivery.detailForShop(id);
    }

    @GetMapping("/api/giao-hang/{id}")
    Object detailForStaff(@PathVariable Long id, Principal user) {
        return delivery.detailForStaff(id, user.getName());
    }

    @GetMapping("/api/giao-hang")
    Object mine(@RequestParam(defaultValue = "false") boolean gomLichSu, Principal user) {
        return gomLichSu ? delivery.mine(user.getName(), true) : delivery.mine(user.getName());
    }

    @PostMapping("/api/giao-hang/{id}/bat-dau")
    Object start(@PathVariable Long id, Principal user) {
        delivery.start(id, user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/giao-hang/{id}/hoan-tat")
    Object finish(@PathVariable Long id, @Valid @RequestBody CompleteDeliveryRequest form, Principal user) {
        delivery.finish(id, form, user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/giao-hang/anh")
    Object proof(@RequestParam("file") MultipartFile file) {
        return Map.of("url", delivery.saveProof(file));
    }
}
