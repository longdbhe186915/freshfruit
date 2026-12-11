package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.LichSuGiaDto;
import com.group6.freshfruit.dto.DonViCanDto;
import com.group6.freshfruit.dto.BienTheDto;
import com.group6.freshfruit.entity.BienThe;
import com.group6.freshfruit.entity.DonViCan;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.GiaBienTheRepository;
import com.group6.freshfruit.repository.BienTheRepository;
import com.group6.freshfruit.repository.DonViCanRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc biến thể và giá: quy cách không trùng, SKU tự sinh, giá chỉ thêm dòng mới.
 * LUỒNG: shop-owner/bien-the.js -> BienTheController -> BienTheService -> các repository.
 */
@Service
@Transactional
public class BienTheService {

    private final BienTheRepository variants;
    private final GiaBienTheRepository prices;
    private final SanPhamRepository products;
    private final DonViCanRepository units;

    BienTheService(BienTheRepository variants, GiaBienTheRepository prices, SanPhamRepository products,
                   DonViCanRepository units) {
        this.variants = variants;
        this.prices = prices;
        this.products = products;
        this.units = units;
    }

    @Transactional(readOnly = true)
    public List<BienTheDto> list(Long productId) {
        return variants.findByProduct_IdOrderById(productId).stream()
                .map(v -> new BienTheDto(v.getId(), v.getSku(), v.getQuantity(), v.getUnit().getCode(),
                        prices.currentPrice(v.getId()).orElse(null), v.isOnSale(), variants.stockOnHand(v.getId()),
                        variants.usageCount(v.getId()) > 0))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DonViCanDto> units() {
        return units.findByActiveTrueOrderById().stream()
                .map(u -> new DonViCanDto(u.getCode(), u.getName(), u.getFactorToKg())).toList();
    }

    /** SKU = FF-<mã sản phẩm>-<số thứ tự>, đặt một lần và không đổi (trigger DB cũng chặn). */
    public Long create(Long productId, BigDecimal quantity, String unitCode) {
        var product = products.findById(productId == null ? 0L : productId)
                .orElseThrow(() -> LoiApiException.notFound("Không có sản phẩm này."));
        checkSpec(product.getId(), quantity, unitCode, null);
        var variant = new BienThe();
        variant.setProduct(product);
        variant.setSku("FF-%03d-%02d".formatted(product.getId(), variants.countByProduct_Id(product.getId()) + 1));
        variant.setQuantity(quantity);
        variant.setUnit(unit(unitCode));
        variant.setPackagingCode("box");
        variant.setStatusCode("on_sale");
        return variants.save(variant).getId();
    }

    public void update(Long id, BigDecimal quantity, String unitCode) {
        var variant = find(id);
        if (variants.usageCount(id) > 0) {
            throw LoiApiException.conflict("so_luong", "Biến thể đã phát sinh, không đổi quy cách được.");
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
    public List<LichSuGiaDto> priceHistory(Long productId) {
        return prices.history(productId).stream()
                .map(r -> new LichSuGiaDto(r.getThoiDiem(), r.getSku(), r.getNguoiDoi(), r.getGiaCu(), r.getGiaMoi()))
                .toList();
    }

    private void checkSpec(Long productId, BigDecimal quantity, String unitCode, Long exceptId) {
        boolean duplicated = variants.findByProduct_IdOrderById(productId).stream()
                .anyMatch(v -> v.getQuantity().compareTo(quantity) == 0 && v.getUnit().getCode().equals(unitCode)
                        && !v.getId().equals(exceptId));
        if (duplicated) throw LoiApiException.conflict("so_luong", "Sản phẩm đã có biến thể cùng quy cách.");
    }

    private DonViCan unit(String code) {
        return units.findByCode(code).orElseThrow(() -> LoiApiException.invalid("don_vi", "Đơn vị cân không hợp lệ."));
    }

    private BienThe find(Long id) {
        return variants.findById(id).orElseThrow(() -> LoiApiException.notFound("Không có biến thể này."));
    }
}
