package com.group6.freshfruit.repository;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Quan hệ sản phẩm - nhà cung cấp, lưu ở products.supplier_id (NULL = chưa gắn).
 * Đọc/ghi bằng SQL thẳng, không qua entity Product, để cửa hàng không phụ thuộc cột này.
 */
@Repository
public class SupplierProductRepository {

    private final JdbcClient jdbc;

    SupplierProductRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Mọi sản phẩm kèm nhà cung cấp hiện tại; da_nhap = đã từng có dòng phiếu mua (khi đó không đổi được nữa). */
    public List<Map<String, Object>> listAll() {
        return jdbc.sql("""
                SELECT p.id, p.name AS ten, p.supplier_id AS ncc_id, s.name AS ten_ncc,
                       EXISTS (SELECT 1 FROM purchase_receipt_lines l WHERE l.product_id = p.id) AS da_nhap
                FROM products p LEFT JOIN suppliers s ON s.id = p.supplier_id
                ORDER BY p.name""").query().listOfRows();
    }

    /** Sản phẩm trong danh sách (khóa dòng để kiểm và ghi nhất quán): {id, ncc_id, da_nhap}. */
    public List<Map<String, Object>> lockProducts(List<Long> ids) {
        return jdbc.sql("""
                SELECT p.id, p.name AS ten, p.supplier_id AS ncc_id,
                       EXISTS (SELECT 1 FROM purchase_receipt_lines l WHERE l.product_id = p.id) AS da_nhap
                FROM products p WHERE p.id IN (:ids) FOR UPDATE""").param("ids", ids).query().listOfRows();
    }

    public void assign(long supplierId, List<Long> productIds) {
        jdbc.sql("UPDATE products SET supplier_id = :s WHERE id IN (:ids)")
                .param("s", supplierId).param("ids", productIds).update();
    }

    public void unassign(List<Long> productIds) {
        jdbc.sql("UPDATE products SET supplier_id = NULL WHERE id IN (:ids)").param("ids", productIds).update();
    }

    public boolean belongs(long productId, long supplierId) {
        return jdbc.sql("SELECT COUNT(*) FROM products WHERE id = ? AND supplier_id = ? FOR SHARE")
                .params(productId, supplierId).query(Long.class).single() > 0;
    }
}
