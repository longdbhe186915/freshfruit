package com.group6.freshfruit.repository.inventory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Quan hệ nhiều-nhiều sản phẩm - nhà cung cấp, lưu ở bảng supplier_products (cột products.supplier_id cũ không dùng nữa).
 * Đọc/ghi bằng SQL thẳng, không qua entity Product, để cửa hàng không phụ thuộc bảng này.
 */
@Repository
public class SupplierProductRepository {

    private final JdbcClient jdbc;

    SupplierProductRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Mọi sản phẩm kèm danh sách id nhà cung cấp đã gắn: {id, ten, ncc_ids}. */
    public List<Map<String, Object>> listAll() {
        var out = new ArrayList<Map<String, Object>>();
        for (var row : jdbc.sql("""
                SELECT p.id, p.name AS ten, GROUP_CONCAT(sp.supplier_id ORDER BY sp.supplier_id) AS ncc_ids
                FROM products p LEFT JOIN supplier_products sp ON sp.product_id = p.id
                GROUP BY p.id, p.name ORDER BY p.name""").query().listOfRows()) {
            var item = new LinkedHashMap<String, Object>();
            item.put("id", row.get("id"));
            item.put("ten", row.get("ten"));
            item.put("ncc_ids", row.get("ncc_ids") == null ? List.of()
                    : Arrays.stream(row.get("ncc_ids").toString().split(",")).map(Long::valueOf).toList());
            out.add(item);
        }
        return out;
    }

    /** Id sản phẩm đang gắn với nhà cung cấp. */
    public List<Long> productIdsOf(long supplierId) {
        return jdbc.sql("SELECT product_id FROM supplier_products WHERE supplier_id = ?").param(supplierId).query(Long.class).list();
    }

    /** Trong các id đã cho, những id có sản phẩm thật. */
    public List<Long> existing(List<Long> productIds) {
        return jdbc.sql("SELECT id FROM products WHERE id IN (:ids)").param("ids", productIds).query(Long.class).list();
    }

    /** Gắn thêm sản phẩm cho nhà cung cấp; cặp đã gắn rồi thì bỏ qua. */
    public void add(long supplierId, List<Long> productIds) {
        jdbc.sql("INSERT IGNORE INTO supplier_products (supplier_id, product_id) SELECT :s, id FROM products WHERE id IN (:ids)")
                .param("s", supplierId).param("ids", productIds).update();
    }

    /** Gỡ sản phẩm khỏi nhà cung cấp. */
    public void remove(long supplierId, List<Long> productIds) {
        jdbc.sql("DELETE FROM supplier_products WHERE supplier_id = :s AND product_id IN (:ids)")
                .param("s", supplierId).param("ids", productIds).update();
    }

    /** Sản phẩm có gắn với nhà cung cấp này không, dùng khi lập phiếu mua. FOR SHARE: khóa dòng đó đến khi lưu xong phiếu. */
    public boolean belongs(long productId, long supplierId) {
        return jdbc.sql("SELECT COUNT(*) FROM supplier_products WHERE product_id = ? AND supplier_id = ? FOR SHARE")
                .params(productId, supplierId).query(Long.class).single() > 0;
    }
}
