---
phase: 9
title: "Luồng chéo vai trò và báo cáo"
status: pending
priority: P1
dependencies: [2, 3, 4, 5, 6, 7, 8]
---

# Phase 9: Luồng chéo vai trò và báo cáo

## Overview
Chạy luồng xuyên suốt nhiều vai trò, rồi tổng hợp kết quả vào bộ báo cáo D/E/F.

## Requirements
- Kịch bản chéo: shop-owner tạo nhà cung cấp, sản phẩm, biến thể và giá; staff nhập hàng, lập lô; customer đặt đơn; staff xuất kho; field-staff giao; customer khiếu nại; shop-owner xem doanh thu.
- Báo cáo dùng đúng mẫu D (Unit), E (Integration), F (System); không tạo layout mới.

## Related Code Files
- Create: `docs/test/D_Unit_Test_<tên>.xls`, `E_Integration_Test_<tên>.xlsx`, `F_System_Test_<tên>.xlsx` cho từng người phụ trách (phần việc theo người ghi trong `AGENTS.md` mục 2).
- Modify: `plan.md` của dự án.

## Implementation Steps
1. Chạy 3 kịch bản chéo trên `freshfruit_etest`, mỗi bước chụp ảnh và ghi trạng thái.
2. Điền kết quả của phase 2 đến 8 vào các mẫu D/E/F.
3. Chạy `mvn verify`, chạy `/ponytail-review branch` trước khi mở PR theo `AGENTS.md` mục 4.
4. Xóa schema `freshfruit_etest` khi xong.

## Success Criteria
- [ ] Mỗi luồng có kết quả Passed/Failed thật, không điền Passed khi chưa chạy.
- [ ] Danh sách lỗi tìm được kèm nơi tái hiện.

## Risk Assessment
- Cần 3 người dùng demo ở 3 vai trò cùng lúc: dùng ba cửa sổ trình duyệt riêng (hoặc ẩn danh) để tránh trộn phiên đăng nhập.
