package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.IdTen;
import com.group6.freshfruit.dto.AnhDto;
import com.group6.freshfruit.dto.SanPhamDto;
import com.group6.freshfruit.dto.SanPhamRequest;
import com.group6.freshfruit.dto.SanPhamCuaHangDto;
import com.group6.freshfruit.entity.SanPham;
import com.group6.freshfruit.entity.AnhSanPham;
import com.group6.freshfruit.entity.BienThe;
import com.group6.freshfruit.repository.DanhMucRepository;
import com.group6.freshfruit.repository.LoaiCayRepository;
import com.group6.freshfruit.repository.AnhSanPhamRepository;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.GiaBienTheRepository;
import com.group6.freshfruit.repository.BienTheRepository;
import com.group6.freshfruit.util.LuuAnh;
import com.group6.freshfruit.util.TimKiem;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Quy tắc sản phẩm: tên không trùng trong danh mục, điều kiện bật bán, quản lý ảnh.
 * LUỒNG: shop-owner/san-pham.js -> SanPhamController -> SanPhamService -> các repository.
 */
@Service
@Transactional
public class SanPhamService {

    private final SanPhamRepository products;
    private final AnhSanPhamRepository images;
    private final DanhMucRepository categories;
    private final LoaiCayRepository plantTypes;
    private final BienTheRepository variants;
    private final GiaBienTheRepository prices;

    SanPhamService(SanPhamRepository products, AnhSanPhamRepository images, DanhMucRepository categories,
                   LoaiCayRepository plantTypes, BienTheRepository variants, GiaBienTheRepository prices) {
        this.products = products;
        this.images = images;
        this.categories = categories;
        this.plantTypes = plantTypes;
        this.variants = variants;
        this.prices = prices;
    }

    @Transactional(readOnly = true)
    public List<SanPhamDto> list() {
        return products.findAllByOrderByIdDesc().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public SanPhamDto get(Long id) {
        return toDto(find(id));
    }

    /** Chỉ hàng đang bán, danh mục đang hiện và có biến thể đang bán đã đặt giá. */
    // shortcut: trả cả danh sách bằng truy vấn theo lô; phân trang ở DB khi quá vài trăm sản phẩm.
    @Transactional(readOnly = true)
    public List<SanPhamCuaHangDto> storefront() {
        return storefront(null);
    }

    @Transactional(readOnly = true)
    public List<SanPhamCuaHangDto> storefront(String tuKhoa) {
        var availableProducts = products.findStorefrontProducts();
        if (availableProducts.isEmpty()) return List.of();

        var productIds = availableProducts.stream().map(SanPham::getId).toList();
        var variantsByProduct = variants.findSellingByProductIds(productIds).stream()
                .collect(Collectors.groupingBy(v -> v.getProduct().getId()));
        var variantIds = variantsByProduct.values().stream().flatMap(List::stream).map(BienThe::getId).toList();
        Map<Long, BigDecimal> currentPrices = variantIds.isEmpty() ? Map.of()
                : prices.currentPrices(variantIds).stream().collect(Collectors.toMap(
                        GiaBienTheRepository.CurrentPriceRow::getVariantId,
                        GiaBienTheRepository.CurrentPriceRow::getPrice));
        var imagesByProduct = images.findByProductIdInOrderByProductIdAscIdAsc(productIds).stream()
                .collect(Collectors.groupingBy(AnhSanPham::getProductId));

        return availableProducts.stream().map(product -> {
            var cheapest = variantsByProduct.getOrDefault(product.getId(), List.of()).stream()
                    .filter(v -> currentPrices.containsKey(v.getId()))
                    .min(Comparator.comparing(v -> currentPrices.get(v.getId())));
            if (cheapest.isEmpty()) return null;
            var variant = cheapest.get();
            return new SanPhamCuaHangDto(product.getId(), product.getName(), product.getDescription(),
                    product.getCategory().getId(), product.getCategory().getName(),
                    primaryImage(imagesByProduct.getOrDefault(product.getId(), List.of())),
                    currentPrices.get(variant.getId()),
                    variant.getQuantity().stripTrailingZeros().toPlainString() + " " + variant.getUnit().getCode(),
                    variant.getId(), List.copyOf(product.getSeasons() == null ? Set.of() : product.getSeasons()));
        }).filter(Objects::nonNull)
                .filter(p -> TimKiem.khopMotTrong(tuKhoa, p.ten(), p.ten_danh_muc()))
                .toList();
    }

    /** Chi tiết công khai, giữ route sản phẩm của Hiếu; chỉ trả sản phẩm đủ điều kiện hiển thị. */
    @Transactional(readOnly = true)
    public SanPhamCuaHangDto storefrontProduct(Long id) {
        var product = find(id);
        if (!visibleOnStore(product)) throw LoiApiException.notFound("Không có sản phẩm này.");
        var dto = toStoreDto(product);
        if (dto == null) throw LoiApiException.notFound("Không có sản phẩm này.");
        return dto;
    }

    private boolean visibleOnStore(SanPham product) {
        return product.isOnSale() && product.getCategory().isVisible();
    }

    private SanPhamCuaHangDto toStoreDto(SanPham product) {
        record Priced(BienThe variant, BigDecimal price) {}
        return variants.findByProduct_IdOrderById(product.getId()).stream()
                .filter(BienThe::isOnSale)
                .flatMap(variant -> prices.currentPrice(variant.getId())
                        .stream().map(price -> new Priced(variant, price)))
                .min(Comparator.comparing(Priced::price))
                .map(candidate -> new SanPhamCuaHangDto(product.getId(), product.getName(),
                        product.getDescription(), product.getCategory().getId(), product.getCategory().getName(),
                        primaryImage(images.findByProductIdOrderById(product.getId())), candidate.price(),
                        candidate.variant().getQuantity().stripTrailingZeros().toPlainString() + " "
                                + candidate.variant().getUnit().getCode(), candidate.variant().getId(),
                        List.copyOf(product.getSeasons() == null ? Set.of() : product.getSeasons())))
                .orElse(null);
    }

    private static String primaryImage(List<AnhSanPham> list) {
        return list.stream().filter(AnhSanPham::isPrimaryImage).findFirst()
                .or(() -> list.stream().findFirst()).map(AnhSanPham::getUrl).orElse(null);
    }

    @Transactional(readOnly = true)
    public List<IdTen> plantTypes() {
        return plantTypes.findByActiveTrueOrderByName().stream().map(t -> new IdTen(t.getId(), t.getName())).toList();
    }

    /** id = null là thêm mới (trạng thái nháp, chưa bán). */
    public Long save(Long id, SanPhamRequest form) {
        String name = form.ten().trim();
        boolean duplicated = products.findByName(name).stream()
                .anyMatch(p -> p.getCategory().getId().equals(form.danh_muc_id()) && !p.getId().equals(id));
        if (duplicated) throw LoiApiException.conflict("ten", "Danh mục này đã có sản phẩm cùng tên.");

        SanPham product;
        if (id == null) {
            product = new SanPham();
            product.setShopId(products.shopId());
            product.setStatusCode("draft");
        } else {
            product = find(id);
        }
        product.setName(name);
        product.setDescription(form.mo_ta() == null ? "" : form.mo_ta());
        product.setCategory(categories.findById(form.danh_muc_id())
                .orElseThrow(() -> LoiApiException.invalid("danh_muc_id", "Danh mục không tồn tại.")));
        product.setPlantTypeId(form.loai_cay_id());
        product.getSeasons().clear();
        if (form.mua() != null) product.getSeasons().addAll(form.mua());
        return products.save(product).getId();
    }

    /** Chỉ bật bán được khi có ít nhất một biến thể đang bán. */
    public void setSelling(Long id, boolean selling) {
        var product = find(id);
        if (selling && variants.countByProduct_IdAndStatusCode(id, "on_sale") == 0) {
            throw LoiApiException.conflict("dang_ban", "Chưa bật bán được vì thiếu biến thể đang bán.");
        }
        // Sản phẩm nháp chưa bán thì giữ nguyên: DB không có cạnh nháp -> nháp.
        if (selling || product.isOnSale()) product.setStatusCode(selling ? "on_sale" : "off_sale");
    }

    /** Lưu file vào uploads/ (config/TaiLenConfig phát file), rồi ghi đường dẫn vào DB. */
    public void addImage(Long productId, MultipartFile file) {
        find(productId);
        attachImage(productId, LuuAnh.luu(file));
    }

    /** Ảnh đầu tiên của sản phẩm tự thành ảnh đại diện. */
    public void attachImage(Long productId, String url) {
        var image = new AnhSanPham();
        image.setProductId(productId);
        image.setUrl(url);
        image.setPrimaryImage(images.findByProductIdOrderById(productId).isEmpty());
        images.save(image);
    }

    public void setPrimaryImage(Long productId, Long imageId) {
        images.clearPrimary(productId);
        findImage(productId, imageId).setPrimaryImage(true);
    }

    public void deleteImage(Long productId, Long imageId) {
        images.delete(findImage(productId, imageId));
    }

    private AnhSanPham findImage(Long productId, Long imageId) {
        return images.findById(imageId).filter(i -> i.getProductId().equals(productId))
                .orElseThrow(() -> LoiApiException.notFound("Không có ảnh này."));
    }

    private SanPham find(Long id) {
        return products.findById(id).orElseThrow(() -> LoiApiException.notFound("Không có sản phẩm này."));
    }

    /** Đổi entity sang JSON mà màn hình cần. */
    private SanPhamDto toDto(SanPham p) {
        var list = images.findByProductIdOrderById(p.getId());
        return new SanPhamDto(p.getId(), p.getName(), p.getDescription(), p.getCategory().getId(),
                p.getCategory().getName(), p.getPlantTypeId(), p.isOnSale(), primaryImage(list),
                variants.countByProduct_IdAndStatusCode(p.getId(), "on_sale"), Set.copyOf(p.getSeasons()),
                list.stream().map(i -> new AnhDto(i.getId(), i.getUrl(), i.isPrimaryImage())).toList());
    }
}
