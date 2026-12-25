package com.group6.freshfruit.repository.inventory;

import com.group6.freshfruit.entity.inventory.Supplier;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc/ghi nhà cung cấp. */
public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    /** Mọi nhà cung cấp, sắp theo tên. Spring Data tự sinh SQL từ tên hàm. */
    List<Supplier> findAllByOrderByName();

    /** Tìm theo số điện thoại, dùng để kiểm trùng. */
    Optional<Supplier> findByPhone(String phone);

    /** Tìm theo tên, không phân biệt hoa thường, dùng để kiểm trùng. */
    Optional<Supplier> findByNameIgnoreCase(String name);
}
