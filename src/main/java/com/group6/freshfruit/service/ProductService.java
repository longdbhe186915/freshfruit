package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.IdName;
import com.group6.freshfruit.dto.ImageDto;
import com.group6.freshfruit.dto.ProductDto;
import com.group6.freshfruit.dto.ProductRequest;
import com.group6.freshfruit.dto.ShopProductDto;
import com.group6.freshfruit.entity.Product;
import com.group6.freshfruit.entity.ProductImage;
import com.group6.freshfruit.entity.ProductVariant;
import com.group6.freshfruit.repository.CategoryRepository;
import com.group6.freshfruit.repository.FruitTypeRepository;
import com.group6.freshfruit.repository.ProductImageRepository;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.VariantPriceRepository;
import com.group6.freshfruit.repository.ProductVariantRepository;
import com.group6.freshfruit.repository.ProductVariantRepository.SellableLot;
import com.group6.freshfruit.util.ImageStorage;
import com.group6.freshfruit.util.TextSearch;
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
 * LUỒNG: shop-owner/san-pham.js -> ProductController -> ProductService -> các repository.
 */
@Service
@Transactional
public class ProductService {

    private final ProductRepository products;
    private final ProductImageRepository images;
    private final CategoryRepository categories;
    private final FruitTypeRepository plantTypes;
    private final ProductVariantRepository variants;
    private final VariantPriceRepository prices;

    ProductService(ProductRepository products, ProductImageRepository images, CategoryRepository categories,
                   FruitTypeRepository plantTypes, ProductVariantRepository variants, VariantPriceRepository prices) {
        this.products = products;
        this.images = images;
        this.categories = categories;
        this.plantTypes = plantTypes;
        this.variants = variants;
        this.prices = prices;
    }

    @Transactional(readOnly = true)
    public List<ProductDto> list() {
        return products.findAllByOrderByIdDesc().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public ProductDto get(Long id) {
        return toDto(find(id));
    }

    /** Chỉ hàng đang bán, danh mục đang hiện và có biến thể đang bán đã đặt giá. */
    // shortcut: trả cả danh sách bằng truy vấn theo lô; phân trang ở DB khi quá vài trăm sản phẩm.
    @Transactional(readOnly = true)
    public List<ShopProductDto> storefront() {
        return storefront(null);
    }

    @Transactional(readOnly = true)
    public List<ShopProductDto> storefront(String tuKhoa) {
        var availableProducts = products.findStorefrontProducts();
        if (availableProducts.isEmpty()) return List.of();

        var productIds = availableProducts.stream().map(Product::getId).toList();
        var variantsByProduct = variants.findSellingByProductIds(productIds).stream()
                .collect(Collectors.groupingBy(v -> v.getProduct().getId()));
        var variantIds = variantsByProduct.values().stream().flatMap(List::stream).map(ProductVariant::getId).toList();
        Map<Long, BigDecimal> currentPrices = variantIds.isEmpty() ? Map.of()
                : prices.currentPrices(variantIds).stream().collect(Collectors.toMap(
                        VariantPriceRepository.CurrentPriceRow::getVariantId,
                        VariantPriceRepository.CurrentPriceRow::getPrice));
        var imagesByProduct = images.findByProductIdInOrderByProductIdAscIdAsc(productIds).stream()
                .collect(Collectors.groupingBy(ProductImage::getProductId));
        var stock = stockByVariant(variantIds);

        return availableProducts.stream().map(product -> shopDto(product,
                        variantsByProduct.getOrDefault(product.getId(), List.of()), currentPrices, stock,
                        imagesByProduct.getOrDefault(product.getId(), List.of()), false))
                .filter(Objects::nonNull)
                .filter(p -> TextSearch.khopMotTrong(tuKhoa, p.ten(), p.ten_danh_muc()))
                .toList();
    }

    /** Chi tiết công khai, giữ route sản phẩm của Hiếu; chỉ trả sản phẩm đủ điều kiện hiển thị. */
    @Transactional(readOnly = true)
    public ShopProductDto storefrontProduct(Long id) {
        var product = find(id);
        if (!visibleOnStore(product)) throw ApiException.notFound("Không có sản phẩm này.");
        var dto = toStoreDto(product);
        if (dto == null) throw ApiException.notFound("Không có sản phẩm này.");
        return dto;
    }

    private boolean visibleOnStore(Product product) {
        return product.isOnSale() && product.getCategory().isVisible();
    }

    private ShopProductDto toStoreDto(Product product) {
        var selling = variants.findSellingByProductIds(List.of(product.getId()));
        var ids = selling.stream().map(ProductVariant::getId).toList();
        var current = ids.isEmpty() ? Map.<Long, BigDecimal>of() : prices.currentPrices(ids).stream()
                .collect(Collectors.toMap(VariantPriceRepository.CurrentPriceRow::getVariantId,
                        VariantPriceRepository.CurrentPriceRow::getPrice));
        return shopDto(product, selling, current, stockByVariant(ids),
                images.findByProductIdOrderById(product.getId()), true);
    }

    private Map<Long, List<SellableLot>> stockByVariant(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return variants.sellableLots(ids, StorefrontStock.today()).stream()
                .collect(Collectors.groupingBy(SellableLot::getVariantId));
    }

    private ShopProductDto shopDto(Product product, List<ProductVariant> selling, Map<Long, BigDecimal> currentPrices,
                                  Map<Long, List<SellableLot>> stock, List<ProductImage> photos, boolean detail) {
        var choices = selling.stream().filter(v -> currentPrices.containsKey(v.getId())).map(v -> {
            var available = StorefrontStock.variant(stock.getOrDefault(v.getId(), List.of()));
            return new ShopProductDto.Variant(v.getId(),
                    v.getQuantity().stripTrailingZeros().toPlainString() + " " + v.getUnit().getCode(),
                    currentPrices.get(v.getId()), available.quantity(), available.expiry());
        }).sorted(Comparator.comparing((ShopProductDto.Variant v) -> v.so_luong_con_ban() <= 0)
                .thenComparing(ShopProductDto.Variant::gia)).toList();
        if (choices.isEmpty()) return null;
        var first = choices.getFirst();
        return new ShopProductDto(product.getId(), product.getName(), product.getDescription(),
                product.getCategory().getId(), product.getCategory().getName(), primaryImage(photos),
                first.gia(), first.quy_cach(), first.sku_id(), List.copyOf(product.getSeasons() == null
                ? Set.of() : product.getSeasons()), first.so_luong_con_ban() <= 0, detail ? choices : List.of());
    }

    private static String primaryImage(List<ProductImage> list) {
        return list.stream().filter(ProductImage::isPrimaryImage).findFirst()
                .or(() -> list.stream().findFirst()).map(ProductImage::getUrl).orElse(null);
    }

    @Transactional(readOnly = true)
    public List<IdName> plantTypes() {
        return plantTypes.findByActiveTrueOrderByName().stream().map(t -> new IdName(t.getId(), t.getName())).toList();
    }

    /** id = null là thêm mới (trạng thái nháp, chưa bán). */
    public Long save(Long id, ProductRequest form) {
        String name = form.ten().trim();
        boolean duplicated = products.findByName(name).stream()
                .anyMatch(p -> p.getCategory().getId().equals(form.danh_muc_id()) && !p.getId().equals(id));
        if (duplicated) throw ApiException.conflict("ten", "Danh mục này đã có sản phẩm cùng tên.");

        Product product;
        if (id == null) {
            product = new Product();
            product.setShopId(products.shopId());
            product.setStatusCode("draft");
        } else {
            product = find(id);
        }
        product.setName(name);
        product.setDescription(form.mo_ta() == null ? "" : form.mo_ta());
        product.setCategory(categories.findById(form.danh_muc_id())
                .orElseThrow(() -> ApiException.invalid("danh_muc_id", "Danh mục không tồn tại.")));
        // Cột plant_type_id bắt buộc trong DB nhưng màn sản phẩm không hỏi loại cây: giữ giá trị cũ, sản phẩm mới nhận loại đầu tiên đang dùng.
        if (form.loai_cay_id() != null) product.setPlantTypeId(form.loai_cay_id());
        else if (product.getPlantTypeId() == null) product.setPlantTypeId(defaultPlantType());
        product.getSeasons().clear();
        if (form.mua() != null) product.getSeasons().addAll(form.mua());
        return products.save(product).getId();
    }

    private Long defaultPlantType() {
        return plantTypes.findByActiveTrueOrderByName().stream().findFirst().map(t -> t.getId())
                .orElseThrow(() -> ApiException.conflict(null, "Chưa có loại cây nào để gán cho sản phẩm."));
    }

    /** Chỉ bật bán được khi có ít nhất một biến thể đang bán. */
    public void setSelling(Long id, boolean selling) {
        var product = find(id);
        if (selling && variants.countByProduct_IdAndStatusCode(id, "on_sale") == 0) {
            throw ApiException.conflict("dang_ban", "Chưa bật bán được vì thiếu biến thể đang bán.");
        }
        // Sản phẩm nháp chưa bán thì giữ nguyên: DB không có cạnh nháp -> nháp.
        if (selling || product.isOnSale()) product.setStatusCode(selling ? "on_sale" : "off_sale");
    }

    /**
     * Mỗi sản phẩm một ảnh: lưu file vào uploads/ (config/UploadConfig phát file), thay các dòng ảnh cũ rồi ghi đường dẫn mới.
     * Xóa hàng loạt chạy ngay để không đụng ràng buộc một ảnh chính khi thêm dòng mới.
     */
    public void addImage(Long productId, MultipartFile file) {
        find(productId);
        String url = ImageStorage.luu(file);
        images.deleteAllInBatch(images.findByProductIdOrderById(productId));
        attachImage(productId, url);
    }

    /** Ảnh đầu tiên của sản phẩm tự thành ảnh đại diện. */
    public void attachImage(Long productId, String url) {
        var image = new ProductImage();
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

    private ProductImage findImage(Long productId, Long imageId) {
        return images.findById(imageId).filter(i -> i.getProductId().equals(productId))
                .orElseThrow(() -> ApiException.notFound("Không có ảnh này."));
    }

    private Product find(Long id) {
        return products.findById(id).orElseThrow(() -> ApiException.notFound("Không có sản phẩm này."));
    }

    /** Đổi entity sang JSON mà màn hình cần. */
    private ProductDto toDto(Product p) {
        var list = images.findByProductIdOrderById(p.getId());
        return new ProductDto(p.getId(), p.getName(), p.getDescription(), p.getCategory().getId(),
                p.getCategory().getName(), p.getPlantTypeId(), p.isOnSale(), primaryImage(list),
                variants.countByProduct_IdAndStatusCode(p.getId(), "on_sale"), Set.copyOf(p.getSeasons()),
                list.stream().map(i -> new ImageDto(i.getId(), i.getUrl(), i.isPrimaryImage())).toList());
    }
}
