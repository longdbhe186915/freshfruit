package com.group6.freshfruit.service;

import com.group6.freshfruit.dto.PointRuleRequest;
import com.group6.freshfruit.repository.PointConfigRepository;
import com.group6.freshfruit.repository.UserRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc tích/đổi điểm cho màn Shop Owner.
 *
 * LUỒNG: templates/shop-owner/catalog/cau-hinh-diem.html + static/js/shop-owner/cau-hinh-diem.js
 *        -> PointConfigController -> PointConfigService -> PointConfigRepository -> app_settings.
 *        RewardPointService đọc cùng repository nên đổi ở đây là khách thấy ngay, không cần khởi động lại.
 *
 * LƯU Ý KHI SỬA: ba khóa hợp lệ nằm trong PointConfigRepository; không thêm khóa khác ở đây.
 */
@Service
@Transactional
public class PointConfigService {

    private final PointConfigRepository settings;
    private final UserRepository people;

    PointConfigService(PointConfigRepository settings, UserRepository people) {
        this.settings = settings;
        this.people = people;
    }

    @Transactional(readOnly = true)
    public PointConfigRepository.QuyTacDiem doc() {
        return settings.doc(people.shopId());
    }

    /** Ghi cả ba khóa trong một transaction: không để cấu hình rơi vào trạng thái nửa mới nửa cũ. */
    public PointConfigRepository.QuyTacDiem luu(PointRuleRequest form) {
        long shopId = people.shopId();
        settings.ghi(shopId, PointConfigRepository.TICH, form.diem_moi_vnd());
        settings.ghi(shopId, PointConfigRepository.DOI, form.vnd_moi_diem());
        settings.ghi(shopId, PointConfigRepository.TRAN_PCT, BigDecimal.valueOf(form.tran_phan_tram()));
        return settings.doc(shopId);
    }
}
