package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.UpdateSupplierRequest;
import com.group6.freshfruit.dto.AddSupplierRequest;
import com.group6.freshfruit.dto.SupplierDto;
import com.group6.freshfruit.entity.Supplier;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.SupplierRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc nhà cung cấp: số điện thoại không trùng.
 * LUỒNG: shop-owner/nha-cung-cap.js -> SupplierController -> SupplierService -> SupplierRepository.
 */
@Service
@Transactional
public class SupplierService {

    private final SupplierRepository suppliers;
    private final ProductRepository products;

    SupplierService(SupplierRepository suppliers, ProductRepository products) {
        this.suppliers = suppliers;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<SupplierDto> list() {
        return suppliers.findAllByOrderByName().stream()
                .map(s -> new SupplierDto(s.getId(), s.getName(), s.getPhone(), s.getAddress(), s.isActive())).toList();
    }

    public Long create(AddSupplierRequest form) {
        checkPhone(form.sdt(), null);
        var supplier = new Supplier();
        supplier.setShopId(products.shopId());
        supplier.setName(form.ten().trim());
        supplier.setPhone(form.sdt());
        supplier.setAddress(form.dia_chi().trim());
        supplier.setActive(true);
        return suppliers.save(supplier).getId();
    }

    public void update(Long id, UpdateSupplierRequest form) {
        var supplier = suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Không có nhà cung cấp này."));
        if (form.sdt() != null) {
            checkPhone(form.sdt(), id);
            supplier.setPhone(form.sdt());
        }
        if (form.ten() != null) supplier.setName(form.ten());
        if (form.dia_chi() != null) supplier.setAddress(form.dia_chi());
        if (form.hoat_dong() != null) supplier.setActive(form.hoat_dong());
    }

    private void checkPhone(String phone, Long exceptId) {
        suppliers.findByPhone(phone).filter(s -> !s.getId().equals(exceptId)).ifPresent(s -> {
            throw ApiException.conflict("sdt", "Số điện thoại đã thuộc nhà cung cấp khác.");
        });
    }
}
