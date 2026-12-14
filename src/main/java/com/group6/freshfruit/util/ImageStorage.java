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
        // Chỉ nhận ảnh raster; đuôi file do server đặt, không lấy từ tên người dùng gửi.
        String ext = switch (String.valueOf(file.getContentType())) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> throw ApiException.invalid("file", "Chỉ nhận ảnh JPG, PNG hoặc WEBP.");
        };
        String name = UUID.randomUUID() + ext;
        try {
            Path dir = Files.createDirectories(Path.of("uploads"));
            file.transferTo(dir.resolve(name).toAbsolutePath());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return "/uploads/" + name;
    }
}
