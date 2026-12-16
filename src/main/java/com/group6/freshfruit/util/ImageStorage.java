package com.group6.freshfruit.util;

import com.group6.freshfruit.config.ApiException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/** Lưu ảnh tải lên vào thư mục uploads/ (config/UploadConfig phát lại tại /uploads/...), trả đường dẫn để ghi vào DB. */
public final class ImageStorage {

    private ImageStorage() {}

    public static String luu(MultipartFile file) {
        return luuVao(file, Path.of("uploads"), "/uploads/");
    }

    public static String luuKhieuNai(MultipartFile file, long userId) {
        if (userId <= 0) throw ApiException.invalid("file", "Không xác định được người tải ảnh.");
        return luuVao(file, Path.of("uploads", "khieu-nai", Long.toString(userId)), "/uploads/khieu-nai/" + userId + "/");
    }

    private static String luuVao(MultipartFile file, Path dir, String prefix) {
        // Chỉ nhận ảnh raster; đuôi file do server đặt, không lấy từ tên người dùng gửi.
        String ext = switch (String.valueOf(file.getContentType())) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> throw ApiException.invalid("file", "Chỉ nhận ảnh JPG, PNG hoặc WEBP.");
        };
        String name = UUID.randomUUID() + ext;
        try {
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(name).toAbsolutePath());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return prefix + name;
    }
}
