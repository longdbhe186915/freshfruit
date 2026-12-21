package com.group6.freshfruit.service.shop;

import com.group6.freshfruit.repository.shop.SalesSettingsRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đọc giờ mở cửa để hiển thị (chân trang qua LoggedInAdvice, trang chủ qua ShopController).
 * LUỒNG: StoreHoursService -> SalesSettingsRepository -> app_settings.
 * LƯU Ý KHI SỬA: đặt hàng không còn chặn theo giờ (khách đặt được mọi lúc) và không còn màn cấu hình giờ;
 *        chỉ còn đọc. Quyết định mở/đóng để hiển thị nằm ở StoreHours (thuần, có test).
 */
@Service
@Transactional(readOnly = true)
public class StoreHoursService {

    private final SalesSettingsRepository settings;
    private final UserRepository people;

    StoreHoursService(SalesSettingsRepository settings, UserRepository people) {
        this.settings = settings;
        this.people = people;
    }

    public StoreHours doc() {
        return settings.gioMoCua(people.shopId());
    }
}
