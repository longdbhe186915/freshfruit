package com.group6.freshfruit.service.review;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.review.CreateReviewRequest;
import com.group6.freshfruit.dto.inventory.ReasonRequest;
import com.group6.freshfruit.repository.review.ReviewRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ đánh giá sản phẩm: khách gửi đánh giá đơn hoàn tất, xem công khai,
 * và chủ shop ẩn/hiện lại đánh giá.
 */
@Service
public class ReviewService {

    public static final int PUBLIC_PAGE_SIZE = 10;
    public static final int DEFAULT_ADMIN_PAGE_SIZE = 10;
    public static final int MAX_ADMIN_PAGE_SIZE = 50;
    public static final int MAX_TEXT_LENGTH = 500;

    private final ReviewRepository reviews;
    private final UserRepository people;

    public ReviewService(ReviewRepository reviews, UserRepository people) {
        this.reviews = reviews;
        this.people = people;
    }

    @Transactional
    public Map<String, Object> submitReview(String email, CreateReviewRequest req) {
        if (req == null || req.dong_don_id() == null || req.dong_don_id() <= 0) {
            throw ApiException.invalid("dong_don_id", "Dòng đơn hàng không hợp lệ.");
        }
        int rating = parseRating(req.so_sao());
        String content = validateOptionalContent(req.noi_dung());
        long userId = userId(email);

        var item = reviews.findOrderItem(req.dong_don_id())
                .filter(found -> found.ownerId() != null && found.ownerId() == userId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy dòng đơn hàng."));

        if (!"completed".equals(item.orderStatus())) {
            throw ApiException.conflict(null, "Chỉ được đánh giá sản phẩm khi đơn hàng đã hoàn tất.");
        }
        if (item.comboId() != null || item.variantId() == null || item.productId() == null) {
            throw ApiException.conflict(null, "Không hỗ trợ đánh giá combo hoặc sản phẩm không thuộc danh mục bán lẻ.");
        }
        if (reviews.existsForOrderProduct(item.orderId(), item.productId())) {
            throw ApiException.conflict(null, "Bạn đã đánh giá sản phẩm này trong đơn hàng này rồi.");
        }

        try {
            return reviews.insertReview(item.orderItemId(), item.orderId(), item.productId(), userId, rating, content);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict(null, "Bạn đã đánh giá sản phẩm này trong đơn hàng này rồi.");
        } catch (DataAccessException e) {
            String msg = Objects.toString(e.getMostSpecificCause().getMessage(), "");
            if (msg.contains("REVIEW_NOT_ELIGIBLE")) {
                throw ApiException.conflict(null, "Đơn hàng không đủ điều kiện đánh giá.");
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> publicReviews(long productId, int trang) {
        if (productId <= 0 || !reviews.productExists(productId)) {
            throw ApiException.notFound("Không tìm thấy sản phẩm.");
        }
        int page = Math.max(1, trang);
        Map<String, Object> summary = reviews.publicSummary(productId);
        long total = numberLong(summary == null ? null : summary.get("tong_danh_gia"));
        BigDecimal avg = total == 0 ? null : roundOneDecimal(summary == null ? null : summary.get("diem_trung_binh"));
        long totalPages = total == 0 ? 0 : (total + PUBLIC_PAGE_SIZE - 1) / PUBLIC_PAGE_SIZE;
        List<Map<String, Object>> items = total == 0
                ? List.of()
                : reviews.publicPage(productId, PUBLIC_PAGE_SIZE, (page - 1) * PUBLIC_PAGE_SIZE);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("diem_trung_binh", avg);
        out.put("tong_danh_gia", total);
        out.put("danh_gia", items);
        out.put("meta", meta(page, PUBLIC_PAGE_SIZE, total, totalPages));
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminReviews(int trang, int kichThuoc, String trangThai) {
        Boolean hidden = parseStatusFilter(trangThai);
        int page = Math.max(1, trang);
        int size = Math.min(Math.max(1, kichThuoc), MAX_ADMIN_PAGE_SIZE);
        long total = reviews.adminCount(hidden);
        long totalPages = total == 0 ? 0 : (total + size - 1) / size;
        List<Map<String, Object>> items = total == 0
                ? List.of()
                : reviews.adminPage(hidden, size, (page - 1) * size).stream().map(row -> {
                    Map<String, Object> copy = new LinkedHashMap<>(row);
                    copy.put("bi_an", yes(row.get("bi_an")));
                    return copy;
                }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("danh_gia", items);
        out.put("meta", meta(page, size, total, totalPages));
        return out;
    }

    @Transactional
    public Map<String, Object> hideReview(long reviewId, ReasonRequest req, String actorEmail) {
        String reason = req == null || req.ly_do() == null ? "" : req.ly_do().trim();
        if (reason.isEmpty()) {
            throw ApiException.invalid("ly_do", "Vui lòng nhập lý do ẩn đánh giá.");
        }
        if (reason.length() > MAX_TEXT_LENGTH) {
            throw ApiException.invalid("ly_do", "Lý do ẩn đánh giá tối đa 500 ký tự.");
        }
        long actorId = userId(actorEmail);
        boolean currentlyHidden = reviews.findHiddenState(reviewId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy đánh giá."));
        if (currentlyHidden) {
            throw ApiException.conflict(null, "Đánh giá này đã được ẩn trước đó.");
        }
        if (reviews.hide(reviewId, reason, actorId) == 0) {
            throw ApiException.conflict(null, "Trạng thái đánh giá vừa thay đổi, vui lòng tải lại.");
        }
        return Map.of("ok", true, "id", reviewId, "bi_an", true);
    }

    @Transactional
    public Map<String, Object> unhideReview(long reviewId, String actorEmail) {
        long actorId = userId(actorEmail);
        boolean currentlyHidden = reviews.findHiddenState(reviewId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy đánh giá."));
        if (!currentlyHidden) {
            throw ApiException.conflict(null, "Đánh giá này đang hiển thị.");
        }
        if (reviews.unhide(reviewId, actorId) == 0) {
            throw ApiException.conflict(null, "Trạng thái đánh giá vừa thay đổi, vui lòng tải lại.");
        }
        return Map.of("ok", true, "id", reviewId, "bi_an", false);
    }

    /** Gắn trạng thái `da_danh_gia` và `co_the_danh_gia` vào từng dòng trong chi tiết đơn khách hàng (1 truy vấn/đơn). */
    public void ganTrangThaiChoDonHang(long orderId, String orderStatus, List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) return;
        Set<Long> reviewedProducts = reviews.reviewedProductIdsByOrder(orderId);
        boolean completed = "completed".equals(orderStatus);
        for (var row : items) {
            Long productId = row.get("product_id") instanceof Number n ? n.longValue() : null;
            boolean retail = row.get("combo_id") == null && row.get("variant_id") != null && productId != null;
            boolean reviewed = retail && reviewedProducts.contains(productId);
            row.put("da_danh_gia", reviewed);
            row.put("co_the_danh_gia", completed && retail && !reviewed);
        }
    }

    private long userId(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản."));
    }

    private static int parseRating(BigDecimal raw) {
        if (raw == null || raw.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
            throw ApiException.invalid("so_sao", "Số sao phải là số nguyên từ 1 đến 5.");
        }
        int value = raw.intValue();
        if (value < 1 || value > 5) {
            throw ApiException.invalid("so_sao", "Số sao phải nằm trong khoảng từ 1 đến 5.");
        }
        return value;
    }

    private static String validateOptionalContent(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw ApiException.invalid("noi_dung", "Nội dung đánh giá tối đa 500 ký tự.");
        }
        return trimmed;
    }

    private static Boolean parseStatusFilter(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (raw.trim()) {
            case "hien" -> Boolean.FALSE;
            case "an" -> Boolean.TRUE;
            default -> throw ApiException.invalid("trangThai", "Bộ lọc trạng thái không hợp lệ.");
        };
    }

    private static Map<String, Object> meta(int page, int size, long total, long totalPages) {
        return Map.of("trang", page, "kich_thuoc", size, "tong", total, "tong_trang", totalPages);
    }

    private static long numberLong(Object val) {
        return val instanceof Number n ? n.longValue() : 0L;
    }

    private static BigDecimal roundOneDecimal(Object val) {
        if (!(val instanceof Number n)) return null;
        BigDecimal bd = val instanceof BigDecimal b ? b : BigDecimal.valueOf(n.doubleValue());
        return bd.setScale(1, RoundingMode.HALF_UP);
    }

    private static boolean yes(Object val) {
        return Boolean.TRUE.equals(val) || (val instanceof Number n && n.intValue() != 0);
    }
}
