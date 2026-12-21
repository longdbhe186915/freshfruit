package com.group6.freshfruit.controller.reward;

import com.group6.freshfruit.dto.reward.AdjustPointsRequest;
import com.group6.freshfruit.service.reward.RewardPointService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API điểm của khách: số dư + quy tắc, lịch sử tích/tiêu.
 * JS: static/js/customer/diem-thuong.js, thẻ điểm ở templates/customer/account/ho-so.html.
 */
@RestController
public class RewardPointController {

    private final RewardPointService service;

    RewardPointController(RewardPointService service) {
        this.service = service;
    }

    /** Tóm tắt điểm, điểm xét hạng và hạng thành viên của khách đang đăng nhập. */
    @GetMapping("/api/ho-so/diem")
    Object tomTat(Principal user) {
        return service.tomTat(service.userId(user.getName()));
    }

    /** `{soDu, lichSu[{id, loai, diem, donHangId, maDon, thoiDiem}]}` — một lần gọi cho cả thẻ và bảng. */
    @GetMapping("/api/ho-so/diem/lich-su")
    Object lichSu(Principal user) {
        long userId = service.userId(user.getName());
        var tomTat = service.tomTat(userId);
        return Map.of("soDu", tomTat.get("soDu"), "lichSu", service.lichSu(userId));
    }

    /** Danh sách khách hoạt động và số dư theo trang; Shop Owner only. */
    @GetMapping("/api/quan-tri/diem/khach")
    Object khachHang(@RequestParam(required = false) String tuKhoa,
                     @RequestParam(defaultValue = "1") int trang,
                     @RequestParam(defaultValue = "10") int kichThuoc) {
        var result = service.khachHang(tuKhoa, trang, kichThuoc);
        return Map.of(
                "data", result.dong(),
                "meta", Map.of("trang", result.trang(), "kichThuoc", result.kichThuoc(), "tong", result.tong()));
    }

    /** Cộng/trừ điểm có dấu, ghi `adjust` và trả số dư mới. */
    @PostMapping("/api/quan-tri/diem/khach/{id}/dieu-chinh")
    Object dieuChinh(@PathVariable long id, @Valid @RequestBody AdjustPointsRequest form) {
        return Map.of("soDu", service.dieuChinhDiem(id, form.diem()));
    }
}
