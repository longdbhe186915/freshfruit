package com.group6.freshfruit.service.promotion;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.promotion.Promotion;
import com.group6.freshfruit.dto.promotion.PromotionEventRequest;
import com.group6.freshfruit.dto.promotion.PromotionEventRequest.Item;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository.CurrentPriceRow;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.catalog.StorefrontStock;

@Service
@Transactional
public class PromotionEventService {
    private static final String PREFIX = "promotion_event_";
    private final UserRepository users;
    private final ProductVariantRepository variants;
    private final VariantPriceRepository prices;
    private final PromotionPricing pricing;

    PromotionEventService(UserRepository users, ProductVariantRepository variants,
                          VariantPriceRepository prices, PromotionPricing pricing) {
        this.users = users;
        this.variants = variants;
        this.prices = prices;
        this.pricing = pricing;
    }

    public record Option(long id, long san_pham_id, String ten, String sku, String quy_cach,
                         BigDecimal gia_goc, BigDecimal gia_dang_ban, LocalDate han_gan_nhat, boolean sap_het_han) {}
    public record Event(String id, String ten, LocalDateTime bat_dau, LocalDateTime ket_thuc,
                        LocalDateTime ket_thuc_du_kien, BigDecimal so_tien_giam, String phien_ban, List<Item> bien_the) {}
    public record Page(List<Option> bien_the, List<Event> su_kien) {}

    private record Line(String key, long product, long sku, Promotion sale) {
        String eventId() {
            return key.startsWith(PREFIX) ? key.substring(PREFIX.length(), key.lastIndexOf('_')) : key;
        }
    }

    @Transactional(readOnly = true)
    public Page list(String email) {
        long shop = users.shopIdOf(email).orElseThrow(() -> ApiException.notFound("Không xác định được cửa hàng."));
        var events = schedules(shop).entrySet().stream().map(entry -> {
            var lines = entry.getValue();
            var sale = lines.getFirst().sale();
            return new Event(entry.getKey(), sale.ten(), sale.bat_dau(), sale.ket_thuc(), sale.ket_thuc_du_kien(),
                    sale.so_tien_giam_chung() == null ? sale.so_tien_giam() : sale.so_tien_giam_chung(),
                    sale.phien_ban(), lines.stream().map(l -> new Item(l.sku(), l.sale().so_tien_giam())).toList());
        }).toList();
        return new Page(catalog(shop, pricing.now()), events);
    }

    private List<Option> catalog(long shop, Instant now) {
        var rows = variants.forShop(shop, null);
        if (rows.isEmpty()) return List.of();
        var ids = rows.stream().map(v -> v.getId()).toList();
        var today = LocalDate.ofInstant(now, TimeUtil.VN);
        var threshold = today.plusDays(variants.expiryWarningDays(shop));
        var lots = variants.sellableLots(ids, today).stream()
                .collect(Collectors.groupingBy(ProductVariantRepository.SellableLot::getVariantId));
        var current = prices.currentPrices(ids).stream()
                .collect(Collectors.toMap(CurrentPriceRow::getVariantId, Function.identity()));
        return rows.stream().map(v -> {
            var p = v.getProduct();
            var row = current.get(v.getId());
            var base = row == null ? null : row.getPrice();
            boolean visible = p.getCategory().isVisible() && p.isOnSale() && v.isOnSale() && base != null;
            var expiry = visible ? StorefrontStock.variant(lots.getOrDefault(v.getId(), List.of())).expiry() : null;
            return new Option(v.getId(), p.getId(), p.getName(), v.getSku(),
                    v.getQuantity().stripTrailingZeros().toPlainString() + " " + v.getUnit().getCode(), base,
                    visible ? pricing.quote(base, row.getPromotion(), now).amount() : null,
                    expiry, expiry != null && !expiry.isAfter(threshold));
        }).toList();
    }

    private Map<String, List<Line>> schedules(long shop) {
        return prices.schedules(shop).stream()
                .map(r -> new Line(r.getSettingKey(), r.getProductId(), r.getVariantId(), pricing.schedule(r.getPromotion())))
                .collect(Collectors.groupingBy(Line::eventId, LinkedHashMap::new, Collectors.toList()));
    }

    private long lock(String email) {
        return prices.lockShop(email).orElseThrow(() -> ApiException.notFound("Không xác định được cửa hàng."));
    }

    private List<Line> editable(Map<String, List<Line>> events, String id, String version, Instant now) {
        var lines = events.get(id);
        if (lines == null) throw ApiException.notFound("Không tìm thấy sự kiện.");
        if (id.startsWith("promotion_history_") || lines.stream().anyMatch(l -> !now.isBefore(l.sale().end())))
            throw ApiException.conflict(null, "Sự kiện đã kết thúc, không thể thay đổi.");
        if (lines.stream().anyMatch(l -> !l.sale().phien_ban().equals(version))) throw changed();
        return lines;
    }

    private static void checkOverlap(Map<String, List<Line>> events, String self, Set<Long> products,
                                     LocalDateTime from, LocalDateTime until) {
        for (var entry : events.entrySet()) {
            if (entry.getKey().equals(self)) continue;
            for (var line : entry.getValue()) {
                if (products.contains(line.product()) && line.sale().overlaps(from, until))
                    throw ApiException.conflict(null, "Sản phẩm đã có khuyến mãi trong khoảng này. Vui lòng chọn lại thời gian.");
            }
        }
    }

    public String save(String email, String id, PromotionEventRequest form) {
        long shop = lock(email);
        var events = schedules(shop);
        var now = pricing.now();
        List<Line> old = id == null ? List.of() : editable(events, id, form.phien_ban(), now);
        if (!old.isEmpty() && old.getFirst().sale().active(now))
            throw ApiException.conflict(null, "Sự kiện đang diễn ra chỉ được sửa thời gian.");
        var options = catalog(shop, now).stream().collect(Collectors.toMap(Option::id, Function.identity()));
        var products = new HashSet<Long>();
        var values = new LinkedHashMap<Long, String>();
        String version = UUID.randomUUID().toString();
        for (var item : form.bien_the()) {
            var v = options.get(item.id());
            if (v == null) throw ApiException.notFound("Biến thể không thuộc cửa hàng.");
            if (values.containsKey(v.id())) throw ApiException.invalid(null, "Một biến thể chỉ được chọn một lần.");
            if (v.han_gan_nhat() == null || v.gia_goc() == null || v.gia_goc().signum() <= 0)
                throw ApiException.conflict(null, v.ten() + " " + v.quy_cach() + " không còn đủ điều kiện bán.");
            products.add(v.san_pham_id());
            var amount = item.so_tien_giam() == null ? form.so_tien_giam() : item.so_tien_giam();
            var sale = new Promotion(amount, form.bat_dau(), form.ket_thuc(), null, form.ten(), version, null, form.so_tien_giam());
            sale.validate(v.gia_goc(), now);
            values.put(v.id(), encode(sale));
        }
        checkOverlap(events, id, products, form.bat_dau(), form.ket_thuc());
        // Lần sửa lịch đơn cũ chuyển sang khóa nhóm, không đụng tới lịch đã lưu trữ.
        String eventId = id == null || id.startsWith("promotion_variant_") ? UUID.randomUUID().toString() : id;
        deleteLines(shop, old);
        values.forEach((sku, value) -> {
            if (prices.insertEventLine(shop, PREFIX + eventId + "_" + sku, value) != 1) throw changed();
        });
        return eventId;
    }

    public void reschedule(String email, String id, PromotionEventRequest.Window form) {
        long shop = lock(email);
        var events = schedules(shop);
        var now = pricing.now();
        var lines = editable(events, id, form.phien_ban(), now);
        if (!lines.getFirst().sale().active(now))
            throw ApiException.conflict(null, "Sự kiện chưa bắt đầu. Vui lòng mở lại biểu mẫu chỉnh sửa.");
        var local = LocalDateTime.ofInstant(now, TimeUtil.VN);
        if (form.bat_dau().isAfter(local) || !form.ket_thuc().isAfter(local))
            throw ApiException.invalid(null, "Sau khi sửa, sự kiện phải vẫn đang diễn ra.");
        checkOverlap(events, id, lines.stream().map(Line::product).collect(Collectors.toSet()), form.bat_dau(), form.ket_thuc());
        var version = UUID.randomUUID().toString();
        for (var line : lines) {
            var old = line.sale();
            update(shop, line, new Promotion(old.so_tien_giam(), form.bat_dau(), form.ket_thuc(),
                    old.chien_dich_id(), old.ten(), version, null, old.so_tien_giam_chung()));
        }
    }

    public void finish(String email, String id, String version) {
        long shop = lock(email);
        var events = schedules(shop);
        var now = pricing.now();
        var next = UUID.randomUUID().toString();
        for (var line : editable(events, id, version, now)) update(shop, line, line.sale().endEarly(now, next));
    }

    public void remove(String email, String id, String version) {
        long shop = lock(email);
        var events = schedules(shop);
        var now = pricing.now();
        var lines = editable(events, id, version, now);
        if (!now.isBefore(lines.getFirst().sale().start()))
            throw ApiException.conflict(null, "Không được xóa sự kiện đã bắt đầu.");
        deleteLines(shop, lines);
    }

    private void deleteLines(long shop, List<Line> lines) {
        for (var line : lines) if (prices.deleteEventLine(shop, line.key()) != 1) throw changed();
    }

    private void update(long shop, Line line, Promotion sale) {
        if (prices.updateEventLine(shop, line.key(), encode(sale)) != 1) throw changed();
    }

    private String encode(Promotion sale) {
        var value = pricing.encode(sale);
        if (value.length() > 1000) throw ApiException.invalid("ten", "Tên sự kiện quá dài để lưu.");
        return value;
    }

    private static ApiException changed() {
        return ApiException.conflict(null, "Sự kiện đã thay đổi. Vui lòng tải lại danh sách.");
    }
}
