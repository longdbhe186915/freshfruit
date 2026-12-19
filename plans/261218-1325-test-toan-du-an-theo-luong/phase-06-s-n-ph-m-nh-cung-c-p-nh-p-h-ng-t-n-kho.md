---
phase: 6
title: "Sản phẩm, nhà cung cấp, nhập hàng, tồn kho"
status: pending
priority: P1
dependencies: [1]
---

# Phase 6: Sản phẩm, nhà cung cấp, nhập hàng, tồn kho

## Overview
Luồng shop-owner và staff về sản phẩm, biến thể, nhà cung cấp, phiếu mua, lô, phiếu kho. Đây là phần của TanPTH; đã có 3 file test D/E/F.

## Requirements
- Spec: `feat-kho`, `feat-ncc-san-pham` (đã cũ: ghi một nhà cung cấp một sản phẩm và khóa khi đã nhập, nhưng code là nhiều-nhiều và không khóa). `docs/TAN-SUPPLIER-DOCUMENTS.md`.
- Chủ shop không lập được phiếu kho (403 theo `SecurityConfig.java:92`), đúng với test `shopOwnerCannotCreateStockSlip`.

## Related Code Files
- Test tự động (đã chạy, đều qua): `SupplierProductRuleTest`, `ProductVariantPriceFloorTest`, `CategoryRuleTest`, `StockAdjustByKgTest`, `StorefrontStockTest`, `ExpiredStockDisposalTest`, `ExpiredLotSchedulerTest`, `SupplierProductApiPermissionTest`, `PurchaseReceiptApiPermissionTest`, `InventoryApiPermissionTest`. Chưa chạy: `StockCostSnapshotDbTest`, `StockCostReconciliationDbTest` (lỗi), `ProductStockDetailDbTest`, `ProductStockThresholdDbTest`, `OrderCostWarningDbTest`.
- Kết quả đã điền: `docs/test/E_Integration_Test_TanPTH.xlsx` (14 Passed, 47 Pending).

## Implementation Steps
1. Chạy 5 lớp DB test chưa chạy, trên `freshfruit_etest`.
2. Chạy tay 47 case Pending ở file E theo thứ tự: sản phẩm và biến thể, nhà cung cấp và phiếu mua (QC, hợp đồng, link Drive), lô và phiếu kho.
3. Chạy tay 17 case file F: nhập hàng đến lúc khách mua được; bán hàng đến xuất kho, hao hụt, kiểm kê.
4. Điền Passed/Failed, ngày test, tên người test vào E và F. Case lỗi ghi Failed kèm mô tả.
5. Cập nhật `feat-ncc-san-pham/SPEC.md` và `feat-kho/SPEC.md` cho khớp code (cần người dùng duyệt vì là spec đã duyệt).

## Success Criteria
- [ ] File E và F không còn case Pending.
- [ ] Số liệu thống kê trong Excel khớp danh sách case.

## Risk Assessment
- Phiếu kho, lô, phiếu mua không xóa được; chỉ chạy trên schema test.
