package com.group6.freshfruit.controller;

import com.group6.freshfruit.util.LuuAnh;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** POST /api/tep: tải một ảnh, trả URL /uploads/... (kiểm tra loại file ở util/LuuAnh). Cần đăng nhập. */
@RestController
class TepController {

    @PostMapping("/api/tep")
    Object upload(@RequestParam("file") MultipartFile file) {
        return Map.of("data", Map.of("url", LuuAnh.luu(file)));
    }
}
