package com.group6.freshfruit.service.reward;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.reward.PointRuleRequest;
import com.group6.freshfruit.repository.reward.PointConfigRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc tích/đổi điểm cho màn Shop Owner.
 *
 * LUỒNG: templates/shop-owner/catalog/cau-hinh-diem.html + static/js/shop-owner/cau-hinh-diem.js
 *        -> PointConfigController -> PointConfigService -> PointConfigRepository -> app_settings.
 *        RewardPointService đọc cùng repository nên đổi ở đây là khách thấy ngay, không cần khởi động lại.
 *
 * LƯU Ý KHI SỬA: cấu hình được ghi nguyên tử trong một transaction.
 */
@Service
@Transactional
public class PointConfigService {

    private static final long MAX_TIER_POINTS = 9_007_199_254_740_991L;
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

    /** Ghi quy tắc điểm và hạng trong một transaction để không lưu cấu hình dở dang. */
    public PointConfigRepository.QuyTacDiem luu(PointRuleRequest form) {
        kiemTraHang(form.hang_thanh_vien());
        long shopId = people.shopId();
        settings.ghi(shopId, PointConfigRepository.TICH, form.diem_moi_vnd());
        settings.ghi(shopId, PointConfigRepository.DOI, form.vnd_moi_diem());
        settings.ghi(shopId, PointConfigRepository.TRAN_PCT, BigDecimal.valueOf(form.tran_phan_tram()));
        for (var tier : form.hang_thanh_vien()) {
            settings.ghiHang(shopId, tier.ma(), tier.diem_toi_thieu(), tier.he_so());
        }
        return settings.doc(shopId);
    }

    private static void kiemTraHang(List<PointRuleRequest.HangRequest> tiers) {
        List<String> codes = List.of("member", "silver", "gold", "diamond");
        if (tiers == null || tiers.size() != codes.size()) {
            throw ApiException.invalid("hang_thanh_vien",
                    "Cần cấu hình đủ bốn hạng theo đúng thứ tự.");
        }
        long previous = -1;
        for (int i = 0; i < codes.size(); i++) {
            var tier = tiers.get(i);
            if (tier == null || !codes.get(i).equals(tier.ma()) || tier.diem_toi_thieu() == null
                    || tier.he_so() == null) {
                throw ApiException.invalid("hang_thanh_vien",
                        "Hạng phải gồm Thành viên, Bạc, Vàng, Kim Cương theo đúng thứ tự.");
            }
            long minimum = tier.diem_toi_thieu();
            if ((i == 0 && minimum != 0) || minimum <= previous || minimum > MAX_TIER_POINTS) {
                throw ApiException.invalid("hang_thanh_vien",
                        "Ngưỡng phải tăng nghiêm ngặt, không vượt giới hạn an toàn; Thành viên bắt đầu từ 0.");
            }
            BigDecimal multiplier = tier.he_so();
            if (multiplier.compareTo(new BigDecimal("0.01")) < 0
                    || multiplier.compareTo(BigDecimal.TEN) > 0
                    || multiplier.stripTrailingZeros().scale() > 2) {
                throw ApiException.invalid("hang_thanh_vien",
                        "Hệ số phải từ x0,01 đến x10 và tối đa hai chữ số thập phân.");
            }
            previous = minimum;
        }
    }
}
