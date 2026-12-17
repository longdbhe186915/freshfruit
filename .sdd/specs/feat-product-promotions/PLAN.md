# Khuyến mãi trên Hieu

Hiếu yêu cầu triển khai trực tiếp trên nhánh hiện tại.

1. Bổ sung tên, phiên bản, mốc kết thúc dự kiến vào `Promotion` và kiểm tra `PromotionRequest`. Giữ phép tính tiền của `PromotionPricing` cho cả lịch cũ.
2. `ProductVariantController` chuyển danh tính đăng nhập cho `ProductVariantService`. Kiểm tra shop qua `users`, `products` và `product_variants`. Dùng giá từ `v_current_prices`, kiểm tra tồn đủ bán bằng `sellableLots` và `StorefrontStock.variant` trước khi lưu. Bỏ chọn sự kiện.
3. Trong transaction sẵn có của service, `VariantPriceRepository` khóa SKU và lịch, đối chiếu phiên bản và giờ máy chủ. Chỉ ghi `app_settings` theo shop và SKU. Xóa lịch tương lai, kết thúc lịch đang chạy hoặc đổi khóa lưu lịch đã hết trước khi đặt lịch mới. Ghi thiếu dòng phải rollback.
4. Cập nhật `khuyen-mai.js` và mô tả màn hình, giữ form, xác nhận và CSRF dùng chung. Kiểm thử JUnit, MockMvc và Node cho tiền, quyền, lịch cũ, biên thời gian, phiên bản, lưu lịch sử và thao tác trên màn hình.
