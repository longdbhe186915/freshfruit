package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.ProductVariant;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Đọc/ghi biến thể. */
public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    List<ProductVariant> findByProduct_IdOrderById(Long productId);

    /** Lấy biến thể đang bán của toàn bộ danh sách sản phẩm trong một lượt. */
    @Query("SELECT v FROM ProductVariant v JOIN FETCH v.unit "
            + "WHERE v.product.id IN :productIds AND v.statusCode = 'on_sale' ORDER BY v.id")
    List<ProductVariant> findSellingByProductIds(@Param("productIds") List<Long> productIds);

    long countByProduct_Id(Long productId);

    long countByProduct_IdAndStatusCode(Long productId, String statusCode);

    /** Tồn thực tế lấy từ view của DB (cộng mọi lô). */
    @Query(value = "SELECT COALESCE(SUM(on_hand), 0) FROM v_stock_by_lot_variant WHERE variant_id = :id", nativeQuery = true)
    BigDecimal stockOnHand(@Param("id") Long variantId);

    /** Biến thể đã vào phiếu kho hoặc đơn hàng thì không được đổi quy cách. */
    @Query(value = """
            SELECT (SELECT COUNT(*) FROM stock_document_lines WHERE variant_id = :id)
                 + (SELECT COUNT(*) FROM order_items WHERE variant_id = :id)""", nativeQuery = true)
    long usageCount(@Param("id") Long variantId);
}
