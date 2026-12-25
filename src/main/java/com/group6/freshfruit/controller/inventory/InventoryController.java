package com.group6.freshfruit.controller.inventory;

import com.group6.freshfruit.dto.inventory.LowStockRequest;
import com.group6.freshfruit.dto.inventory.StockSlipRequest;
import com.group6.freshfruit.service.inventory.InventoryService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API tồn kho và phiếu kho, gọi từ shared/ton-kho.js, staff/phieu-kho.js, staff/tong-quan.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api/quan-tri")
class InventoryController {

    private final InventoryService service;

    InventoryController(InventoryService service) {
        this.service = service;
    }

    /** GET /ton-kho: số gói thực tế và đang giữ theo từng lô, SKU (màn tồn kho). */
    @GetMapping("/ton-kho")
    Object stock() {
        return service.stock();
    }

    /** GET /ton-kho/tong-quan: số liệu tổng quan cho màn tổng quan của nhân viên. */
    @GetMapping("/ton-kho/tong-quan")
    Object overview() {
        return service.overview();
    }

    /** GET /ton-kho/san-pham: tổng kg, ngưỡng cảnh báo và cờ tồn thấp của từng sản phẩm. */
    @GetMapping("/ton-kho/san-pham")
    Object productStock() {
        return service.productStock();
    }

    /** GET /ton-kho/san-pham/{id}/chi-tiet: chi tiết một sản phẩm; chỉ chủ shop nhận các trường tiền. */
    @GetMapping("/ton-kho/san-pham/{id}/chi-tiet")
    Object productDetail(@PathVariable Long id, Authentication auth) {
        return service.productDetail(id, auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SHOP_OWNER")));
    }

    /** PUT /ton-kho/san-pham/{id}/nguong: chủ shop đặt ngưỡng cảnh báo; nguong_kg null là bỏ ngưỡng. */
    @PutMapping("/ton-kho/san-pham/{id}/nguong")
    Object setLowStock(@PathVariable Long id, @Valid @RequestBody LowStockRequest form) {
        service.setLowStock(id, form);
        return Map.of("ok", true);
    }

    /** GET /phieu-kho: danh sách phiếu kho. */
    @GetMapping("/phieu-kho")
    Object docs() {
        return service.docs();
    }

    /** GET /phieu-kho/{id}: một phiếu kèm các dòng. */
    @GetMapping("/phieu-kho/{id}")
    Object doc(@PathVariable Long id) {
        return service.doc(id);
    }

    /** POST /phieu-kho: nhân viên lập phiếu hao hụt, hủy hoặc điều chỉnh; người lập lấy từ tài khoản đăng nhập, trả {id, ma}. */
    @PostMapping("/phieu-kho")
    Object create(@Valid @RequestBody StockSlipRequest form, Principal user) {
        return service.create(form, user.getName());
    }
}
