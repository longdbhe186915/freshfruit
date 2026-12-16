package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.VariantPrice;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Giá bán. Giá hiện hành do view v_current_prices tính. */
public interface VariantPriceRepository extends JpaRepository<VariantPrice, Long> {

    @Query(value = "SELECT price FROM v_current_prices WHERE variant_id = :id", nativeQuery = true)
    Optional<BigDecimal> currentPrice(@Param("id") Long variantId);

    /** Giá hiện hành cho nhiều biến thể, dùng cùng view với currentPrice để giữ quy tắc giá. */
    @Query(value = "SELECT variant_id AS variantId, price AS price FROM v_current_prices "
            + "WHERE variant_id IN (:ids)", nativeQuery = true)
    List<CurrentPriceRow> currentPrices(@Param("ids") List<Long> variantIds);

    interface CurrentPriceRow {
        Long getVariantId();
        BigDecimal getPrice();
    }

    /** Thời điểm lấy theo giờ DB để khớp view; người đổi tra theo email đăng nhập. */
    @Modifying
    @Query(value = """
            INSERT INTO variant_prices (variant_id, price, effective_from, changed_by)
            SELECT :variantId, :price, NOW(3), id FROM users WHERE email = :email""", nativeQuery = true)
    void add(@Param("variantId") Long variantId, @Param("price") BigDecimal price, @Param("email") String email);

    @Query(value = """
            SELECT DATE_FORMAT(vp.effective_from, '%Y-%m-%dT%H:%i:%s') AS thoiDiem, v.sku AS sku, u.full_name AS nguoiDoi, vp.price AS giaMoi,
                   LAG(vp.price) OVER (PARTITION BY vp.variant_id ORDER BY vp.effective_from) AS giaCu
            FROM variant_prices vp
            JOIN product_variants v ON v.id = vp.variant_id
            JOIN users u ON u.id = vp.changed_by
            WHERE v.product_id = :productId ORDER BY vp.effective_from DESC""", nativeQuery = true)
    List<PriceRow> history(@Param("productId") Long productId);

    interface PriceRow {
        String getThoiDiem(); // chuỗi đúng giờ DB ghi, không đổi múi giờ
        String getSku();
        String getNguoiDoi();
        BigDecimal getGiaMoi();
        BigDecimal getGiaCu();
    }
}
