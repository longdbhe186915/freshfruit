package com.group6.freshfruit.controller.shop;

import com.group6.freshfruit.dto.common.HomePageDto;
import com.group6.freshfruit.dto.common.HomePageDto.Upcoming;
import com.group6.freshfruit.dto.shop.ShopProductDto;
import com.group6.freshfruit.service.catalog.ProductService;
import com.group6.freshfruit.util.TimeUtil;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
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
    private final ObjectProvider<Clock> clock;

    ShopController(ProductService products, ObjectProvider<Clock> clock) {
        this.products = products;
        this.clock = clock;
    }

    // PUBLIC ENDPOINT: dữ liệu khởi tạo trang chủ (danh mục, nhóm sản phẩm nổi bật giới hạn).
    @GetMapping("/api/trang-chu")
    HomePageDto home(@RequestParam(required = false) Long danhMucId,
                     @RequestParam(required = false) String mua) {
        var c = clock.getIfAvailable(() -> Clock.system(TimeUtil.VN));
        var all = products.storefront(null);
        String season = currentSeason(LocalDate.now(c.withZone(TimeUtil.VN)).getMonthValue());
        var featured = (danhMucId == null && (mua == null || mua.isBlank()))
                ? products.featuredProducts(all, season, 8)
                : products.featuredProducts(all, season, danhMucId, mua, 8);
        var offers = all.stream().filter(p -> p.bien_the().stream()
                .anyMatch(v -> v.gia_goc() != null)).toList();
        var upcoming = all.stream().flatMap(p -> p.bien_the().stream()
                        .filter(v -> v.upcoming() != null)
                        .map(v -> Upcoming.of(p, v)))
                .sorted(Comparator.comparing(Upcoming::bat_dau)).toList();
        return new HomePageDto(products.homepageCategories(all), featured, offers, upcoming);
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
