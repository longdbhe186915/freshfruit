package com.group6.freshfruit.config;

import com.group6.freshfruit.util.ThoiGian;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Một đồng hồ duy nhất cho mọi mốc hạn (giờ mở cửa, hạn thanh toán, job hủy quá hạn), múi Asia/Ho_Chi_Minh.
 * Test thay bằng Clock.fixed. Ghi xuống cột datetime thì đổi sang UTC bằng ThoiGian.utc(clock), như quy ước của ThoiGian.
 * Không so hạn bằng NOW()/CURRENT_TIMESTAMP trong SQL: truyền thời điểm từ đồng hồ này làm tham số.
 */
@Configuration
class DongHoConfig {

    @Bean
    Clock clock() {
        return Clock.system(ThoiGian.VN);
    }
}
