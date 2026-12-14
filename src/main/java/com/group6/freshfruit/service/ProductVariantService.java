package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.PriceHistoryDto;
import com.group6.freshfruit.dto.WeightUnitDto;
import com.group6.freshfruit.dto.ProductVariantDto;
import com.group6.freshfruit.entity.ProductVariant;
import com.group6.freshfruit.entity.WeightUnit;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.VariantPriceRepository;
import com.group6.freshfruit.repository.ProductVariantRepository;
import com.group6.freshfruit.repository.WeightUnitRepository;
import java.math.BigDecimal;
import java.util.List;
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

    ProductVariantService(ProductVariantRepository variants, VariantPriceRepository prices, ProductRepository products,
                   WeightUnitRepository units) {
        this.variants = variants;
        this.prices = prices;
        this.products = products;
        this.units = units;
    }

    @Transactional(readOnly = true)
    public List<ProductVariantDto> list(Long productId) {
        return variants.findByProduct_IdOrderById(productId).stream()
                .map(v -> new ProductVariantDto(v.getId(), v.getSku(), v.getQuantity(), v.getUnit().getCode(),
                        prices.currentPrice(v.getId()).orElse(null), v.isOnSale(), variants.stockOnHand(v.getId()),
                        variants.usageCount(v.getId()) > 0))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WeightUnitDto> units() {
        return units.findByActiveTrueOrderById().stream()
                .map(u -> new WeightUnitDto(u.getCode(), u.getName(), u.getFactorToKg())).toList();
    }

    /** SKU = FF-<mã sản phẩm>-<số thứ tự>, đặt một lần và không đổi (trigger DB cũng chặn). */
    public Long create(Long productId, BigDecimal quantity, String unitCode) {
        var product = products.findById(productId == null ? 0L : productId)
                .orElseThrow(() -> ApiException.notFound("Không có sản phẩm này."));
        checkSpec(product.getId(), quantity, unitCode, null);
        var variant = new ProductVariant();
        variant.setProduct(product);
        variant.setSku("FF-%03d-%02d".formatted(product.getId(), variants.countByProduct_Id(product.getId()) + 1));
        variant.setQuantity(quantity);
        variant.setUnit(unit(unitCode));
        variant.setStatusCode("on_sale");
        return variants.save(variant).getId();
    }

    public void update(Long id, BigDecimal quantity, String unitCode) {
        var variant = find(id);
        if (variants.usageCount(id) > 0) {
            throw ApiException.conflict("so_luong", "Biến thể đã phát sinh, không đổi quy cách được.");
        }
        checkSpec(variant.getProduct().getId(), quantity, unitCode, id);
        variant.setQuantity(quantity);
        variant.setUnit(unit(unitCode));
    }

    public void setSelling(Long id, boolean selling) {
        find(id).setStatusCode(selling ? "on_sale" : "stopped");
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
