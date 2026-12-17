# Khuyến mãi trên Hieu

Hiếu yêu cầu triển khai trực tiếp trên nhánh hiện tại.

## Sự kiện chung

- Dùng PromotionEventController, PromotionEventService và VariantPriceRepository. Khóa theo shop trước khi đọc lịch để tránh hai người đồng thời tạo sự kiện trùng sản phẩm. Ghi từng biến thể trong cùng transaction, rollback nếu sai phiên bản, sai số dòng, giá hoặc tồn không hợp lệ.
- Đọc các lịch cùng SKU theo nhóm trong truy vấn giá, chọn đúng lịch tại thời điểm lấy giá bằng PromotionPricing. Dùng chung với giỏ. Không đổi schema, bảng chiến dịch hoặc snapshot đơn.
- Dùng giao diện chung của Shop Owner và nhóm tên quả dùng chung với cửa hàng. Test JUnit, MockMvc, Node cho lựa chọn nhiều quả, giá, trùng sản phẩm, biên giờ và quyền.

## Nền tảng lịch theo quy cách

1. Bổ sung tên, phiên bản, mốc kết thúc dự kiến vào `Promotion` và kiểm tra `PromotionRequest`. Giữ phép tính tiền của `PromotionPricing` cho cả lịch cũ.
2. `ProductVariantController` chuyển danh tính đăng nhập cho `ProductVariantService`. Kiểm tra shop qua `users`, `products` và `product_variants`. Dùng giá từ `v_current_prices`, kiểm tra tồn đủ bán bằng `sellableLots` và `StorefrontStock.variant` trước khi lưu. Bỏ chọn sự kiện.
3. Trong transaction sẵn có của service, `VariantPriceRepository` khóa SKU và lịch, đối chiếu phiên bản và giờ máy chủ. Chỉ ghi `app_settings` theo shop và SKU. Xóa lịch tương lai, kết thúc lịch đang chạy hoặc đổi khóa lưu lịch đã hết trước khi đặt lịch mới. Ghi thiếu dòng phải rollback.
4. Cập nhật `khuyen-mai.js` và mô tả màn hình, giữ form, xác nhận và CSRF dùng chung. Kiểm thử JUnit, MockMvc và Node cho tiền, quyền, lịch cũ, biên thời gian, phiên bản, lưu lịch sử và thao tác trên màn hình.
