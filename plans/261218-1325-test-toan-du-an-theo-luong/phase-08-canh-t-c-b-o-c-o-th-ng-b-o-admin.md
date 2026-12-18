---
phase: 8
title: "Canh tác, báo cáo, thông báo, admin"
status: pending
priority: P2
dependencies: [4, 5]
---

# Phase 8: Canh tác, báo cáo, thông báo, admin

## Overview
Luồng canh tác (nông trại, mùa vụ, thu hoạch), báo cáo doanh thu, thông báo, cấu hình điểm và chiến dịch.

## Requirements
- Spec: `feat-canh-tac`, `feat-canh-tac-vong-doi`; `docs/api/canh-tac.md`.

## Related Code Files
- Test tự động: `CultivationTest`, `CultivationDataTest`, `CropSeasonServiceTest`, `HarvestServiceTest`, `CampaignServiceTest`, `NotificationControllerTest`, `NotificationServiceTest`, `RevenueReportControllerTest`, `RevenueReportCalculationTest`, `RevenueReportDbTest` (lỗi), `ManagementPageControllerTest`, `ShopControllerTest`, `SchedulingConfigTest`, `TimeUtilTest`.
- UI: `templates/shop-owner/*` (canh tác, báo cáo), `templates/admin/*`.

## Implementation Steps
1. Chạy các lớp test trên.
2. UI: tạo nông trại, mùa vụ, nhật ký, thu hoạch đẩy sang lô; kiểm tồn tăng đúng.
3. UI: báo cáo doanh thu theo tháng, so với tổng đơn đã hoàn tất tính tay; thông báo (lô hết hạn, tồn thấp, đơn mới).
4. Tác vụ định kỳ: lô hết hạn tự khóa và hủy hàng (`ExpiredLotScheduler`).

## Success Criteria
- [ ] Doanh thu khớp tính tay cho một tháng có ít nhất 3 đơn.
- [ ] Thông báo đến đúng vai trò.

## Risk Assessment
- `RevenueReportDbTest` đang lỗi: kiểm trước khi tin số liệu báo cáo.
