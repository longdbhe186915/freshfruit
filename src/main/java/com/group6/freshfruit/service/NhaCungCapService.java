package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.SuaNhaCungCapRequest;
import com.group6.freshfruit.dto.ThemNhaCungCapRequest;
import com.group6.freshfruit.dto.NhaCungCapDto;
import com.group6.freshfruit.entity.NhaCungCap;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.NhaCungCapRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc nhà cung cấp: số điện thoại không trùng.
 * LUỒNG: shop-owner/nha-cung-cap.js -> NhaCungCapController -> NhaCungCapService -> NhaCungCapRepository.
 */
@Service
@Transactional
public class NhaCungCapService {

    private final NhaCungCapRepository suppliers;
    private final SanPhamRepository products;

    NhaCungCapService(NhaCungCapRepository suppliers, SanPhamRepository products) {
        this.suppliers = suppliers;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<NhaCungCapDto> list() {
        return suppliers.findAllByOrderByName().stream()
                .map(s -> new NhaCungCapDto(s.getId(), s.getName(), s.getPhone(), s.getAddress(), s.isActive())).toList();
    }

    public Long create(ThemNhaCungCapRequest form) {
        checkPhone(form.sdt(), null);
        var supplier = new NhaCungCap();
        supplier.setShopId(products.shopId());
        supplier.setName(form.ten().trim());
        supplier.setPhone(form.sdt());
        supplier.setAddress(form.dia_chi().trim());
        supplier.setActive(true);
        return suppliers.save(supplier).getId();
    }

    public void update(Long id, SuaNhaCungCapRequest form) {
        var supplier = suppliers.findById(id).orElseThrow(() -> LoiApiException.notFound("Không có nhà cung cấp này."));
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
            throw LoiApiException.conflict("sdt", "Số điện thoại đã thuộc nhà cung cấp khác.");
        });
    }
}
