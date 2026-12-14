package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.Product;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Đọc/ghi sản phẩm. */
public interface ProductRepository extends JpaRepository<Product, Long> {

    List<Product> findAllByOrderByIdDesc();

    List<Product> findByName(String name);

    long countByCategory_Id(Long categoryId);

    /** Hệ thống chỉ có một cửa hàng. */
    @Query(value = "SELECT id FROM shops ORDER BY id LIMIT 1", nativeQuery = true)
    long shopId();
}
