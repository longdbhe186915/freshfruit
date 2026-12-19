---
phase: 5
title: "Xử lý đơn, kho, giao hàng"
status: pending
priority: P1
dependencies: [4]
---

# Phase 5: Xử lý đơn, kho, giao hàng

## Overview
Luồng staff xử lý đơn và xuất kho, field-staff giao hàng, COD, bàn giao, đổi lịch, trả hàng về kho.

## Requirements
- Spec: `feat-giao-hang`, `feat-kho`. Trạng thái đơn do trigger DB giữ.
- Luồng hoàn hàng: người dùng đã nói không quan tâm. `staff/hoan-hang.js` gọi endpoint không tồn tại; ghi nhận nhưng không ưu tiên.

## Related Code Files
- Test tự động: `DeliveryCodControllerTest`, `DeliveryCodServiceTest`, `DeliveryDetailTest`, `DeliveryDetailControllerTest`, `DeliveryDetailRepositoryTest`, `DeliveryHandoverControllerTest`, `DeliveryHandoverServiceTest`, `DeliveryHandoverDbTest`, `DeliveryHistoryServiceTest`, `DeliveryRescheduleServiceTest`, `DeliveryReturnToStockControllerTest`, `DeliveryReturnToStockServiceTest`, `DeliveryQueueDbTest`, `DeliveryDemoControllerTest`, `InventoryFlowTest`, `DeliveryAddressCatalogTest`.
- UI: `templates/staff/*`, `templates/field-staff/*`.

## Implementation Steps
1. Chạy các lớp test trên.
2. UI staff: nhận đơn, xác nhận, xuất kho theo phiếu, đơn thiếu hàng.
3. UI field-staff: danh sách đơn cần giao, nhận hàng, giao thành công, giao thất bại, đổi lịch, thu COD, bàn giao tiền.
4. Kiểm sổ kho sau mỗi bước: `issue`, `release`, `return_in` khớp kg và gói.

## Success Criteria
- [ ] Đơn đi hết vòng đời đặt, xử lý, giao, hoàn tất với trạng thái đúng ở cả 3 vai trò.
- [ ] Sổ kho không âm, tiền COD thu khớp tiền bàn giao.

## Risk Assessment
- Trigger chặn chuyển trạng thái sai thứ tự: ghi nhận thông báo lỗi chính xác của DB thay vì coi là lỗi app.
