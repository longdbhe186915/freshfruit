# Xóa dữ liệu mẫu danh mục sản phẩm

Người dùng tự chạy trên DB `crms` ở máy mình. Agent không chạy. **Chưa chạy thử.**

**Cảnh báo:** script xóa vĩnh viễn TOÀN BỘ sản phẩm, biến thể, giá, ảnh, danh mục và nhà cung cấp, kể cả bản ghi bạn tự thêm. Sao lưu trước:

```
mysqldump -u root -p crms > crms-backup.sql
```

Chạy bằng `mysql` dòng lệnh (không dùng `--force`). Nếu một câu báo lỗi (sản phẩm đã vào phiếu kho, đơn hàng, hoặc trigger chặn), gõ `ROLLBACK;` và không gõ `COMMIT;`.

```sql
START TRANSACTION;
DELETE FROM variant_prices;
DELETE FROM product_variants;
DELETE FROM product_images;
DELETE FROM product_seasons;
DELETE FROM products;
DELETE FROM categories;
DELETE FROM suppliers;
```

Không có lỗi nào thì:

```sql
COMMIT;
```

Giữ lại: tài khoản, vai trò, loại cây, đơn vị cân.
