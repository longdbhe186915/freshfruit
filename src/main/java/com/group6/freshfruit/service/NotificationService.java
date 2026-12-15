package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.ThongBaoRepository;
import com.group6.freshfruit.repository.ThongBaoRepository.ThongBao;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hộp thông báo của người dùng: đọc danh sách, đếm chưa đọc, chi tiết, đánh dấu đã đọc và tạo thông báo mới.
 * LUỒNG: shared/thong-bao.js -> ThongBaoController -> ThongBaoService -> ThongBaoRepository (notifications).
 */
@Service
@Transactional
public class ThongBaoService {

    private final ThongBaoRepository notifications;
    private final NguoiDungRepository users;

    ThongBaoService(ThongBaoRepository notifications, NguoiDungRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<ThongBao> list(String email) {
        return notifications.list(user(email));
    }

    @Transactional(readOnly = true)
    public long unreadCount(String email) {
        return notifications.unreadCount(user(email));
    }

    @Transactional(readOnly = true)
    public ThongBao detail(long id, String email) {
        return notifications.find(user(email), id)
                .orElseThrow(() -> LoiApiException.notFound("Không có thông báo này."));
    }

    public void markRead(long id, String email) {
        long userId = user(email);
        if (!notifications.exists(userId, id)) {
            throw LoiApiException.notFound("Không có thông báo này.");
        }
        notifications.markRead(userId, id);
    }

    public void markAllRead(String email) {
        notifications.markAllRead(user(email));
    }

    /** Gửi thông báo cho một người dùng cụ thể. */
    public void gui(long userId, String loai, String tieuDe, String noiDung, String payloadJson) {
        notifications.insert(userId, loai, cut(tieuDe, 200), cut(noiDung, 1000), payloadJson);
    }

    /** Gửi thông báo tới tất cả tài khoản đang hoạt động thuộc một vai trò. */
    public void guiChoVaiTro(String roleCode, String loai, String tieuDe, String noiDung, String payloadJson) {
        String title = cut(tieuDe, 200);
        String body = cut(noiDung, 1000);
        for (long userId : notifications.userIdsByRole(roleCode)) {
            notifications.insert(userId, loai, title, body, payloadJson);
        }
    }

    private long user(String email) {
        return users.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }

    private static String cut(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max);
    }
}
