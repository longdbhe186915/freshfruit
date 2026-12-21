package com.group6.freshfruit.service.complaint;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.complaint.KhieuNaiRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.util.ImageStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.dto.complaint.BoSungKhieuNaiRequest;
import com.group6.freshfruit.dto.complaint.TaoKhieuNaiRequest;
import com.group6.freshfruit.service.notification.NotificationService;

@Service
@Transactional
public class KhieuNaiService {
    private final KhieuNaiRepository repo;
    private final UserRepository users;
    private final NotificationService notices;
    private final ObjectMapper json;

    KhieuNaiService(KhieuNaiRepository repo, UserRepository users, NotificationService notices, ObjectMapper json) {
        this.repo = repo;
        this.users = users;
        this.notices = notices;
        this.json = json;
    }

    private long user(String email) {
        return users.userId(email).orElseThrow(() -> ApiException.notFound("Không có tài khoản."));
    }
    private static long number(Object value) { return ((Number)value).longValue(); }
    private static boolean yes(Object value) { return Boolean.TRUE.equals(value) || value instanceof Number n && n.intValue() == 1; }
    private static String description(String value) {
        if (value == null || value.isBlank() || value.length() > 2000) throw ApiException.invalid("mo_ta", "Nhập mô tả từ 1 đến 2000 ký tự.");
        return value.trim();
    }
    private List<String> parsePhotos(Object value) {
        return value == null ? List.of() : Arrays.asList(json.readValue(value.toString(), String[].class));
    }
    private Map<String,Object> photos(Map<String,Object> row) {
        var copy = new LinkedHashMap<>(row);
        copy.put("anh", parsePhotos(row.get("anh")));
        return copy;
    }
    private Map<String,Object> detail(Map<String,Object> claim) {
        long id = number(claim.get("id"));
        return Map.of("khieu_nai", photos(claim), "dong", repo.items(id), "lich_su", repo.events(id).stream().map(this::photos).toList());
    }
    private Map<String,Object> own(long id, long user) {
        return repo.own(id,user).orElseThrow(() -> ApiException.notFound("Không có khiếu nại này."));
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> mine(String email) { return repo.mine(user(email)).stream().map(this::photos).toList(); }

    @Transactional(readOnly = true)
    public Map<String,Object> customerDetail(long id, String email) { return detail(own(id,user(email))); }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> all() { return repo.all(users.shopId()).stream().map(this::photos).toList(); }

    @Transactional(readOnly = true)
    public Map<String,Object> shopDetail(long id) {
        return detail(repo.shop(id,users.shopId()).orElseThrow(() -> ApiException.notFound("Không có khiếu nại này.")));
    }

    private static final Set<String> CLOSED_NO_DELIVERY = Set.of("cancelled", "rejected", "delivery_failed");

    /** Thông tin thời hạn và điều kiện khiếu nại cho màn chi tiết đơn của khách, dùng chung nguồn với /api/khieu-nai. */
    @Transactional(readOnly = true)
    public Map<String,Object> thongTinChoDon(long orderId, long userId) {
        var order = repo.ownOrder(orderId, userId).orElseThrow(() -> ApiException.notFound("Không có đơn hàng này."));
        return buildOrderComplaintInfo(order, repo.orderItems(orderId), repo.byOrder(orderId, userId));
    }

    static Map<String,Object> buildOrderComplaintInfo(Map<String,Object> order, List<Map<String,Object>> items, List<Map<String,Object>> submitted) {
        String status = Objects.toString(order.get("trang_thai"), "");
        Integer hours = order.get("so_gio") instanceof Number n ? n.intValue() : null;
        String deliveredAt = order.get("giao_thanh_cong_luc") == null ? null : order.get("giao_thanh_cong_luc").toString();
        String deadline = order.get("han_khieu_nai") == null ? null : order.get("han_khieu_nai").toString();
        String serverNow = order.get("hien_tai_luc") == null ? null : order.get("hien_tai_luc").toString();
        boolean inWindow = yes(order.get("du_dieu_kien"));
        boolean hasClaimableItem = items != null && items.stream().anyMatch(d -> !yes(d.get("da_khieu_nai")));

        String windowState;
        String reason;
        boolean eligible = false;
        String outDeliveredAt = deliveredAt;
        String outDeadline = deadline;

        if (CLOSED_NO_DELIVERY.contains(status)) {
            windowState = "KHONG_AP_DUNG";
            reason = "Đơn hàng chưa từng giao thành công nên chưa đủ điều kiện khiếu nại sau nhận hàng.";
            outDeliveredAt = null;
            outDeadline = null;
        } else if (!"delivered".equals(status) && !"completed".equals(status)) {
            windowState = "CHUA_GIAO";
            reason = hours != null && hours >= 0
                    ? "Bạn có thể gửi khiếu nại trong vòng " + hours + " giờ kể từ khi đơn được giao thành công."
                    : "Chưa xác định được thời hạn khiếu nại.";
            outDeliveredAt = null;
            outDeadline = null;
        } else if (deliveredAt == null || deadline == null || hours == null) {
            windowState = "CHUA_XAC_DINH";
            reason = "Chưa xác định được thời hạn khiếu nại do thiếu mốc thời gian giao hàng thành công.";
            outDeliveredAt = null;
            outDeadline = null;
        } else if (!inWindow) {
            windowState = "HET_HAN";
            reason = "Đã hết thời hạn gửi khiếu nại mới.";
        } else if (!hasClaimableItem) {
            windowState = "DA_CO_KHIEU_NAI";
            reason = "Hàng trong đơn đã có khiếu nại đang xử lý hoặc đã được bồi thường, không thể gửi thêm khiếu nại mới.";
        } else {
            windowState = "CON_HAN";
            reason = "Thời hạn được tính từ khi giao thành công.";
            eligible = true;
        }

        var out = new LinkedHashMap<String,Object>();
        out.put("so_gio", hours);
        out.put("giao_thanh_cong_luc", outDeliveredAt);
        out.put("han_khieu_nai", outDeadline);
        out.put("hien_tai_luc", serverNow);
        out.put("trong_thoi_han", inWindow && outDeliveredAt != null && outDeadline != null);
        out.put("du_dieu_kien", eligible);
        out.put("trang_thai_thoi_han", windowState);
        out.put("ly_do", reason);
        out.put("da_gui", submitted == null ? List.of() : submitted);
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String,Object> eligible(String email) {
        var orders = repo.orders(user(email)).stream().filter(o -> yes(o.get("du_dieu_kien"))).map(o -> {
            var result = new LinkedHashMap<>(o);
            result.put("dong",repo.orderItems(number(o.get("don_id"))));
            return (Map<String,Object>)result;
        }).filter(o -> ((List<?>)o.get("dong")).stream().anyMatch(d -> !yes(((Map<?,?>)d).get("da_khieu_nai")))).toList();
        return Map.of("don_hang",orders,"ly_do",repo.reasons());
    }

    private List<String> validatePhotos(List<String> photos, long user) {
        if (photos == null) return List.of();
        if (photos.size() > 5 || new HashSet<>(photos).size() != photos.size()) throw ApiException.invalid("anh", "Chọn tối đa 5 ảnh khác nhau.");
        String prefix = "/uploads/khieu-nai/" + user + "/";
        for (String photo : photos) {
            if (photo == null || !photo.startsWith(prefix)
                    || !photo.substring(prefix.length()).matches("[a-fA-F0-9-]{36}\\.(jpg|png|webp)")
                    || !Files.isRegularFile(Path.of(photo.substring(1)))) {
                throw ApiException.invalid("anh", "Chỉ dùng ảnh khiếu nại đã tải lên bằng tài khoản của bạn.");
            }
        }
        return List.copyOf(photos);
    }

    public long create(TaoKhieuNaiRequest form, String email) {
        if (form == null || form.don_id() == null || form.dong() == null || form.dong().isEmpty() || form.dong().size() > 100) throw ApiException.invalid("dong", "Chọn đơn và ít nhất một dòng hàng.");
        long user = user(email);
        String note = description(form.mo_ta());
        var photos = validatePhotos(form.anh(),user);
        if (repo.reasons().stream().noneMatch(r -> Objects.equals(r.get("ma"),form.ly_do()))) throw ApiException.invalid("ly_do", "Chọn lý do khiếu nại hợp lệ.");
        if (List.of("damaged","spoiled").contains(form.ly_do()) && photos.isEmpty()) throw ApiException.invalid("anh", "Hàng hỏng hoặc thối cần ít nhất một ảnh minh chứng.");
        repo.lockOrder(form.don_id(),user);
        repo.lockItems(form.don_id());
        var order = repo.ownOrder(form.don_id(),user).orElseThrow(() -> ApiException.notFound("Không có đơn hàng này."));
        if (!yes(order.get("du_dieu_kien"))) throw ApiException.conflict(null, "Đơn chưa được giao hoặc đã hết thời hạn khiếu nại.");
        var items = repo.orderItems(form.don_id());
        var seen = new HashSet<Long>();
        for (var d : form.dong()) {
            if (d == null || d.dong_don_id() == null || !seen.add(d.dong_don_id()) || d.so_luong() == null
                    || d.so_luong().compareTo(BigDecimal.ONE) < 0 || d.so_luong().stripTrailingZeros().scale() > 0) throw ApiException.invalid("dong", "Số lượng phải là số nguyên dương, mỗi dòng chỉ chọn một lần.");
            var item = items.stream().filter(i -> number(i.get("dong_don_id")) == d.dong_don_id()).findFirst()
                    .orElseThrow(() -> ApiException.invalid("dong", "Dòng hàng không thuộc đơn đã chọn."));
            if (d.so_luong().compareTo(BigDecimal.valueOf(number(item.get("da_mua")))) > 0) throw ApiException.invalid("dong", "Số lượng khiếu nại vượt số đã mua.");
            if (yes(item.get("da_khieu_nai"))) throw ApiException.conflict(null, "Dòng hàng đã có khiếu nại đang xử lý hoặc đã được bồi thường.");
        }
        long id;
        try {
            id = repo.create(form.don_id(),user,form.ly_do(),note,json.writeValueAsString(photos));
            for (var d : form.dong()) repo.item(id,d.dong_don_id(),d.so_luong().intValueExact());
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict(null, "Dòng hàng vừa được gửi khiếu nại. Hãy tải lại danh sách.");
        } catch (DataAccessException e) {
            if (Objects.toString(e.getMostSpecificCause().getMessage(),"").contains("COMPLAINT_NOT_ELIGIBLE")) throw ApiException.conflict(null, "Đơn đã hết thời hạn khiếu nại.");
            throw e;
        }
        repo.event(id,user,"submitted",note,json.writeValueAsString(photos));
        notifyShop(id,form.don_id(),"Khách gửi khiếu nại cho đơn " + order.get("ma_don"));
        return id;
    }

    private Map<String,Object> lockOwn(long id, long user) {
        var claim = own(id,user);
        repo.lockOrder(number(claim.get("don_id")),user);
        repo.lockClaim(id);
        return own(id,user);
    }
    private void moved(long id, String from, String to) {
        if (repo.move(id,from,to) != 1) throw ApiException.conflict(null, "Khiếu nại đã thay đổi, vui lòng tải lại.");
    }
    public void supplement(long id, BoSungKhieuNaiRequest form, String email) {
        if (form == null) throw ApiException.invalid("mo_ta", "Nhập nội dung bổ sung.");
        String note = description(form.mo_ta());
        long user = user(email);
        var photos = validatePhotos(form.anh(),user);
        var claim = lockOwn(id,user);
        if (!"awaiting_customer".equals(claim.get("trang_thai"))) throw ApiException.conflict(null, "Shop chưa yêu cầu bổ sung hoặc khiếu nại đã chuyển bước.");
        moved(id,"awaiting_customer","reviewing");
        repo.event(id,user,"supplement",note,json.writeValueAsString(photos));
        notifyShop(id,number(claim.get("don_id")),"Khách đã bổ sung khiếu nại #" + id);
    }
    public void withdraw(long id, String email) {
        long user = user(email);
        var claim = lockOwn(id,user);
        String state = claim.get("trang_thai").toString();
        if (!List.of("submitted","reviewing","awaiting_customer").contains(state)) throw ApiException.conflict(null, "Không thể rút khiếu nại đang bồi thường hoặc đã kết thúc.");
        moved(id,state,"withdrawn");
        repo.event(id,user,"withdrawn","Khách rút khiếu nại.",null);
        notifyShop(id,number(claim.get("don_id")),"Khách đã rút khiếu nại #" + id);
    }
    public void process(long id, String action, String text, String email) {
        long actor = user(email), shop = users.shopId();
        var claim = repo.shop(id,shop).orElseThrow(() -> ApiException.notFound("Không có khiếu nại này."));
        repo.lockShopOrder(number(claim.get("don_id")),shop);
        repo.lockClaim(id);
        claim = repo.shop(id,shop).orElseThrow();
        String state = claim.get("trang_thai").toString();
        String note, type;
        switch (action) {
            case "tiep-nhan" -> {
                if (!"submitted".equals(state)) throw ApiException.conflict(null, "Chỉ tiếp nhận khiếu nại mới gửi.");
                moved(id,state,"reviewing"); note = "Shop đã tiếp nhận khiếu nại."; type = "response";
            }
            case "yeu-cau-bo-sung" -> {
                note = description(text);
                if (!"reviewing".equals(state)) throw ApiException.conflict(null, "Chỉ yêu cầu bổ sung khi đang xem xét.");
                moved(id,state,"awaiting_customer"); type = "response";
            }
            case "tu-choi" -> {
                note = description(text);
                if (repo.reject(id,note,actor) != 1) throw ApiException.conflict(null, "Không thể từ chối khiếu nại đang bồi thường hoặc đã kết thúc.");
                type = "rejected";
            }
            default -> throw ApiException.invalid(null, "Thao tác không hợp lệ.");
        }
        repo.event(id,actor,type,note,null);
        notices.gui(number(claim.get("khach_id")),"order_status","Cập nhật khiếu nại #" + id,note,payload(id,number(claim.get("don_id"))));
    }
    private String payload(long id, long order) { return "{\"order_id\":" + order + ",\"complaint_id\":" + id + "}"; }
    private void notifyShop(long id, long order, String note) {
        notices.guiChoVaiTro("shop_owner","order_status","Khiếu nại #" + id,note,payload(id,order));
    }

    // shortcut: ảnh form bị hủy còn trên đĩa; thêm dọn tệp chưa gắn khi triển khai lâu dài.
    public String upload(MultipartFile file, String email) {
        if (file == null || file.isEmpty() || file.getSize() > 5L * 1024 * 1024) throw ApiException.invalid("file", "Ảnh phải có nội dung và không vượt quá 5 MB.");
        long user = user(email);
        try {
            byte[] bytes = file.getBytes();
            String type = Objects.toString(file.getContentType(),"");
            boolean valid = switch (type) {
                case "image/jpeg" -> bytes.length >= 3 && (bytes[0]&255) == 255 && (bytes[1]&255) == 216 && (bytes[2]&255) == 255;
                case "image/png" -> bytes.length >= 8 && Arrays.equals(Arrays.copyOf(bytes,8),new byte[]{(byte)137,80,78,71,13,10,26,10});
                case "image/webp" -> bytes.length >= 12 && new String(bytes,0,4,java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF") && new String(bytes,8,4,java.nio.charset.StandardCharsets.US_ASCII).equals("WEBP");
                default -> false;
            };
            if (!valid) throw ApiException.invalid("file", "Chỉ nhận ảnh JPG, PNG, WEBP có nội dung đúng định dạng.");
            return ImageStorage.luuKhieuNai(file,user);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
