package com.group6.freshfruit.service;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/**
 * Thu hồi phiên đăng nhập đang mở của một tài khoản.
 * LUỒNG: TaiKhoanQuanTriService (khóa tài khoản, đổi quyền) -> PhienDangNhapService -> SessionRegistry.
 *
 * LƯU Ý KHI SỬA:
 * - SessionRegistry chỉ có dữ liệu khi `BaoMatConfig` bật `sessionManagement().maximumSessions(-1)`
 *   và có bean `HttpSessionEventPublisher`: thiếu một trong hai thì danh sách luôn rỗng và phiên cũ vẫn sống.
 * - Đánh dấu `expireNow()` chứ không xóa khỏi registry: ConcurrentSessionFilter sẽ chặn request kế tiếp
 *   và trả về trang đăng nhập, kể cả khi trình duyệt chưa gọi lần nào khác.
 */
@Service
public class PhienDangNhapService {

    private final SessionRegistry registry;

    PhienDangNhapService(SessionRegistry registry) {
        this.registry = registry;
    }

    /** Thu hồi mọi phiên còn hiệu lực của tên đăng nhập (email). */
    public void thuHoi(String email) {
        for (Object principal : registry.getAllPrincipals()) {
            if (!(principal instanceof UserDetails details) || !details.getUsername().equals(email)) continue;
            for (SessionInformation session : registry.getAllSessions(principal, false)) {
                session.expireNow();
            }
        }
    }
}
