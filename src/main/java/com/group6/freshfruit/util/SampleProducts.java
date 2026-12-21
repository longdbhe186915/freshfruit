//package com.group6.freshfruit.util;
//
//import com.group6.freshfruit.dto.catalog.ProductRequest;
//import com.group6.freshfruit.entity.catalog.Product;
//import com.group6.freshfruit.repository.catalog.ProductImageRepository;
//import com.group6.freshfruit.repository.catalog.CategoryRepository;
//import com.group6.freshfruit.repository.auth.UserRepository;
//import com.group6.freshfruit.repository.catalog.ProductRepository;
//import com.group6.freshfruit.service.catalog.ProductVariantService;
//import com.group6.freshfruit.service.catalog.CategoryService;
//import com.group6.freshfruit.service.catalog.ProductService;
//import java.math.BigDecimal;
//import java.util.HashMap;
//import java.util.List;
//import java.util.Map;
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//import org.springframework.boot.ApplicationArguments;
//import org.springframework.boot.ApplicationRunner;
//import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
//import org.springframework.core.annotation.Order;
//import org.springframework.jdbc.core.simple.JdbcClient;
//import org.springframework.stereotype.Component;
//import org.springframework.transaction.annotation.Transactional;
//
///**
// * Hàng mẫu cho trang chủ. Không sửa schema: chỉ INSERT qua service khi thiếu.
// * Xuân 1–3, Hạ 4–6, Thu 7–9, Đông 10–12 (lịch vụ Việt / nhập khẩu).
// */
//@Component
//@Order(10) // sau DemoAccounts: giá cần user changed_by
//@ConditionalOnProperty("freshfruit.demo-accounts")
//class SampleProducts implements ApplicationRunner {
//
//    private static final String OWNER = "shopowner@freshfruit.test";
//    private static final Logger log = LoggerFactory.getLogger(SampleProducts.class);
//
//    /** danh mục, tên, mô tả, số lượng, đơn vị, giá, ảnh tĩnh, mùa (xuân/hạ/thu/đông). */
//    private static final Object[][] HANG = {
//            {"Nội địa", "Dâu tây Đà Lạt", "Dâu Đà Lạt, vụ đông–xuân.", "0.5", "kg", "150000", "/images/dau.jpg",
//                    List.of("winter", "spring")},
//            {"Nội địa", "Dưa hấu", "Dưa hấu ruột đỏ, vụ xuân.", "1", "kg", "18000", "/images/dua-hau.jpg",
//                    List.of("spring")},
//            {"Nội địa", "Cam sành", "Cam mọng nước, vụ đông–xuân.", "1", "kg", "35000", "/images/cam.jpg",
//                    List.of("winter", "spring", "autumn")},
//            {"Nội địa", "Quýt hồng Lai Vung", "Quýt hồng Đồng Tháp, đầu vụ thu–đông.", "1", "kg", "42000", "/images/cam.jpg",
//                    List.of("autumn", "winter", "spring")},
//            {"Nội địa", "Bưởi Phúc Trạch", "Bưởi Hà Tĩnh, vụ thu–đông.", "1", "kg", "55000", "/images/cam.jpg",
//                    List.of("autumn", "winter", "spring")},
//            {"Nội địa", "Vú sữa", "Vú sữa Lò Rèn, vụ đông–xuân.", "1", "kg", "48000", "/images/dau.jpg",
//                    List.of("winter", "spring")},
//            {"Nội địa", "Xoài cát Hòa Lộc", "Xoài chín cây, ngọt, vụ xuân–hạ.", "1", "kg", "89000", "/images/xoai.jpg",
//                    List.of("spring", "summer")},
//            {"Nội địa", "Sơ ri", "Sơ ri Gò Công, vụ xuân.", "0.5", "kg", "39000", "/images/dau.jpg",
//                    List.of("spring")},
//            {"Nội địa", "Mít", "Mít Thái đầu vụ xuân–hạ.", "1", "kg", "32000", "/images/xoai.jpg",
//                    List.of("spring", "summer")},
//            {"Nội địa", "Sầu riêng Ri6", "Sầu Ri6 cơm vàng, vụ hạ.", "1", "kg", "189000", "/images/xoai.jpg",
//                    List.of("summer")},
//            {"Nội địa", "Bơ", "Bơ Dak Lak, vụ hạ–thu.", "1", "kg", "65000", "/images/kiwi.jpg",
//                    List.of("summer", "autumn")},
//            {"Nội địa", "Măng cụt", "Măng cụt Lái Thiêu, vụ hạ.", "1", "kg", "79000", "/images/dau.jpg",
//                    List.of("summer")},
//            {"Nội địa", "Chôm chôm", "Chôm chôm Java, vụ hạ.", "1", "kg", "45000", "/images/dau.jpg",
//                    List.of("summer")},
//            {"Nội địa", "Vải thiều", "Vải thiều Thanh Hà, vụ hạ.", "1", "kg", "58000", "/images/nho.jpg",
//                    List.of("summer")},
//            {"Nội địa", "Mận hậu", "Mận hậu Mộc Châu, vụ hạ.", "1", "kg", "52000", "/images/dao.jpg",
//                    List.of("summer")},
//            {"Nội địa", "Nhãn lồng", "Nhãn lồng Hưng Yên, vụ hạ–thu.", "1", "kg", "49000", "/images/nho.jpg",
//                    List.of("summer", "autumn")},
//            {"Nội địa", "Na Chi Lăng", "Na Chi Lăng Lạng Sơn, vụ thu.", "1", "kg", "62000", "/images/dao.jpg",
//                    List.of("autumn")},
//            {"Nội địa", "Lê Cao Bằng", "Lê núi Cao Bằng, vụ thu.", "1", "kg", "68000", "/images/le.jpg",
//                    List.of("autumn")},
//            {"Nội địa", "Bòn bon", "Bòn bon Long Khánh, vụ thu–đông.", "1", "kg", "72000", "/images/nho.jpg",
//                    List.of("autumn", "winter")},
//            {"Nội địa", "Hồng Đà Lạt", "Hồng giòn Đà Lạt, vụ thu–đông.", "1", "kg", "54000", "/images/dao.jpg",
//                    List.of("autumn", "winter")},
//            {"Nội địa", "Lựu", "Lựu ruột đỏ, vụ thu.", "1", "kg", "59000", "/images/dau.jpg",
//                    List.of("autumn")},
//            {"Nội địa", "Cóc", "Cóc ta, vụ đông.", "1", "kg", "22000", "/images/xoai.jpg",
//                    List.of("winter")},
//            {"Nội địa", "Táo ta", "Táo ta giòn, vụ đông.", "1", "kg", "38000", "/images/tao.jpg",
//                    List.of("winter")},
//            {"Nội địa", "Chuối già", "Chuối chín tự nhiên.", "1", "kg", "28000", "/images/chuoi.jpg",
//                    List.of("spring", "summer", "autumn", "winter")},
//            {"Nhập khẩu", "Cherry Chile", "Cherry Chile/Úc/NZ, vụ đông–xuân.", "0.5", "kg", "249000", "/images/dao.jpg",
//                    List.of("winter", "spring")},
//            {"Nhập khẩu", "Táo Fuji", "Táo giòn, chua nhẹ.", "1", "kg", "79000", "/images/tao.jpg",
//                    List.of("spring", "summer", "autumn", "winter")},
//            {"Nhập khẩu", "Nho Mỹ", "Nho không hạt, vụ thu–đông và xuân.", "1", "kg", "119000", "/images/nho.jpg",
//                    List.of("spring", "autumn", "winter")},
//            {"Nhập khẩu", "Lê nhập khẩu", "Lê giòn nhập khẩu.", "1", "kg", "89000", "/images/le.jpg",
//                    List.of("winter", "spring", "autumn")},
//            {"Nhập khẩu", "Cam đỏ", "Cam đỏ mọng, vụ xuân–hạ.", "1", "kg", "69000", "/images/cam.jpg",
//                    List.of("spring", "summer")},
//            {"Nhập khẩu", "Cam vàng", "Cam vàng nhập, vụ thu–đông.", "1", "kg", "72000", "/images/cam.jpg",
//                    List.of("autumn", "winter")},
//            {"Nhập khẩu", "Cherry Mỹ", "Cherry Mỹ/Canada, vụ hạ.", "0.5", "kg", "269000", "/images/dao.jpg",
//                    List.of("summer")},
//            {"Nhập khẩu", "Xuân đào", "Xuân đào nhập khẩu, vụ hạ–thu.", "1", "kg", "99000", "/images/dao.jpg",
//                    List.of("summer", "autumn")},
//            {"Nhập khẩu", "Mận Mỹ", "Mận Mỹ, vụ thu.", "1", "kg", "95000", "/images/dao.jpg",
//                    List.of("autumn")},
//            {"Nhập khẩu", "Kiwi vàng", "Kiwi ruột vàng.", "1", "kg", "99000", "/images/kiwi.jpg",
//                    List.of("winter", "spring")},
//            {"Nhập khẩu", "Dâu tây", "Dâu nhập / Đà Lạt đóng hộp mẫu.", "0.5", "kg", "150000", "/images/dau.jpg",
//                    List.of("winter", "spring")},
//    };
//
//    private final ProductRepository products;
//    private final ProductImageRepository images;
//    private final CategoryRepository categories;
//    private final UserRepository users;
//    private final CategoryService categoryService;
//    private final ProductService productService;
//    private final ProductVariantService variants;
//    private final JdbcClient jdbc;
//
//    SampleProducts(ProductRepository products, ProductImageRepository images, CategoryRepository categories,
//               UserRepository users, CategoryService categoryService, ProductService productService,
//               ProductVariantService variants, JdbcClient jdbc) {
//        this.products = products;
//        this.images = images;
//        this.categories = categories;
//        this.users = users;
//        this.categoryService = categoryService;
//        this.productService = productService;
//        this.variants = variants;
//        this.jdbc = jdbc;
//    }
//
//    @Override
//    @Transactional
//    public void run(ApplicationArguments args) {
//        if (!users.existsByEmail(OWNER)) {
//            log.warn("Chưa có tài khoản chủ shop, bỏ qua sản phẩm mẫu");
//            return;
//        }
//        jdbc.sql("INSERT IGNORE INTO plant_types (name, shelf_life_days) VALUES ('Trái cây tươi', 7)").update();
//        long plantId = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
//        Map<String, Long> categoryIds = new HashMap<>();
//        int created = 0;
//        int pictured = 0;
//        for (Object[] row : HANG) {
//            String categoryName = (String) row[0];
//            String name = (String) row[1];
//            long categoryId = categoryIds.computeIfAbsent(categoryName, n ->
//                    categories.findByName(n).map(c -> c.getId()).orElseGet(() -> categoryService.create(n, n)));
//            Product existing = products.findByName(name).stream()
//                    .filter(p -> p.getCategory().getId().equals(categoryId)).findFirst().orElse(null);
//            Long productId;
//            if (existing == null) {
//                @SuppressWarnings("unchecked")
//                List<String> seasons = (List<String>) row[7];
//                productId = productService.save(null, new ProductRequest(name, (String) row[2], categoryId, plantId, seasons));
//                Long skuId = variants.create(productId, new BigDecimal((String) row[3]), (String) row[4], null, null);
//                variants.setPrice(skuId, new BigDecimal((String) row[5]), OWNER);
//                variants.setSelling(skuId, true);
//                productService.setSelling(productId, true);
//                created++;
//            } else {
//                productId = existing.getId();
//            }
//            if (images.findByProductIdOrderById(productId).isEmpty()) {
//                productService.attachImage(productId, (String) row[6]);
//                pictured++;
//            }
//        }
//        log.info("Sản phẩm mẫu: thêm {}, gắn ảnh {}", created, pictured);
//    }
//}