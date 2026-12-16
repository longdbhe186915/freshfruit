package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.PriceHistoryDto;
import com.group6.freshfruit.dto.PromotionRequest;
import com.group6.freshfruit.dto.WeightUnitDto;
import com.group6.freshfruit.dto.ProductVariantDto;
import com.group6.freshfruit.entity.ProductVariant;
import com.group6.freshfruit.entity.WeightUnit;
import com.group6.freshfruit.repository.CartRepository;
import com.group6.freshfruit.repository.CampaignRepository;
import com.group6.freshfruit.repository.CostCeilingRepository;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.VariantPriceRepository;
import com.group6.freshfruit.repository.ProductVariantRepository;
import com.group6.freshfruit.repository.WeightUnitRepository;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc biến thể và giá: quy cách không trùng, SKU tự sinh, giá chỉ thêm dòng mới.
 * LUỒNG: shop-owner/bien-the.js -> ProductVariantController -> ProductVariantService -> các repository.
 */
@Service
@Transactional
public class ProductVariantService {

    private final ProductVariantRepository variants;
    private final VariantPriceRepository prices;
    private final ProductRepository products;
    private final WeightUnitRepository units;
    private final CartRepository cart;
    private final CostCeilingRepository ceilings;
    private final UserRepository people;
    private final PromotionPricing pricing;
    private final CampaignRepository campaigns;

    ProductVariantService(ProductVariantRepository variants, VariantPriceRepository prices, ProductRepository products,
                   WeightUnitRepository units, CartRepository cart, CostCeilingRepository ceilings, UserRepository people,
                   PromotionPricing pricing, CampaignRepository campaigns) {
        this.campaigns = campaigns;
        this.pricing = pricing;
        this.ceilings = ceilings;
        this.people = people;
        this.cart = cart;
        this.variants = variants;
        this.prices = prices;
        this.products = products;
        this.units = units;
    }

    @Transactional(readOnly = true)
    public List<ProductVariantDto> list(Long productId, boolean showExpiry) {
        // shortcut: tính "còn bán được" từng biến thể bằng một truy vấn riêng, đủ cho vài trăm biến thể; gộp thành một truy vấn khi nhiều hơn.
        var rows = productId == null ? variants.findAll(Sort.by("id")) : variants.findByProduct_IdOrderById(productId);
        if (rows.isEmpty()) return List.of();
        long shop = people.shopId();
        var ids = rows.stream().map(ProductVariant::getId).toList();
        var priceRows = prices.currentPrices(ids).stream()
                .collect(Collectors.toMap(VariantPriceRepository.CurrentPriceRow::getVariantId, row -> row));
        var ceilingOf = ceilings.byVariant(shop);
        var today = LocalDate.ofInstant(pricing.now(), TimeUtil.VN);
        var threshold = showExpiry ? today.plusDays(variants.expiryWarningDays(shop)) : today;
        Map<Long, List<ProductVariantRepository.SellableLot>> lots = showExpiry
                ? variants.sellableLots(ids, today).stream()
                        .collect(Collectors.groupingBy(ProductVariantRepository.SellableLot::getVariantId))
                : Map.of();
        return rows.stream().map(v -> {
            var price = priceRows.get(v.getId());
            var expiry = StorefrontStock.variant(lots.getOrDefault(v.getId(), List.of())).expiry();
            return new ProductVariantDto(v.getId(), v.getSku(), v.getQuantity(), v.getUnit().getCode(),
                    price == null ? null : price.getPrice(), v.isOnSale(), BigDecimal.valueOf(cart.available(v.getId())),
                    variants.usageCount(v.getId()) > 0, v.getProduct().getId(), v.getProduct().getName(), ceilingOf.get(v.getId()),
                    price == null ? null : pricing.schedule(price.getPromotion()), expiry,
                    expiry != null && !expiry.isAfter(threshold));
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<WeightUnitDto> units() {
        return units.findByActiveTrueOrderById().stream()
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

    public void update(Long id, BigDecimal quantity, String unitCode, BigDecimal price, String email) {
        var variant = find(id);
        if (variants.usageCount(id) > 0) {
            throw ApiException.conflict("so_luong", "Biến thể đã phát sinh, không đổi quy cách được.");
        }
        checkSpec(variant.getProduct().getId(), quantity, unitCode, id);
        variant.setQuantity(quantity);
        variant.setUnit(unit(unitCode));
        if (price != null) prices.add(id, price, email);
    }

    public void setPromotion(long id, PromotionRequest form) {
        long shop = requireShop(id);
        var row = prices.currentPrices(List.of(id)).stream().findFirst()
                .orElseThrow(() -> ApiException.conflict("gia", "Quy cách chưa có giá bán."));
        var previous = pricing.schedule(row.getPromotion());
        Long previousId = previous == null ? null : previous.chien_dich_id();
        var sale = form.schedule(previousId);
        var now = pricing.now();
        sale.validate(row.getPrice(), now);
        if (sale.chien_dich_id() != null) {
            var campaign = campaigns.motCuaShop(shop, sale.chien_dich_id())
                    .orElseThrow(() -> ApiException.notFound("Không có sự kiện này trong cửa hàng."));
            if (!sale.chien_dich_id().equals(previousId) && ("ended".equals(campaign.trangThai())
                    || !campaign.ketThuc().toInstant(ZoneOffset.UTC).isAfter(now)))
                throw ApiException.conflict("chien_dich_id", "Sự kiện đã kết thúc. Vui lòng chọn lại.");
        }
        prices.savePromotion(shop, id, pricing.encode(sale));
    }

    public void removePromotion(long id) {
        prices.removePromotion(requireShop(id), id);
    }

    private long requireShop(long id) {
        long shop = people.shopId();
        if (!Long.valueOf(shop).equals(find(id).getProduct().getShopId()))
            throw ApiException.notFound("Không có biến thể này.");
        return shop;
    }

    public void setSelling(Long id, boolean selling) {
        find(id).setStatusCode(selling ? "on_sale" : "stopped");
    }

    /** Giá vốn tối đa mỗi kg của biến thể (màn hình đổi sang đơn vị của biến thể); null là bỏ. Chỉ dùng để cảnh báo khi duyệt đơn. */
    public void setCostCeiling(Long variantId, BigDecimal vnd) {
        find(variantId);
        long shopId = people.shopId();
        if (ceilings.variantShop(variantId).filter(s -> s == shopId).isEmpty()) throw ApiException.notFound("Không có biến thể này.");
        ceilings.save(shopId, variantId, vnd);
    }

    // shortcut: chưa chặn giá bán thấp hơn giá nhập (price_floor_enabled), thêm khi có lô và giá nhập.
    public void setPrice(Long variantId, BigDecimal price, String email) {
        find(variantId);
        prices.add(variantId, price, email);
    }

    @Transactional(readOnly = true)
    public List<PriceHistoryDto> priceHistory(Long productId) {
        return prices.history(productId).stream()
                .map(r -> new PriceHistoryDto(r.getThoiDiem(), r.getSku(), r.getNguoiDoi(), r.getGiaCu(), r.getGiaMoi()))
                .toList();
    }

    private void checkSpec(Long productId, BigDecimal quantity, String unitCode, Long exceptId) {
        boolean duplicated = variants.findByProduct_IdOrderById(productId).stream()
                .anyMatch(v -> v.getQuantity().compareTo(quantity) == 0 && v.getUnit().getCode().equals(unitCode)
                        && !v.getId().equals(exceptId));
        if (duplicated) throw ApiException.conflict("so_luong", "Sản phẩm đã có biến thể cùng quy cách.");
    }

    private WeightUnit unit(String code) {
        return units.findByCode(code).orElseThrow(() -> ApiException.invalid("don_vi", "Đơn vị cân không hợp lệ."));
    }

    private ProductVariant find(Long id) {
        return variants.findById(id).orElseThrow(() -> ApiException.notFound("Không có biến thể này."));
    }
}
