-- Xóa TOÀN BỘ danh mục, sản phẩm, biến thể, giá, ảnh, nhà cung cấp. Người dùng tự chạy.
-- Chạy qua "mysql ... < file": lỗi ở câu nào thì dừng, chưa COMMIT nên không mất gì.
START TRANSACTION;
DELETE FROM variant_prices;
DELETE FROM product_variants;
DELETE FROM product_images;
DELETE FROM product_seasons;
DELETE FROM products;
DELETE FROM categories;
DELETE FROM suppliers;
COMMIT;
SELECT (SELECT COUNT(*) FROM categories) AS danh_muc, (SELECT COUNT(*) FROM products) AS san_pham,
       (SELECT COUNT(*) FROM suppliers) AS nha_cung_cap;
