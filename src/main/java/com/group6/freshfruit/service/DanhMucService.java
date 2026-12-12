package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.DanhMucDto;
import com.group6.freshfruit.dto.SuaDanhMucRequest;
import com.group6.freshfruit.entity.DanhMuc;
import com.group6.freshfruit.repository.DanhMucRepository;
import com.group6.freshfruit.repository.SanPhamRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc danh mục: tên không trùng, danh mục mới xếp cuối.
 * LUỒNG: shop-owner/danh-muc.js -> DanhMucController -> DanhMucService -> DanhMucRepository.
 */
@Service
@Transactional
public class DanhMucService {

    private final DanhMucRepository categories;
    private final SanPhamRepository products;

    DanhMucService(DanhMucRepository categories, SanPhamRepository products) {
        this.categories = categories;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<DanhMucDto> list() {
        return categories.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(c -> new DanhMucDto(c.getId(), c.getName(), c.getDescription(), c.getSortOrder(), c.isVisible(),
                        products.countByCategory_Id(c.getId())))
                .toList();
    }

    public Long create(String name, String description) {
        checkName(name, null);
        var category = new DanhMuc();
        category.setShopId(products.shopId());
        category.setName(name);
        category.setDescription(description);
        category.setSortOrder(categories.findAll().stream().mapToInt(DanhMuc::getSortOrder).max().orElse(0) + 1);
        category.setVisible(true);
        return categories.save(category).getId();
    }

    /** Chỉ cần sửa entity: hết giao dịch, JPA tự ghi xuống DB. */
    public void update(Long id, SuaDanhMucRequest form) {
        var category = categories.findById(id).orElseThrow(() -> LoiApiException.notFound("Không có danh mục này."));
        if (form.ten() != null) {
            if (form.ten().isBlank()) throw LoiApiException.invalid("ten", "Không được để trống.");
            checkName(form.ten().trim(), id);
            category.setName(form.ten().trim());
        }
        if (form.mo_ta() != null) category.setDescription(form.mo_ta());
        if (form.thu_tu() != null) category.setSortOrder(form.thu_tu());
        if (form.hien_thi() != null) category.setVisible(form.hien_thi());
    }

    private void checkName(String name, Long exceptId) {
        categories.findByName(name).filter(c -> !c.getId().equals(exceptId)).ifPresent(c -> {
            throw LoiApiException.conflict("ten", "Tên danh mục đã tồn tại.");
        });
    }
}
