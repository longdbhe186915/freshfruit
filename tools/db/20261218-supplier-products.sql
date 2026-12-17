-- Chạy bằng tools/db/UpdateSupplierProducts.java (kiểm bảng trước khi tạo, chạy lại an toàn).
-- Quan hệ nhiều-nhiều: một nhà cung cấp cung cấp nhiều sản phẩm, một sản phẩm có nhiều nhà cung cấp.
-- Phiếu mua chỉ nhận sản phẩm đã gắn với nhà cung cấp đã chọn. Cột products.supplier_id (20261217) không dùng nữa, giữ nguyên để không mất dữ liệu.
CREATE TABLE supplier_products (
    supplier_id BIGINT UNSIGNED NOT NULL,
    product_id  BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (supplier_id, product_id),
    KEY idx_supplier_products_product (product_id),
    CONSTRAINT fk_supplier_products_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_supplier_products_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB;

-- Dữ liệu cũ: cặp từ products.supplier_id và cặp đã có dòng phiếu mua.
INSERT IGNORE INTO supplier_products (supplier_id, product_id)
SELECT supplier_id, id FROM products WHERE supplier_id IS NOT NULL;
INSERT IGNORE INTO supplier_products (supplier_id, product_id)
SELECT DISTINCT r.supplier_id, l.product_id
FROM purchase_receipt_lines l JOIN purchase_receipts r ON r.id = l.receipt_id;
