# Import cấu trúc FreshFruit từ Railway

File: `freshfruit-schema-20261216.sql`, xuất trực tiếp ngày 16/12/2026 từ MySQL **9.7.4** trên Railway.

Gồm **55 bảng, 18 view, 7 function, 1 procedure và 23 trigger**. Giữ kiểu cột, index, khóa ngoại, CHECK và logic trigger/routine hiện tại. Có các cột mới của combo, hợp đồng nhà cung cấp, chứng từ nhập và hoàn tiền. Không có event theo lịch trên DB nguồn.

## Cách nhập

1. Dùng MySQL 9.7.4 hoặc bản tương thích. Đây là DDL MySQL, không dùng cho SQL Server, PostgreSQL hoặc SQLite; chưa xác minh trên MariaDB/MySQL phiên bản cũ.
2. Tạo **DB trống riêng** tên `crms`, charset `utf8mb4`, collation `utf8mb4_0900_ai_ci` bằng công cụ quản lý DB. Có thể dùng tên khác nếu sửa cấu hình kết nối ứng dụng tương ứng.
3. Chọn DB đó, rồi import toàn bộ `freshfruit-schema-20261216.sql`. Với phpMyAdmin: chọn DB ở bên trái → **Nhập** → chọn file → định dạng **SQL** → thực hiện. Với MySQL Workbench: mở kết nối → chọn DB làm default schema → mở file SQL và chạy toàn bộ script.
4. Kiểm tra kết quả có 55 bảng, 18 view, 8 routine và 23 trigger. Khi kiểm tra bằng `SHOW FULL TABLES`, tổng bảng và view là 73.
5. Với code từ PR #43 trở đi, kiểm tra thêm cột `lots.sales_paused`. Bản SQL snapshot này được xuất trước thay đổi đó nên chưa có cột. Cần áp dụng `tools/db/20261216-lot-sales-paused.sql` một lần trên DB mới, hoặc dùng `tools/db/UpdateLotSalesPaused.java` để kiểm tra trước khi thêm cột. Cột `TINYINT(1) NOT NULL DEFAULT 0` phục vụ tạm dừng bán lô; thiếu cột sẽ làm lỗi truy vấn lô và chọn hàng khi đặt đơn. Việc gộp code không tự chạy migration trên Railway.

6. Với tính năng **Đánh giá sản phẩm**, áp dụng thêm `tools/db/20261216-reviews-order-product.sql` (hoặc chạy `tools/db/UpdateReviewsSchema.java --apply`) để bổ sung cột `reviews.order_id`, `reviews.product_id`, `reviews.moderated_at`, ràng buộc duy nhất `uq_reviews_order_product (order_id, product_id)` và index truy vấn. Chưa tự chạy migration này lên Railway nếu chưa có xác nhận.
7. Với tính năng **gắn sản phẩm với nhà cung cấp**, áp dụng thêm `tools/db/20261217-product-supplier.sql` (hoặc chạy `tools/db/UpdateProductSupplier.java --apply`) để thêm cột `products.supplier_id` (NULL, khóa ngoại `suppliers.id`). Thiếu cột này thì `GET /api/quan-tri/nha-cung-cap/san-pham` và `POST /api/quan-tri/phieu-mua` lỗi. Chạy lại an toàn.

8. Một sản phẩm có nhiều nhà cung cấp: áp dụng thêm `tools/db/20261218-supplier-products.sql` (hoặc chạy `tools/db/UpdateSupplierProducts.java --apply`) để tạo bảng `supplier_products` và chép cặp cũ từ `products.supplier_id` và phiếu mua. Thiếu bảng này thì `GET /api/quan-tri/nha-cung-cap/san-pham` và `POST /api/quan-tri/phieu-mua` lỗi. Chạy lại an toàn.

Railway dùng chung đã được bổ sung cột `lots.sales_paused` ngày 16/12/2026 sau khi người dùng xác nhận; đã kiểm tra `/api/trang-chu` và `/api/san-pham` trả HTTP 200. DB riêng tạo từ snapshot vẫn cần thực hiện bước 5 nếu chưa có cột.

File không ép `CREATE DATABASE`/`USE`, không có lệnh xóa bảng và không được thiết kế để chạy đè lên DB đang có đối tượng. Nếu import lỗi giữa chừng, DDL có thể đã được áp dụng một phần; nên sửa nguyên nhân rồi thử lại trên một DB trống khác. MySQL không rollback toàn bộ script DDL.

Tài khoản import cần quyền tạo bảng/khóa ngoại, view, function/procedure và trigger. Nếu hosting báo thiếu quyền `TRIGGER`, `CREATE ROUTINE` hoặc lỗi binary logging khi tạo function, cần quản trị viên DB cấp quyền/cấu hình phù hợp; bỏ trigger sẽ làm mất kiểm tra kho và lịch sử đơn hàng.

## Dữ liệu và tài khoản

- **Chỉ có cấu trúc**, không có dòng dữ liệu, mật khẩu, thông tin kết nối, quyền người dùng MySQL hay tài khoản `DEFINER` của Railway. Những câu INSERT/UPDATE bên trong định nghĩa trigger vẫn được giữ vì đó là logic nghiệp vụ, không phải dữ liệu xuất ra.
- Để chạy ứng dụng trên DB mới, vẫn cần dữ liệu nền như `lookup_values`, vai trò, cửa hàng, cấu hình, tài khoản, vùng giao hàng và catalog. Importer trong `tools/demo/DemoData.java` yêu cầu dữ liệu nền/catalog có sẵn; không phải bộ khởi tạo cho DB trống.
- Nếu các bạn chỉ muốn kết nối **DB Railway dùng chung**, không import file này vào Railway; dùng cấu hình kết nối riêng được chia sẻ cho nhóm.
- Bảng `reviews` vẫn nằm trong file vì còn tồn tại trên Railway, dù tính năng đánh giá đã được bỏ khỏi ứng dụng.

## Kiểm tra đã thực hiện

Đã lấy DDL bằng `SHOW CREATE` trực tiếp từ DB nguồn; kiểm đủ 104 đối tượng, thứ tự phụ thuộc giữa các view, delimiter của routine/trigger, cột mới và loại bỏ tên schema/DEFINER của nguồn. File UTF-8 không BOM. Không thay đổi dữ liệu hoặc cấu trúc Railway.

**Chưa chạy thử import trên một MySQL trống độc lập.** Bản xuất này cũng không phải bản sao lưu dữ liệu nghiệp vụ.

Railway shared DB: reviews migration was applied on 16/12/2026 after user authorization; all three columns and unique/index constraints verified. New private DBs imported from snapshot must still apply step 6.
