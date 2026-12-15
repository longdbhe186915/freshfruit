package com.group6.freshfruit.util;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class DemoProductImagesTest {
    @Test void wrongLegacyPhotosAreReplacedByCorrectFruit() {
        assertEquals("/images/catalog/cherry-my.jpg", DemoProductImages.resolve("Cherry Mỹ", "/images/dao.jpg"));
        assertEquals("/images/catalog/kiwi-vang.jpg", DemoProductImages.resolve("Kiwi vàng", "/images/kiwi.jpg"));
        assertEquals("/images/catalog/vu-sua.jpg", DemoProductImages.resolve("Vú sữa", "/images/dau.jpg"));
    }
    @Test void uploadedAndCustomImagesAlwaysWin() {
        for (String url : List.of("/uploads/photo.jpg", "https://shop.example/photo.jpg", "/images/strawberry.jpg", "/images/catalog/custom.jpg"))
            assertEquals(url, DemoProductImages.resolve("Dâu tây", url));
        assertNull(DemoProductImages.resolve("Sản phẩm khác", null));
        assertEquals("/images/dau.jpg", DemoProductImages.resolve("Sản phẩm khác", "/images/dau.jpg"));
    }
    @Test void knownProductWithoutPhotoCanUseIllustration() {
        assertEquals("/images/catalog/bo.jpg", DemoProductImages.resolve("Bơ", null));
        assertNull(DemoProductImages.resolve(null, null));
    }
    @Test void allCatalogFilesExistAreDistinctAndHaveAttribution() throws Exception {
        Path dir = Path.of("src/main/resources/static/images/catalog");
        var photos = Files.list(dir).filter(p -> p.toString().endsWith(".jpg")).toList();
        assertEquals(35, photos.size());
        Set<String> hashes = new HashSet<>();
        String credits = Files.readString(dir.resolve("credits.html"));
        for (Path file : photos) {
            byte[] bytes = Files.readAllBytes(file);
            assertTrue(bytes.length > 1000 && bytes.length < 500000, file.toString());
            assertEquals(0xff, bytes[0] & 0xff); assertEquals(0xd8, bytes[1] & 0xff);
            assertTrue(hashes.add(HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes))), "Repeated photo: " + file);
            assertTrue(credits.contains(file.getFileName().toString()), "Missing credit: " + file);
        }
        assertTrue(Files.size(dir.resolve("GFDL-1.2.txt")) > 10000);
    }
}
