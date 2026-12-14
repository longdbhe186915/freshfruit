package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.SanPhamCuaHangDto;
import com.group6.freshfruit.service.SanPhamService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cửa hàng công khai. LUỒNG: demo/cua-hang.js -> CuaHangController -> SanPhamService.storefront / storefrontProduct. */
@RestController
class CuaHangController {

    private final SanPhamService products;

    CuaHangController(SanPhamService products) {
        this.products = products;
    }

    // PUBLIC ENDPOINT: khách chưa đăng nhập được xem sản phẩm đang bán.
    @GetMapping("/api/san-pham")
    List<SanPhamCuaHangDto> list(@RequestParam(required = false) String tuKhoa) {
        return products.storefront(tuKhoa);
    }

    // PUBLIC ENDPOINT: chi tiết một sản phẩm đang bán.
    @GetMapping("/api/san-pham/{id}")
    SanPhamCuaHangDto one(@PathVariable long id) {
        return products.storefrontProduct(id);
    }
}
