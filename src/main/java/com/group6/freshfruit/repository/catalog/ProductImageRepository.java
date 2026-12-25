package com.group6.freshfruit.repository.catalog;

import com.group6.freshfruit.entity.catalog.ProductImage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Đọc/ghi ảnh sản phẩm. */
public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    /** Ảnh của một sản phẩm theo thứ tự thêm. */
    List<ProductImage> findByProductIdOrderById(Long productId);

    /** Lấy ảnh của toàn bộ danh sách sản phẩm trong một lượt, giữ thứ tự ảnh ổn định. */
    List<ProductImage> findByProductIdInOrderByProductIdAscIdAsc(List<Long> productIds);

    /** Bỏ ảnh đại diện cũ trước khi đặt ảnh mới (DB chỉ cho một ảnh đại diện mỗi sản phẩm). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ProductImage i SET i.primaryImage = false WHERE i.productId = :productId")
    void clearPrimary(@Param("productId") Long productId);
}
