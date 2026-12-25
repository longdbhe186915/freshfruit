package com.group6.freshfruit.service.catalog;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.catalog.PriceHistoryDto;
import com.group6.freshfruit.dto.promotion.Promotion;
import com.group6.freshfruit.dto.promotion.PromotionRequest;
import com.group6.freshfruit.dto.catalog.WeightUnitDto;
import com.group6.freshfruit.dto.catalog.ProductVariantDto;
import com.group6.freshfruit.entity.catalog.ProductVariant;
import com.group6.freshfruit.entity.catalog.WeightUnit;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.inventory.CostCeilingRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.catalog.WeightUnitRepository;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc biến thể và giá: biến thể không trùng, SKU tự sinh, giá chỉ thêm dòng mới.
 * LUỒNG: shop-owner/bien-the.js -> ProductVariantController -> ProductVariantService -> các repository.
 */
@Service
@Transactional
public class ProductVariantService {

    /** Không còn bán theo gam: gói nhỏ ghi bằng kg (0,5 kg). Biến thể gam đã có vẫn chạy bình thường. */
    private static final String GRAM = "g";

    private final ProductVariantRepository variants;
    private final VariantPriceRepository prices;
    private final ProductRepository products;
    private final WeightUnitRepository units;
    private final CartRepository cart;
    private final CostCeilingRepository ceilings;
    private final UserRepository people;
    private final PromotionPricing pricing;

    ProductVariantService(ProductVariantRepository variants, VariantPriceRepository prices, ProductRepository products,
                   WeightUnitRepository units, CartRepository cart, CostCeilingRepository ceilings, UserRepository people,
                   PromotionPricing pricing) {
        this.pricing = pricing;
        this.ceilings = ceilings;
        this.people = people;
        this.cart = cart;
        this.variants = variants;
        this.prices = prices;
        this.products = products;
        this.units = units;
    }

    /** Biến thể kèm giá, tồn, giá vốn tối đa; lịch khuyến mãi và cảnh báo sắp hết hạn chỉ tính cho chủ shop. */
    @Transactional(readOnly = true)
    public List<ProductVariantDto> list(Long productId, boolean owner, String email) {
        // Chỉ lấy biến thể của cửa hàng người đăng nhập.
        long shop = requireShop(email);
        var rows = variants.forShop(shop, productId);
        if (rows.isEmpty()) return List.of();
        var ids = rows.stream().map(ProductVariant::getId).toList();
        // Tồn, số lần sử dụng, giá, giá vốn tối đa đều lấy một lượt cho cả danh sách.
        var available = cart.availableByVariantIds(ids);
        var usage = variants.usageCounts(ids).stream().collect(Collectors.toMap(
                ProductVariantRepository.UsageRow::getVariantId,
                ProductVariantRepository.UsageRow::getUsageCount));
        var priceRows = prices.currentPrices(ids).stream()
                .collect(Collectors.toMap(VariantPriceRepository.CurrentPriceRow::getVariantId, row -> row));
        var ceilingOf = ceilings.byVariant(shop);
        var today = LocalDate.ofInstant(pricing.now(), TimeUtil.VN);
        // Hạn dùng không sau mốc này thì đánh dấu sắp hết hạn; nhân viên không lấy lô nên không có cờ.
        var threshold = owner ? today.plusDays(variants.expiryWarningDays(shop)) : today;
        Map<Long, List<ProductVariantRepository.SellableLot>> lots = owner
                ? variants.sellableLots(ids, today).stream()
                        .collect(Collectors.groupingBy(ProductVariantRepository.SellableLot::getVariantId))
                : Map.of();
        return rows.stream().map(v -> {
            var price = priceRows.get(v.getId());
            var expiry = StorefrontStock.variant(lots.getOrDefault(v.getId(), List.of())).expiry();
            return new ProductVariantDto(v.getId(), v.getSku(), v.getQuantity(), v.getUnit().getCode(),
                    price == null ? null : price.getPrice(), v.isOnSale(), BigDecimal.valueOf(available.getOrDefault(v.getId(), 0L)),
                    usage.getOrDefault(v.getId(), 0L) > 0, v.getProduct().getId(), v.getProduct().getName(), ceilingOf.get(v.getId()),
                    !owner || price == null ? null : pricing.schedule(price.getPromotion()), expiry,
                    expiry != null && !expiry.isAfter(threshold));
        }).toList();
    }

    /** Đơn vị cân đang dùng, trừ gam. */
    @Transactional(readOnly = true)
    public List<WeightUnitDto> units() {
        return units.findByActiveTrueOrderById().stream().filter(u -> !GRAM.equals(u.getCode()))
                .map(u -> new WeightUnitDto(u.getCode(), u.getName(), u.getFactorToKg())).toList();
    }

    /** SKU = FF-<mã sản phẩm>-<số thứ tự>, đặt một lần và không đổi (trigger DB cũng chặn). */
    public Long create(Long productId, BigDecimal quantity, String unitCode, BigDecimal price, String email) {
        var product = products.findById(productId == null ? 0L : productId)
                .orElseThrow(() -> ApiException.notFound("Không có sản phẩm này."));
        checkSpec(product.getId(), quantity, unitCode, null);
        var variant = new ProductVariant();
        variant.setProduct(product);
        variant.setSku("FF-%03d-%02d".formatted(product.getId(), variants.countByProduct_Id(product.getId()) + 1));
        variant.setQuantity(quantity);
        variant.setUnit(unit(unitCode));
        // Biến thể mới chưa bán: chủ shop bấm "Mở lại" khi đã có hàng và giá.
        variant.setStatusCode("stopped");
        Long id = variants.save(variant).getId();
        if (price != null) prices.add(id, price, email);
        return id;
    }

    /** Sửa số lượng, đơn vị, giá; biến thể đã phát sinh thì từ chối. */
    public void update(Long id, BigDecimal quantity, String unitCode, BigDecimal price, String email) {
        var variant = find(id);
        // Đã có phiếu kho hoặc đơn mà đổi quy cách thì lịch sử bị sai.
        if (variants.usageCount(id) > 0) {
            throw ApiException.conflict("so_luong", "Biến thể đã phát sinh, không đổi được số lượng và đơn vị.");
        }
        checkSpec(variant.getProduct().getId(), quantity, unitCode, id);
        variant.setQuantity(quantity);
        variant.setUnit(unit(unitCode));
        if (price != null) {
            checkPriceFloor(variant, price);
            // Đổi giá là thêm dòng giá mới, giá cũ giữ nguyên để xem lịch sử.
            prices.add(id, price, email);
        }
    }

    /** Đặt lịch giảm giá: không đè lịch đang chạy, không trùng lịch cùng sản phẩm, phải còn hàng. */
    public void setPromotion(long id, PromotionRequest form, String email) {
        // 1. Khóa cửa hàng, rồi khóa biến thể.
        long shop = lockShop(email);
        var row = lockVariant(shop, id);
        var previous = pricing.schedule(row.getPromotion());
        // 2. Phiên bản màn hình gửi lên phải khớp DB, không thì người khác đã sửa.
        if (!Objects.equals(previous == null ? null : previous.phien_ban(), form.phien_ban())) throw changed();
        var now = pricing.now();
        // 3. Lịch đang chạy không được sửa; biến thể phải có giá.
        if (previous != null && previous.active(now))
            throw ApiException.conflict(null, "Khuyến mãi đã bắt đầu. Chỉ có thể kết thúc sớm.");
        if (row.getPrice() == null) throw ApiException.conflict("gia", "Quy cách chưa có giá bán.");
        // 4. Lịch cũ đã kết thúc thì chuyển vào lịch sử; chưa bắt đầu thì ghi đè, giữ mã chiến dịch.
        boolean replaceEnded = previous != null && !now.isBefore(previous.end());
        Long previousId = previous == null || replaceEnded ? null : previous.chien_dich_id();
        var sale = form.schedule(previousId);
        sale.validate(row.getPrice(), now);
        // 5. Không trùng thời gian với lịch khác của cùng sản phẩm, kể cả biến thể khác.
        for (var other : prices.schedules(shop)) {
            if (other.getProductId().equals(row.getProductId())
                    && !other.getSettingKey().equals("promotion_variant_" + id)
                    && pricing.schedule(other.getPromotion()).overlaps(sale.bat_dau(), sale.ket_thuc()))
                throw ApiException.conflict(null, "Sản phẩm đã có khuyến mãi trong khoảng này.");
        }
        // 6. Phải còn ít nhất một gói bán được.
        var lots = variants.sellableLots(List.of(id), LocalDate.ofInstant(now, TimeUtil.VN));
        if (StorefrontStock.variant(lots).quantity() < 1)
            throw ApiException.conflict(null, "Quy cách này không còn hàng đủ bán. Vui lòng tải lại danh sách.");
        // 7. Qua hết kiểm tra mới ghi.
        if (replaceEnded && prices.archivePromotion(shop, id) != 1) throw changed();
        savePromotion(shop, id, sale);
    }

    /** Xóa lịch giảm giá chưa bắt đầu. */
    public void removePromotion(long id, String version, String email) {
        long shop = lockShop(email);
        var sale = requirePromotion(shop, id, version);
        // Chỉ xóa được khi chưa tới giờ bắt đầu.
        if (!pricing.now().isBefore(sale.start()))
            throw ApiException.conflict(null, "Không thể xóa lịch đã bắt đầu. Tải lại để kết thúc sớm nếu còn hiệu lực.");
        if (prices.removePromotion(shop, id) != 1) throw changed();
    }

    /** Kết thúc sớm khuyến mãi đang chạy. */
    public void endPromotion(long id, String version, String email) {
        long shop = lockShop(email);
        var sale = requirePromotion(shop, id, version);
        savePromotion(shop, id, sale.endEarly(pricing.now()));
    }

    /** Khóa dòng cửa hàng để hai yêu cầu khuyến mãi không chạy chồng nhau. */
    private long lockShop(String email) {
        return prices.lockShop(email).orElseThrow(() -> ApiException.notFound("Không xác định được cửa hàng."));
    }

    /** Id cửa hàng của người đang đăng nhập. */
    private long requireShop(String email) {
        return people.shopIdOf(email).orElseThrow(() -> ApiException.notFound("Không xác định được cửa hàng."));
    }

    /** Khóa và đọc giá, lịch giảm của biến thể; không thuộc cửa hàng thì báo lỗi. */
    private VariantPriceRepository.CurrentPriceRow lockVariant(long shop, long id) {
        return prices.lockPromotion(shop, id).orElseThrow(() -> ApiException.notFound("Không có biến thể này."));
    }

    /** Lấy lịch giảm và so phiên bản, để không ghi đè thay đổi của người khác. */
    private Promotion requirePromotion(long shop, long id, String version) {
        var sale = pricing.schedule(lockVariant(shop, id).getPromotion());
        if (sale == null || !sale.phien_ban().equals(version)) throw changed();
        return sale;
    }

    /** Lưu lịch giảm dạng JSON, tối đa 1000 ký tự. */
    private void savePromotion(long shop, long id, Promotion sale) {
        String json = pricing.encode(sale);
        if (json.length() > 1000) throw ApiException.invalid("ten", "Tên quá dài để lưu lịch. Vui lòng rút gọn.");
        if (prices.savePromotion(shop, id, json) == 0) throw changed();
    }

    /** Lỗi dùng chung khi lịch đã bị thay đổi. */
    private static ApiException changed() {
        return ApiException.conflict(null, "Lịch khuyến mãi đã thay đổi. Vui lòng tải lại danh sách.");
    }

    /** Mở bán hoặc ngừng bán biến thể. */
    public void setSelling(Long id, boolean selling) {
        var variant = find(id);
        variant.setStatusCode(selling ? "on_sale" : "stopped");
        // Tắt biến thể cuối cùng thì sản phẩm cũng ngừng bán, cùng quy tắc với ProductService.setSelling. Bật lại thì chủ shop tự mở bán sản phẩm.
        var product = variant.getProduct();
        if (!selling && product.isOnSale() && variants.countByProduct_IdAndStatusCode(product.getId(), "on_sale") == 0) {
            product.setStatusCode("off_sale");
        }
    }

    /** Giá vốn tối đa mỗi kg của biến thể (màn hình đổi sang đơn vị của biến thể); null là bỏ. Chỉ dùng để cảnh báo khi duyệt đơn. */
    public void setCostCeiling(Long variantId, BigDecimal vnd) {
        find(variantId);
        long shopId = people.shopId();
        // Không cho đặt cho biến thể của cửa hàng khác.
        if (ceilings.variantShop(variantId).filter(s -> s == shopId).isEmpty()) throw ApiException.notFound("Không có biến thể này.");
        ceilings.save(shopId, variantId, vnd);
    }

    // shortcut: chỉ so với giá vốn tối đa chủ shop đã đặt, chưa so với giá nhập từng lô; đặt giá vốn tối đa ở nút riêng không kiểm lại giá bán hiện có.
    public void setPrice(Long variantId, BigDecimal price, String email) {
        checkPriceFloor(find(variantId), price);
        prices.add(variantId, price, email);
    }

    /** Giá bán cả biến thể không thấp hơn giá vốn tối đa mỗi kg × kg của biến thể (làm tròn đồng). Chưa đặt giá vốn tối đa thì không chặn. */
    private void checkPriceFloor(ProductVariant variant, BigDecimal price) {
        var ceiling = ceilings.byVariant(people.shopId()).get(variant.getId());
        if (ceiling == null) return;
        var min = ceiling.multiply(variant.getQuantity()).multiply(variant.getUnit().getFactorToKg()).setScale(0, RoundingMode.HALF_UP);
        if (price.compareTo(min) < 0) {
            throw ApiException.conflict("gia", "Giá bán thấp hơn giá vốn tối đa (%s đ mỗi kg), giá thấp nhất cho biến thể này là %s đ."
                    .formatted(ceiling.stripTrailingZeros().toPlainString(), min.toPlainString()));
        }
    }

    /** Lịch sử đổi giá của các biến thể thuộc sản phẩm. */
    @Transactional(readOnly = true)
    public List<PriceHistoryDto> priceHistory(Long productId) {
        return prices.history(productId).stream()
                .map(r -> new PriceHistoryDto(r.getThoiDiem(), r.getSku(), r.getNguoiDoi(), r.getGiaCu(), r.getGiaMoi()))
                .toList();
    }

    /** Báo lỗi nếu sản phẩm đã có biến thể cùng số lượng và đơn vị. */
    private void checkSpec(Long productId, BigDecimal quantity, String unitCode, Long exceptId) {
        // compareTo để 1 và 1.0 tính là bằng nhau; khi sửa thì bỏ qua chính nó.
        boolean duplicated = variants.findByProduct_IdOrderById(productId).stream()
                .anyMatch(v -> v.getQuantity().compareTo(quantity) == 0 && v.getUnit().getCode().equals(unitCode)
                        && !v.getId().equals(exceptId));
        if (duplicated) throw ApiException.conflict("so_luong", "Sản phẩm đã có biến thể trùng số lượng và đơn vị.");
    }

    /** Tìm đơn vị cân theo mã; không cho dùng gam. */
    private WeightUnit unit(String code) {
        if (GRAM.equals(code)) throw ApiException.invalid("don_vi", "Không bán theo gam, hãy dùng kg (ví dụ 0,5 kg).");
        return units.findByCode(code).orElseThrow(() -> ApiException.invalid("don_vi", "Đơn vị cân không hợp lệ."));
    }

    /** Tìm biến thể theo id, không có thì báo lỗi. */
    private ProductVariant find(Long id) {
        return variants.findById(id).orElseThrow(() -> ApiException.notFound("Không có biến thể này."));
    }
}
