package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.HomePageDto;
import com.group6.freshfruit.dto.HomePageDto.StoreInfo;
import com.group6.freshfruit.dto.ShopProductDto;
import com.group6.freshfruit.service.ProductService;
import com.group6.freshfruit.service.StoreHours;
import com.group6.freshfruit.service.StoreHoursService;
import com.group6.freshfruit.util.TimeUtil;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cửa hàng công khai. LUỒNG: demo/cua-hang.js -> ShopController -> ProductService.storefront / storefrontProduct. */
@RestController
class ShopController {

    private final ProductService products;
    private final ObjectProvider<StoreHoursService> storeHours;
    private final ObjectProvider<Clock> clock;

    ShopController(ProductService products, ObjectProvider<StoreHoursService> storeHours, ObjectProvider<Clock> clock) {
        this.products = products;
        this.storeHours = storeHours;
        this.clock = clock;
    }

    // PUBLIC ENDPOINT: dữ liệu khởi tạo trang chủ (giờ mở cửa, danh mục, nhóm sản phẩm nổi bật giới hạn).
    @GetMapping("/api/trang-chu")
    HomePageDto home(@RequestParam(required = false) Long danhMucId,
                     @RequestParam(required = false) String mua) {
        var c = clock.getIfAvailable(() -> Clock.system(TimeUtil.VN));
        var hoursService = storeHours.getIfAvailable();
        var hours = hoursService != null ? hoursService.doc() : StoreHours.MAC_DINH;
        var all = products.storefront(null);
        String season = currentSeason(LocalDate.now(c.withZone(TimeUtil.VN)).getMonthValue());
        var featured = (danhMucId == null && (mua == null || mua.isBlank()))
                ? products.featuredProducts(all, season, 8)
                : products.featuredProducts(all, season, danhMucId, mua, 8);
        return new HomePageDto(
                new StoreInfo(hours.mo().toString(), hours.dong().toString(), hours.dangMo(c)),
                products.homepageCategories(all),
                featured);
    }

    // PUBLIC ENDPOINT: khách chưa đăng nhập được xem sản phẩm đang bán.
    @GetMapping("/api/san-pham")
    List<ShopProductDto> list(@RequestParam(required = false) String tuKhoa) {
        return products.storefront(tuKhoa);
    }

    // PUBLIC ENDPOINT: chi tiết một sản phẩm đang bán.
    @GetMapping("/api/san-pham/{id}")
    ShopProductDto one(@PathVariable long id) {
        return products.storefrontProduct(id);
    }

    private static String currentSeason(int month) {
        return month <= 3 ? "spring" : month <= 6 ? "summer" : month <= 9 ? "autumn" : "winter";
    }
}
