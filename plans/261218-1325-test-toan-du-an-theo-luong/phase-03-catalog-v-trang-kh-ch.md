---
phase: 3
title: "Catalog và trang khách"
status: pending
priority: P2
dependencies: [1]
---

# Phase 3: Catalog và trang khách

## Overview
Luồng guest xem trang chủ, danh sách, chi tiết sản phẩm, tìm kiếm, khuyến mãi, combo, hạn dùng và tồn hiển thị.

## Requirements
- Spec: `feat-product-promotions`, `feat-voucher-tiers`; tài liệu `docs/api/product-promotions.md`.
- Tồn hiển thị = gói đã đóng + phần nguyên của kg thô chia kg mỗi gói (`StorefrontStock`).

## Related Code Files
- Test tự động: `HomePageControllerTest`, `StorefrontStockTest`, `StorefrontProductDbTest` (đang lỗi, cần bean `PromotionPricing`), `CatalogListBatchTest`, `ProductVariantPromotionTest`, `PromotionPricingTest`, `PromotionScopeDbTest`, `PromotionEventServiceTest`, `ComboServiceTest`, `TextSearchTest`, `CategoryRuleTest`, `TraceabilityTest`.

## Implementation Steps
1. Chạy các lớp test trên. `StorefrontProductDbTest` lỗi: báo cáo, không sửa nếu người dùng chưa duyệt.
2. UI: trang chủ, lọc danh mục, tìm kiếm có dấu/không dấu, chi tiết sản phẩm (giá, quy cách, hạn dùng, truy xuất nguồn gốc).
3. UI: sản phẩm hết hàng, danh mục ẩn, sản phẩm nháp không hiện, khuyến mãi theo thời gian.
4. So giá và tồn trên trang với kết quả `v_stock_by_lot_variant` cho 2 sản phẩm.

## Success Criteria
- [ ] Giá, tồn, hạn dùng trên giao diện khớp DB.
- [ ] Sản phẩm không đủ điều kiện (nháp, danh mục ẩn, hết hạn) không hiện ra.

## Risk Assessment
- Dữ liệu mẫu có thể thiếu ảnh hoặc lô còn hạn: ghi rõ "dữ liệu mẫu" trong báo cáo.
