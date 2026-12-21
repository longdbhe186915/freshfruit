package com.group6.freshfruit.controller.catalog;

import com.group6.freshfruit.dto.inventory.CostCeilingRequest;
import com.group6.freshfruit.dto.catalog.PriceRequest;
import com.group6.freshfruit.dto.promotion.PromotionRequest;
import com.group6.freshfruit.dto.catalog.SellingStatusRequest;
import com.group6.freshfruit.dto.catalog.ProductVariantRequest;
import com.group6.freshfruit.service.catalog.ProductVariantService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API biến thể và giá, gọi từ static/js/shop-owner/bien-the.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api")
public class ProductVariantController {

    private final ProductVariantService service;

    ProductVariantController(ProductVariantService service) {
        this.service = service;
    }

    @GetMapping("/quan-tri/don-vi-can")
    Object units() {
        return service.units();
    }

    @GetMapping("/quan-tri/bien-the")
    Object list(@RequestParam(value = "san_pham_id", required = false) Long productId, HttpServletRequest request) {
        return service.list(productId, request.isUserInRole("SHOP_OWNER"), request.getUserPrincipal().getName());
    }

    @PostMapping("/quan-tri/bien-the")
    Object create(@Valid @RequestBody ProductVariantRequest form, Principal user) {
        return Map.of("id", service.create(form.san_pham_id(), form.so_luong(), form.don_vi(), form.gia(), user.getName()));
    }

    @PutMapping("/quan-tri/bien-the/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody ProductVariantRequest form, Principal user) {
        service.update(id, form.so_luong(), form.don_vi(), form.gia(), user.getName());
        return Map.of("ok", true);
    }

    @PatchMapping("/quan-tri/bien-the/{id}/trang-thai")
    Object setSelling(@PathVariable Long id, @Valid @RequestBody SellingStatusRequest form) {
        service.setSelling(id, form.dang_ban());
        return Map.of("ok", true);
    }

    @PutMapping("/quan-tri/bien-the/{id}/gia-von-toi-da")
    Object setCostCeiling(@PathVariable Long id, @Valid @RequestBody CostCeilingRequest form) {
        service.setCostCeiling(id, form.gia_von_toi_da());
        return Map.of("ok", true);
    }

    @PutMapping("/quan-tri/bien-the/{id}/khuyen-mai")
    Object setPromotion(@PathVariable Long id, @Valid @RequestBody PromotionRequest form, Principal user) {
        service.setPromotion(id, form, user.getName());
        return Map.of("ok", true);
    }

    @DeleteMapping("/quan-tri/bien-the/{id}/khuyen-mai")
    Object removePromotion(@PathVariable Long id, @RequestParam(required = false) String phien_ban, Principal user) {
        service.removePromotion(id, phien_ban, user.getName());
        return Map.of("ok", true);
    }

    record EndPromotionRequest(String phien_ban) {}

    @PostMapping("/quan-tri/bien-the/{id}/khuyen-mai/ket-thuc")
    Object endPromotion(@PathVariable Long id, @Valid @RequestBody EndPromotionRequest form, Principal user) {
        service.endPromotion(id, form.phien_ban(), user.getName());
        return Map.of("ok", true);
    }

    @GetMapping("/quan-tri/gia")
    Object priceHistory(@RequestParam("san_pham_id") Long productId) {
        return service.priceHistory(productId);
    }

    @PostMapping("/quan-tri/gia")
    Object setPrice(@Valid @RequestBody PriceRequest form, Principal user) {
        service.setPrice(form.sku_id(), form.gia(), user.getName());
        return Map.of("ok", true);
    }
}
