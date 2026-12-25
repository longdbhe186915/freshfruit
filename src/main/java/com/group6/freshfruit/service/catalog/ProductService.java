package com.group6.freshfruit.service.catalog;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.common.HomePageDto.CategorySummary;
import com.group6.freshfruit.dto.catalog.IdName;
import com.group6.freshfruit.dto.catalog.ImageDto;
import com.group6.freshfruit.dto.catalog.ProductDto;
import com.group6.freshfruit.dto.catalog.ProductRequest;
import com.group6.freshfruit.dto.shop.ShopProductDto;
import com.group6.freshfruit.dto.shop.ShopProductDto.VariantDto;
import com.group6.freshfruit.entity.catalog.Product;
import com.group6.freshfruit.entity.catalog.ProductImage;
import com.group6.freshfruit.entity.catalog.ProductVariant;
import com.group6.freshfruit.repository.catalog.CategoryRepository;
import com.group6.freshfruit.repository.catalog.FruitTypeRepository;
import com.group6.freshfruit.repository.catalog.ProductImageRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository.SellableLot;
import com.group6.freshfruit.util.ImageStorage;
import com.group6.freshfruit.util.DemoProductImages;
import com.group6.freshfruit.util.TextSearch;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.PromotionPricing.Price;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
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
    private final PromotionPricing pricing;

    ProductService(ProductRepository products, ProductImageRepository images, CategoryRepository categories,
                   FruitTypeRepository plantTypes, ProductVariantRepository variants, VariantPriceRepository prices, PromotionPricing pricing) {
        this.pricing = pricing;
        this.products = products;
        this.images = images;
        this.categories = categories;
        this.plantTypes = plantTypes;
        this.variants = variants;
        this.prices = prices;
    }

    /** Danh sách sản phẩm cho màn quản lý; ảnh và số biến thể đang bán lấy một lượt cho cả danh sách. */
    @Transactional(readOnly = true)
    public List<ProductDto> list() {
        var rows = products.findAllByOrderByIdDesc();
        if (rows.isEmpty()) return List.of();
        var ids = rows.stream().map(Product::getId).toList();
        // Lấy ảnh và số biến thể đang bán một lượt cho mọi sản phẩm, tránh truy vấn từng dòng.
        var imagesByProduct = images.findByProductIdInOrderByProductIdAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(ProductImage::getProductId));
        var sellingCounts = variants.sellingCounts(ids).stream().collect(Collectors.toMap(
                ProductVariantRepository.SellingCountRow::getProductId,
                ProductVariantRepository.SellingCountRow::getSellingCount));
        return rows.stream().map(p -> toDto(p, imagesByProduct.getOrDefault(p.getId(), List.of()),
                sellingCounts.getOrDefault(p.getId(), 0L))).toList();
    }

    /** Chi tiết một sản phẩm cho màn quản lý. */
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

    /** Sản phẩm hiển thị ở cửa hàng, lọc theo từ khóa (tên hoặc danh mục) nếu có. */
    @Transactional(readOnly = true)
    public List<ShopProductDto> storefront(String tuKhoa) {
        var availableProducts = products.findStorefrontProducts();
        if (availableProducts.isEmpty()) return List.of();

        // Bước 1: lấy biến thể, giá, tồn, lô, ảnh của cả danh sách, mỗi thứ một lượt.
        var productIds = availableProducts.stream().map(Product::getId).toList();
        var variantsByProduct = variants.findSellingByProductIds(productIds).stream()
                .collect(Collectors.groupingBy(v -> v.getProduct().getId()));
        var variantIds = variantsByProduct.values().stream().flatMap(List::stream).map(ProductVariant::getId).toList();
        var currentPrices = storefrontPrices(variantIds);
        Map<Long, Long> sellableMap = loadSellable(variantIds);
        var stockLots = stockByVariant(variantIds);
        var imagesByProduct = images.findByProductIdInOrderByProductIdAscIdAsc(productIds).stream()
                .collect(Collectors.groupingBy(ProductImage::getProductId));

        // Bước 2: ghép từng sản phẩm, bỏ sản phẩm không có gì để bán (null), rồi lọc theo từ khóa.
        return availableProducts.stream()
                .map(product -> toStoreDto(product,
                        variantsByProduct.getOrDefault(product.getId(), List.of()),
                        currentPrices,
                        sellableMap, stockLots,
                        imagesByProduct.getOrDefault(product.getId(), List.of())))
                .filter(Objects::nonNull)
                .filter(p -> TextSearch.khopMotTrong(tuKhoa, p.ten(), p.ten_danh_muc()))
                .toList();
    }

    /** Dữ liệu tóm tắt danh mục và tối đa `limit` sản phẩm nổi bật cho trang chủ (không đẩy cả catalog về client). */
    @Transactional(readOnly = true)
    public List<CategorySummary> homepageCategories(List<ShopProductDto> all) {
        record Acc(Long id, String ten, String anh, int count) {}
        Map<Long, Acc> grouped = new LinkedHashMap<>();
        // Gom theo danh mục: đếm sản phẩm, lấy ảnh đầu tiên có được làm ảnh danh mục.
        for (var p : all) {
            grouped.compute(p.danh_muc_id(), (k, cur) -> cur == null
                    ? new Acc(p.danh_muc_id(), p.ten_danh_muc(), p.anh(), 1)
                    : new Acc(cur.id(), cur.ten(), cur.anh() != null ? cur.anh() : p.anh(), cur.count() + 1));
        }
        return grouped.values().stream()
                .map(a -> new CategorySummary(a.id(), a.ten(), a.anh(), a.count()))
                .toList();
    }

    /** Sản phẩm nổi bật, chỉ ưu tiên theo mùa, không lọc danh mục. */
    @Transactional(readOnly = true)
    public List<ShopProductDto> featuredProducts(List<ShopProductDto> all, String season, int limit) {
        return featuredProducts(all, season, null, null, limit);
    }

    /** Sản phẩm nổi bật: lọc theo danh mục và mùa, xếp còn hàng trước, đúng mùa sau, rồi mới nhất. */
    @Transactional(readOnly = true)
    public List<ShopProductDto> featuredProducts(List<ShopProductDto> all, String season,
                                                 Long categoryId, String filterSeason, int limit) {
        String normalizedSeason = filterSeason == null || filterSeason.isBlank() ? null : filterSeason.trim();
        // Lọc trước, xếp điểm cao trước, cùng điểm thì id lớn (mới hơn) trước, rồi cắt theo limit.
        return all.stream()
                .filter(p -> categoryId == null || Objects.equals(p.danh_muc_id(), categoryId))
                .filter(p -> normalizedSeason == null || (p.mua() != null && p.mua().contains(normalizedSeason)))
                .sorted(Comparator
                        .comparingInt((ShopProductDto p) -> featuredScore(p, season))
                        .reversed()
                        .thenComparing(ShopProductDto::id, Comparator.reverseOrder()))
                .limit(Math.max(1, limit))
                .toList();
    }

    /** Điểm xếp hạng: còn hàng được 2, đúng mùa được 1. */
    private static int featuredScore(ShopProductDto p, String season) {
        boolean inSeason = season != null && p.mua() != null && p.mua().contains(season);
        // Tồn null được coi là còn hàng.
        boolean hasStock = p.bien_the() != null && !p.bien_the().isEmpty()
                ? p.bien_the().stream().anyMatch(v -> v.ton_kha_dung() == null || v.ton_kha_dung() > 0)
                : (p.ton_kha_dung() == null || p.ton_kha_dung() > 0);
        return (hasStock ? 2 : 0) + (inSeason ? 1 : 0);
    }

    /** Chi tiết công khai, giữ route sản phẩm của Hiếu; chỉ trả sản phẩm đủ điều kiện hiển thị. */
    @Transactional(readOnly = true)
    public ShopProductDto storefrontProduct(Long id) {
        var product = find(id);
        // Sản phẩm bị ẩn hoặc ngừng bán thì trả lỗi như không tồn tại.
        if (!visibleOnStore(product)) throw ApiException.notFound("Không có sản phẩm này.");
        var selling = variants.findByProduct_IdOrderById(product.getId()).stream()
                .filter(ProductVariant::isOnSale)
                .toList();
        var ids = selling.stream().map(ProductVariant::getId).toList();
        var priceMap = storefrontPrices(ids);
        var dto = toStoreDto(product, selling, priceMap, loadSellable(ids), stockByVariant(ids), images.findByProductIdOrderById(product.getId()));
        if (dto == null) throw ApiException.notFound("Không có sản phẩm này.");
        return dto;
    }

    /** Giá đang bán của các biến thể, đã tính khuyến mãi. */
    private Map<Long, Price> storefrontPrices(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        // Một mốc thời gian chung để mọi biến thể tính khuyến mãi như nhau.
        var now = pricing.now();
        return prices.currentPrices(ids).stream().collect(Collectors.toMap(
                VariantPriceRepository.CurrentPriceRow::getVariantId,
                row -> pricing.quote(row.getPrice(), row.getPromotion(), now)));
    }

    /** Số lượng còn bán được của từng biến thể. */
    private Map<Long, Long> loadSellable(List<Long> variantIds) {
        if (variantIds.isEmpty()) return Map.of();
        return variants.sellableByVariantIds(variantIds).stream()
                .filter(r -> r.getVariantId() != null && r.getAvailable() != null)
                .collect(Collectors.toMap(
                        ProductVariantRepository.SellableRow::getVariantId,
                        ProductVariantRepository.SellableRow::getAvailable,
                        (a, b) -> a));
    }

    /** Các lô còn bán được của từng biến thể, dùng để tính hạn dùng. */
    private Map<Long, List<SellableLot>> stockByVariant(List<Long> ids) {
        return ids.isEmpty() ? Map.of() : variants.sellableLots(ids, StorefrontStock.today()).stream()
                .collect(Collectors.groupingBy(SellableLot::getVariantId));
    }

    /** Cửa hàng chỉ thấy sản phẩm đang bán trong danh mục đang hiện. */
    private boolean visibleOnStore(Product product) {
        return product.isOnSale() && product.getCategory().isVisible();
    }

    /** Ghép dữ liệu cho cửa hàng; trả null nếu không có biến thể đang bán đã đặt giá. */
    private ShopProductDto toStoreDto(Product product, List<ProductVariant> productVariants,
                                             Map<Long, Price> priceMap, Map<Long, Long> sellableMap, Map<Long, List<SellableLot>> lots,
                                             List<ProductImage> productImages) {
        // Chỉ giữ biến thể đang bán và đã có giá; xếp còn hàng trước, rồi giá rẻ trước.
        List<VariantDto> options = productVariants.stream()
                .filter(ProductVariant::isOnSale)
                .filter(v -> priceMap.containsKey(v.getId()))
                .sorted(Comparator.comparing((ProductVariant v) -> sellableMap.getOrDefault(v.getId(), 0L) <= 0)
                        .thenComparing(v -> priceMap.get(v.getId()).amount())
                        .thenComparing(ProductVariant::getId))
                .map(v -> {
                    var price = priceMap.get(v.getId());
                    return new VariantDto(v.getId(),
                            v.getQuantity().stripTrailingZeros().toPlainString() + " " + v.getUnit().getCode(),
                            price.amount(), sellableMap.get(v.getId()),
                            StorefrontStock.variant(lots.getOrDefault(v.getId(), List.of())).expiry(),
                            price.original(), price.until(), price.upcoming());
                })
                .toList();
        if (options.isEmpty()) return null;
        // Biến thể đứng đầu cho giá và quy cách hiển thị trên thẻ sản phẩm.
        var primary = options.get(0);
        return new ShopProductDto(product.getId(), product.getName(), product.getDescription(),
                product.getCategory().getId(), product.getCategory().getName(),
                DemoProductImages.resolve(product.getName(), primaryImage(productImages)), primary.gia(), primary.quy_cach(), primary.sku_id(),
                List.copyOf(product.getSeasons() == null ? Set.of() : product.getSeasons()),
                primary.ton_kha_dung(), options);
    }

    /** Đường dẫn ảnh đại diện; không có thì lấy ảnh đầu tiên. */
    private static String primaryImage(List<ProductImage> list) {
        return list.stream().filter(ProductImage::isPrimaryImage).findFirst()
                .or(() -> list.stream().findFirst()).map(ProductImage::getUrl).orElse(null);
    }

    /** Các loại cây đang dùng, sắp theo tên. */
    @Transactional(readOnly = true)
    public List<IdName> plantTypes() {
        return plantTypes.findByActiveTrueOrderByName().stream().map(t -> new IdName(t.getId(), t.getName())).toList();
    }

    /** id = null là thêm mới (trạng thái nháp, chưa bán). */
    public Long save(Long id, ProductRequest form) {
        String name = form.ten().trim();
        // Trùng tên với bất kỳ sản phẩm nào khác (trừ chính nó) thì từ chối.
        boolean duplicated = products.findByName(name).stream().anyMatch(p -> !p.getId().equals(id));
        if (duplicated) throw ApiException.conflict("ten", "Đã có sản phẩm cùng tên.");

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
        var category = categories.findById(form.danh_muc_id())
                .orElseThrow(() -> ApiException.invalid("danh_muc_id", "Danh mục không tồn tại."));
        // Sản phẩm cũ đang ở danh mục đã ẩn vẫn được sửa; chỉ chặn chọn danh mục ẩn mới.
        boolean changed = product.getCategory() == null || !product.getCategory().getId().equals(category.getId());
        if (changed && !category.isVisible()) throw ApiException.invalid("danh_muc_id", "Danh mục này đang ẩn.");
        // Sản phẩm thuộc Nhà vườn gắn với một giống cây; đã gắn rồi thì không được chuyển danh mục khác.
        boolean garden = com.group6.freshfruit.util.DefaultFruitTypes.GARDEN.equals(category.getName());
        boolean linked = id != null && products.varietyCount(id)>0;
        if (changed && linked && !garden) throw ApiException.conflict("danh_muc_id","Sản phẩm đã liên kết giống, không thể chuyển sang nguồn nhập ngoài.");
        product.setCategory(category);
        // Cột plant_type_id bắt buộc trong DB nhưng màn sản phẩm không hỏi loại cây: giữ giá trị cũ, sản phẩm mới nhận loại đầu tiên đang dùng.
        if (form.loai_cay_id() != null) product.setPlantTypeId(form.loai_cay_id());
        else if (product.getPlantTypeId() == null) product.setPlantTypeId(defaultPlantType());
        product.getSeasons().clear();
        if (form.mua() != null) product.getSeasons().addAll(form.mua());
        Long saved = products.save(product).getId();
        // Đồng bộ giống cây: đã có thì cập nhật, chưa có thì tạo.
        if (garden) {
            if (linked) products.syncGardenVariety(saved);
            else products.createGardenVariety(saved);
        }
        return saved;
    }

    /** Loại cây mặc định cho sản phẩm mới (loại đầu tiên đang dùng). */
    private Long defaultPlantType() {
        return plantTypes.findByActiveTrueOrderByName().stream().findFirst().map(t -> t.getId())
                .orElseThrow(() -> ApiException.conflict(null, "Chưa có loại cây nào để gán cho sản phẩm."));
    }

    /**
     * Chỉ xóa sản phẩm chưa có biến thể nào (kể cả đã ngừng bán). Ảnh và mùa tự xóa theo (ON DELETE CASCADE);
     * lô, phiếu mua, khuyến mãi còn tham chiếu thì DB từ chối (RESTRICT) và ta báo lại.
     */
    public void delete(Long id) {
        var product = find(id);
        if (variants.countByProduct_Id(id) > 0) throw ApiException.conflict(null, "Sản phẩm đã có biến thể, không xóa được.");
        try {
            // flush để DB kiểm khóa ngoại ngay trong try, nhờ đó bắt được lỗi.
            products.delete(product);
            products.flush();
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict(null, "Sản phẩm đã gắn với lô, phiếu mua hoặc khuyến mãi, không xóa được.");
        }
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

    /** Đặt ảnh đại diện: bỏ cờ ảnh cũ trước, rồi đánh dấu ảnh được chọn. */
    public void setPrimaryImage(Long productId, Long imageId) {
        // Bỏ cờ ảnh cũ trước vì DB chỉ cho một ảnh đại diện; ảnh chọn không tồn tại thì giao dịch hoàn tác.
        images.clearPrimary(productId);
        findImage(productId, imageId).setPrimaryImage(true);
    }

    /** Xóa một ảnh của sản phẩm. */
    public void deleteImage(Long productId, Long imageId) {
        images.delete(findImage(productId, imageId));
    }

    /** Tìm ảnh đúng của sản phẩm này, không có thì báo lỗi. */
    private ProductImage findImage(Long productId, Long imageId) {
        return images.findById(imageId).filter(i -> i.getProductId().equals(productId))
                .orElseThrow(() -> ApiException.notFound("Không có ảnh này."));
    }

    /** Tìm sản phẩm theo id, không có thì báo lỗi. */
    private Product find(Long id) {
        return products.findById(id).orElseThrow(() -> ApiException.notFound("Không có sản phẩm này."));
    }

    /** Đổi entity sang JSON mà màn hình cần. */
    private ProductDto toDto(Product p) {
        return toDto(p, images.findByProductIdOrderById(p.getId()),
                variants.countByProduct_IdAndStatusCode(p.getId(), "on_sale"));
    }

    /** Ghép sản phẩm, ảnh và số biến thể đang bán thành DTO. */
    private ProductDto toDto(Product p, List<ProductImage> list, long sellingCount) {
        return new ProductDto(p.getId(), p.getName(), p.getDescription(), p.getCategory().getId(),
                p.getCategory().getName(), p.getPlantTypeId(), p.isOnSale(), DemoProductImages.resolve(p.getName(), primaryImage(list)),
                sellingCount, Set.copyOf(p.getSeasons()),
                list.stream().map(i -> new ImageDto(i.getId(), DemoProductImages.resolve(p.getName(), i.getUrl()), i.isPrimaryImage())).toList());
    }
}
