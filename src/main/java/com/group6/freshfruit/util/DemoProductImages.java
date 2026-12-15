package com.group6.freshfruit.util;

import java.util.Map;
import java.util.Set;

/** Sửa ảnh placeholder của catalog mẫu khi đọc, không thay URL ảnh riêng của shop trong DB. */
public final class DemoProductImages {
    private DemoProductImages() {}
    private static final Set<String> LEGACY = Set.of("/images/dau.jpg", "/images/dao.jpg", "/images/cam.jpg",
            "/images/kiwi.jpg", "/images/nho.jpg", "/images/xoai.jpg", "/images/le.jpg", "/images/tao.jpg",
            "/images/chuoi.jpg", "/images/dua-hau.jpg", "/images/viet-quat.jpg", "/images/chanh.jpg");
    private static final Map<String, String> PHOTOS = Map.ofEntries(
            Map.entry("Dâu tây", "/images/catalog/dau.jpg"),
            Map.entry("Dâu tây Đà Lạt", "/images/catalog/dau-da-lat.jpg"),
            Map.entry("Dưa hấu", "/images/catalog/dua-hau.jpg"),
            Map.entry("Cam sành", "/images/catalog/cam.jpg"),
            Map.entry("Quýt hồng Lai Vung", "/images/catalog/quyt.jpg"),
            Map.entry("Bưởi Phúc Trạch", "/images/catalog/buoi.jpg"),
            Map.entry("Vú sữa", "/images/catalog/vu-sua.jpg"),
            Map.entry("Xoài cát Hòa Lộc", "/images/catalog/xoai.jpg"),
            Map.entry("Sơ ri", "/images/catalog/so-ri.jpg"),
            Map.entry("Mít", "/images/catalog/mit.jpg"),
            Map.entry("Sầu riêng Ri6", "/images/catalog/sau-rieng.jpg"),
            Map.entry("Bơ", "/images/catalog/bo.jpg"),
            Map.entry("Măng cụt", "/images/catalog/mang-cut.jpg"),
            Map.entry("Chôm chôm", "/images/catalog/chom-chom.jpg"),
            Map.entry("Vải thiều", "/images/catalog/vai.jpg"),
            Map.entry("Mận hậu", "/images/catalog/man-hau.jpg"),
            Map.entry("Nhãn lồng", "/images/catalog/nhan.jpg"),
            Map.entry("Na Chi Lăng", "/images/catalog/na.jpg"),
            Map.entry("Lê Cao Bằng", "/images/catalog/le-cao-bang.jpg"),
            Map.entry("Bòn bon", "/images/catalog/bon-bon.jpg"),
            Map.entry("Hồng Đà Lạt", "/images/catalog/hong.jpg"),
            Map.entry("Lựu", "/images/catalog/luu.jpg"),
            Map.entry("Cóc", "/images/catalog/coc.jpg"),
            Map.entry("Táo ta", "/images/catalog/tao-ta.jpg"),
            Map.entry("Chuối già", "/images/catalog/chuoi.jpg"),
            Map.entry("Cherry Chile", "/images/catalog/cherry-chile.jpg"),
            Map.entry("Táo Fuji", "/images/catalog/tao-fuji.jpg"),
            Map.entry("Nho Mỹ", "/images/catalog/nho.jpg"),
            Map.entry("Lê nhập khẩu", "/images/catalog/le.jpg"),
            Map.entry("Cam đỏ", "/images/catalog/cam-do.jpg"),
            Map.entry("Cam vàng", "/images/catalog/cam-vang.jpg"),
            Map.entry("Cherry Mỹ", "/images/catalog/cherry-my.jpg"),
            Map.entry("Xuân đào", "/images/catalog/xuan-dao.jpg"),
            Map.entry("Mận Mỹ", "/images/catalog/man-my.jpg"),
            Map.entry("Kiwi vàng", "/images/catalog/kiwi-vang.jpg"));

    // shortcut: chỉ catalog mẫu có tên khớp chính xác; sản phẩm mới/đổi tên dùng ảnh shop tự quản lý.
    public static String resolve(String name, String storedUrl) {
        if (name == null || (storedUrl != null && !LEGACY.contains(storedUrl))) return storedUrl;
        return PHOTOS.getOrDefault(name, storedUrl);
    }
}
