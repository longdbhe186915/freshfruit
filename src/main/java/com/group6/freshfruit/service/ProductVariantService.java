package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.PriceHistoryDto;
import com.group6.freshfruit.dto.Promotion;
import com.group6.freshfruit.dto.WeightUnitDto;
import com.group6.freshfruit.dto.ProductVariantDto;
import com.group6.freshfruit.entity.ProductVariant;
import com.group6.freshfruit.entity.WeightUnit;
import com.group6.freshfruit.repository.CartRepository;
import com.group6.freshfruit.repository.CostCeilingRepository;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.VariantPriceRepository;
import com.group6.freshfruit.repository.ProductVariantRepository;
import com.group6.freshfruit.repository.WeightUnitRepository;
import com.group6.freshfruit.util.PromotionPricing;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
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
                   WeightUnitRepository units, CartRepository cart, CostCeilingRepository ceilings, UserRepository people, PromotionPricing pricing) {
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
    public List<ProductVariantDto> list(Long productId) {
        // shortcut: tính "còn bán được" từng biến thể bằng một truy vấn riêng, đủ cho vài trăm biến thể; gộp thành một truy vấn khi nhiều hơn.
        var rows = productId == null ? variants.findAll(Sort.by("id")) : variants.findByProduct_IdOrderById(productId);
        if (rows.isEmpty()) return List.of();
        var priceRows = prices.currentPrices(rows.stream().map(ProductVariant::getId).toList()).stream()
                .collect(Collectors.toMap(VariantPriceRepository.CurrentPriceRow::getVariantId, row -> row));
        var ceilingOf = ceilings.byVariant(people.shopId());
        return rows.stream()
                .map(v -> new ProductVariantDto(v.getId(), v.getSku(), v.getQuantity(), v.getUnit().getCode(),
                        priceRows.containsKey(v.getId()) ? priceRows.get(v.getId()).getPrice() : null, v.isOnSale(), BigDecimal.valueOf(cart.available(v.getId())),
                        variants.usageCount(v.getId()) > 0, v.getProduct().getId(), v.getProduct().getName(), ceilingOf.get(v.getId()),
                        priceRows.containsKey(v.getId()) ? pricing.schedule(priceRows.get(v.getId()).getPromotion()) : null))
                .toList();
    }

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

    public void update(Long id, BigDecimal quantity, String unitCode, BigDecimal price, String email) {
        var variant = find(id);
        if (variants.usageCount(id) > 0) {
            throw ApiException.conflict("so_luong", "Biến thể đã phát sinh, không đổi được số lượng và đơn vị.");
        }
        checkSpec(variant.getProduct().getId(), quantity, unitCode, id);
        variant.setQuantity(quantity);
        variant.setUnit(unit(unitCode));
        if (price != null) {
            checkPriceFloor(variant, price);
            prices.add(id, price, email);
        }
    }

    public void setPromotion(long id, Promotion form) {
        long shop = requireShop(id);
        var base = prices.currentPrice(id).orElseThrow(() -> ApiException.conflict("gia", "Quy cách chưa có giá bán."));
        form.validate(base, pricing.now());
        prices.savePromotion(shop, id, pricing.encode(form));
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
        if (duplicated) throw ApiException.conflict("so_luong", "Sản phẩm đã có biến thể trùng số lượng và đơn vị.");
    }

    private WeightUnit unit(String code) {
        if (GRAM.equals(code)) throw ApiException.invalid("don_vi", "Không bán theo gam, hãy dùng kg (ví dụ 0,5 kg).");
        return units.findByCode(code).orElseThrow(() -> ApiException.invalid("don_vi", "Đơn vị cân không hợp lệ."));
    }

    private ProductVariant find(Long id) {
        return variants.findById(id).orElseThrow(() -> ApiException.notFound("Không có biến thể này."));
    }
}
