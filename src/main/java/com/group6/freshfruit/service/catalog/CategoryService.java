package com.group6.freshfruit.service.catalog;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.catalog.CategoryDto;
import com.group6.freshfruit.dto.catalog.UpdateCategoryRequest;
import com.group6.freshfruit.entity.catalog.Category;
import com.group6.freshfruit.repository.catalog.CategoryRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc danh mục: tên không trùng, danh mục mới xếp cuối.
 * LUỒNG: shop-owner/danh-muc.js -> CategoryController -> CategoryService -> CategoryRepository.
 */
@Service
@Transactional
public class CategoryService {

    private final CategoryRepository categories;
    private final ProductRepository products;

    CategoryService(CategoryRepository categories, ProductRepository products) {
        this.categories = categories;
        this.products = products;
    }

    /** Danh sách danh mục theo thứ tự hiển thị, kèm số sản phẩm của từng danh mục. */
    @Transactional(readOnly = true)
    public List<CategoryDto> list() {
        // Mỗi danh mục thêm một câu COUNT số sản phẩm.
        return categories.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(c -> new CategoryDto(c.getId(), c.getName(), c.getDescription(), c.getSortOrder(), c.isVisible(),
                        products.countByCategory_Id(c.getId())))
                .toList();
    }

    /** Thêm danh mục: tên không trùng, xếp cuối, mặc định đang hiện. Trả về id. */
    public Long create(String name, String description) {
        checkName(name, null);
        var category = new Category();
        category.setShopId(products.shopId());
        category.setName(name);
        category.setDescription(description);
        // Thứ tự = số lớn nhất hiện có + 1, nên danh mục mới nằm cuối.
        category.setSortOrder(categories.findAll().stream().mapToInt(Category::getSortOrder).max().orElse(0) + 1);
        category.setVisible(true);
        return categories.save(category).getId();
    }

    /** Chỉ cần sửa entity: hết giao dịch, JPA tự ghi xuống DB. */
    public void update(Long id, UpdateCategoryRequest form) {
        var category = categories.findById(id).orElseThrow(() -> ApiException.notFound("Không có danh mục này."));
        // Nhà vườn là danh mục của hệ thống: cấm đổi tên hoặc ẩn, vẫn sửa được mô tả và thứ tự.
        if (com.group6.freshfruit.util.DefaultFruitTypes.GARDEN.equals(category.getName())
                && ((form.ten()!=null && !category.getName().equals(form.ten().trim())) || Boolean.FALSE.equals(form.hien_thi())))
            throw ApiException.conflict(null,"Không thể đổi tên hoặc ẩn danh mục Nhà vườn.");
        // Sửa từng phần: trường nào null thì giữ nguyên.
        if (form.ten() != null) {
            if (form.ten().isBlank()) throw ApiException.invalid("ten", "Không được để trống.");
            checkName(form.ten().trim(), id);
            category.setName(form.ten().trim());
        }
        if (form.mo_ta() != null) category.setDescription(form.mo_ta());
        if (form.thu_tu() != null) category.setSortOrder(form.thu_tu());
        if (form.hien_thi() != null) category.setVisible(form.hien_thi());
    }

    /** Chỉ xóa danh mục chưa có sản phẩm nào (kể cả nháp, đã tắt bán). */
    public void delete(Long id) {
        var category = categories.findById(id).orElseThrow(() -> ApiException.notFound("Không có danh mục này."));
        if (com.group6.freshfruit.util.DefaultFruitTypes.GARDEN.equals(category.getName()))
            throw ApiException.conflict(null,"Không thể xóa danh mục Nhà vườn.");
        // Còn sản phẩm thì không xóa, tránh sản phẩm mất danh mục.
        if (products.countByCategory_Id(id) > 0) throw ApiException.conflict(null, "Danh mục đang có sản phẩm, không xóa được.");
        categories.delete(category);
    }

    /** Báo lỗi nếu tên đã thuộc danh mục khác; exceptId là danh mục đang sửa. */
    private void checkName(String name, Long exceptId) {
        // Bỏ qua chính danh mục đang sửa, để giữ nguyên tên cũ không bị báo trùng.
        categories.findByName(name).filter(c -> !c.getId().equals(exceptId)).ifPresent(c -> {
            throw ApiException.conflict("ten", "Tên danh mục đã tồn tại.");
        });
    }
}
