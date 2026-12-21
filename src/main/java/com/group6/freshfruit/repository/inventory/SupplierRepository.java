package com.group6.freshfruit.repository.inventory;

import com.group6.freshfruit.entity.inventory.Supplier;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc/ghi nhà cung cấp. */
public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    List<Supplier> findAllByOrderByName();

    Optional<Supplier> findByPhone(String phone);

    Optional<Supplier> findByNameIgnoreCase(String name);
}
