package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.SanPham;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Đọc/ghi sản phẩm. */
public interface SanPhamRepository extends JpaRepository<SanPham, Long> {

    List<SanPham> findAllByOrderByIdDesc();

    /** Cửa hàng chỉ lấy sản phẩm đang bán thuộc danh mục đang hiển thị. */
    @Query("SELECT DISTINCT p FROM SanPham p JOIN FETCH p.category c LEFT JOIN FETCH p.seasons "
            + "WHERE p.statusCode = 'on_sale' AND c.visible = true ORDER BY p.id DESC")
    List<SanPham> findStorefrontProducts();

    List<SanPham> findByName(String name);

    long countByCategory_Id(Long categoryId);

    /** Hệ thống chỉ có một cửa hàng. */
    @Query(value = "SELECT id FROM shops ORDER BY id LIMIT 1", nativeQuery = true)
    long shopId();
}
