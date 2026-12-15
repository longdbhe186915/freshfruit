package com.group6.freshfruit.config;

import com.group6.freshfruit.service.StoreHours;
import com.group6.freshfruit.service.StoreHoursService;
import com.group6.freshfruit.util.TimeUtil;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Cho mọi view biết trạng thái đăng nhập, link thông báo theo khu vực và giờ nhận đơn theo cấu hình. */
@ControllerAdvice
class LoggedInAdvice {

    private final ObjectProvider<StoreHoursService> storeHours;
    private final ObjectProvider<Clock> clock;

    LoggedInAdvice(ObjectProvider<StoreHoursService> storeHours, ObjectProvider<Clock> clock) {
        this.storeHours = storeHours;
        this.clock = clock;
    }

    @ModelAttribute("signedIn")
    boolean signedIn(Principal principal) {
        return principal != null;
    }

    /** Giờ mở cửa từ cấu hình cửa hàng dùng cho footer dùng chung trên các trang khách. */
    @ModelAttribute("storeHoursText")
    String storeHoursText() {
        var service = storeHours.getIfAvailable();
        var doc = service != null ? service.doc() : null;
        var hours = doc != null ? doc : StoreHours.MAC_DINH;
        if (hours.caNgay()) return "Nhận đơn 24/24 hằng ngày";
        var c = clock.getIfAvailable(() -> Clock.system(TimeUtil.VN));
        return hours.mo() + " – " + hours.dong() + " hằng ngày ("
                + (hours.dangMo(c) ? "đang mở cửa" : "ngoài giờ nhận đơn") + ")";
    }

    /** Hộp thông báo của đúng khu vực đang xem, để link trên menu không đưa nhân viên sang trang khách. */
    @ModelAttribute("notificationUrl")
    String notificationUrl(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (request.isUserInRole("FIELD_STAFF") && path.startsWith("/field-staff/")) return "/thong-bao";
        for (String area : new String[] {"/admin", "/shop-owner", "/staff", "/field-staff"}) {
            if (path.startsWith(area + "/")) return area + "/thong-bao";
        }
        return "/thong-bao";
    }
}
