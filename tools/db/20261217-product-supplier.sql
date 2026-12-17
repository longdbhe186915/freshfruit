-- Chạy bằng tools/db/UpdateProductSupplier.java (kiểm cột trước khi ALTER, chạy lại an toàn).
-- Mỗi sản phẩm thuộc tối đa một nhà cung cấp; phiếu mua chỉ nhận sản phẩm của nhà cung cấp đã chọn.
-- Cột NULL nên sản phẩm cũ và code cũ chạy như trước; sản phẩm chưa gắn thì chưa nhập được.
ALTER TABLE products
    ADD COLUMN supplier_id BIGINT UNSIGNED NULL,
    ADD KEY fk_products_supplier (supplier_id),
    ADD CONSTRAINT fk_products_supplier FOREIGN KEY (supplier_id)
        REFERENCES suppliers (id) ON DELETE RESTRICT ON UPDATE RESTRICT;
