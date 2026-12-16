-- Migration chức năng Đánh giá sản phẩm trên bảng reviews sẵn có.
-- Khuyến nghị chạy qua `tools/db/UpdateReviewsSchema.java --apply` (tự kiểm tra idempotent và chặn nếu có dữ liệu trùng/không tương thích).
-- Không chạy trực tiếp trên Railway nếu chưa được phép trong phiên làm việc; không xóa dữ liệu cũ.

-- BƯỚC 1: Kiểm tra trước khi thêm cột/ràng buộc (nếu chạy thủ công từng bước trong MySQL Workbench / phpMyAdmin)
-- 1a. Kiểm tra các dòng đánh giá gốc đang không trỏ tới sản phẩm mua lẻ (ví dụ dòng combo hoặc thiếu biến thể):
SELECT COUNT(*) AS incompatible_root_reviews
FROM reviews r
LEFT JOIN order_items oi ON oi.id = r.order_item_id
LEFT JOIN product_variants pv ON pv.id = oi.variant_id
WHERE r.parent_review_id IS NULL
  AND (r.order_item_id IS NULL OR oi.id IS NULL OR oi.variant_id IS NULL OR pv.product_id IS NULL);

-- 1b. Kiểm tra trùng lặp (order_id, product_id) trước khi đặt UNIQUE:
SELECT oi.order_id, pv.product_id, COUNT(*) AS duplicate_count
FROM reviews r
JOIN order_items oi ON oi.id = r.order_item_id
JOIN product_variants pv ON pv.id = oi.variant_id
WHERE r.parent_review_id IS NULL
GROUP BY oi.order_id, pv.product_id
HAVING COUNT(*) > 1;

-- 1c. Kiểm tra dòng bị ẩn nhưng thiếu người thao tác hoặc lý do:
SELECT COUNT(*) AS invalid_hidden_reviews
FROM reviews
WHERE parent_review_id IS NULL
  AND is_hidden = 1
  AND (moderated_by IS NULL OR moderation_reason IS NULL OR CHAR_LENGTH(TRIM(moderation_reason)) = 0);

-- Nếu cả 3 kiểm tra trên đều bằng 0 (không có dòng trả về ở 1b), thực hiện các bước sau:

-- BƯỚC 2: Bổ sung cột còn thiếu
ALTER TABLE reviews
    ADD COLUMN order_id BIGINT UNSIGNED NULL AFTER order_item_id,
    ADD COLUMN product_id BIGINT UNSIGNED NULL AFTER order_id,
    ADD COLUMN moderated_at DATETIME(3) NULL AFTER moderation_reason;

-- BƯỚC 3: Điền dữ liệu khóa từ order_items & product_variants cho các đánh giá hiện có
UPDATE reviews r
JOIN order_items oi ON oi.id = r.order_item_id
JOIN product_variants pv ON pv.id = oi.variant_id
SET r.order_id = COALESCE(r.order_id, oi.order_id),
    r.product_id = COALESCE(r.product_id, pv.product_id)
WHERE r.parent_review_id IS NULL
  AND (r.order_id IS NULL OR r.product_id IS NULL);

UPDATE reviews
SET moderated_at = COALESCE(updated_at, created_at)
WHERE (is_hidden = 1 OR moderated_by IS NOT NULL)
  AND moderated_at IS NULL;

-- BƯỚC 4: Thêm khóa ngoại, ràng buộc UNIQUE chống đánh giá trùng (order_id, product_id) và index truy vấn
ALTER TABLE reviews
    ADD CONSTRAINT fk_reviews_order FOREIGN KEY (order_id) REFERENCES orders (id),
    ADD CONSTRAINT fk_reviews_product FOREIGN KEY (product_id) REFERENCES products (id),
    ADD UNIQUE KEY uq_reviews_order_product (order_id, product_id),
    ADD KEY idx_reviews_product_public (product_id, is_hidden, deleted_at, parent_review_id, created_at, id),
    ADD KEY idx_reviews_admin_list (is_hidden, created_at, id);
