---
phase: 7
title: "Khiếu nại, hoàn tiền, đánh giá"
status: pending
priority: P3
dependencies: [5]
---

# Phase 7: Khiếu nại, hoàn tiền, đánh giá

## Overview
Luồng khiếu nại của customer, duyệt của shop-owner, hỗ trợ của staff, hoàn tiền, đánh giá.

## Requirements
- Người dùng nói không quan tâm luồng hoàn hàng. Phase này ưu tiên thấp; làm sau cùng hoặc bỏ nếu thiếu thời gian.
- Tính năng đánh giá đã bị bỏ khỏi ứng dụng theo `docs/DB/HUONG-DAN-IMPORT-SCHEMA.md`, nhưng vẫn còn `ReviewControllerTest`, `ReviewServiceTest`: xác nhận còn dùng không trước khi test.

## Related Code Files
- Test tự động: `KhieuNaiControllerTest`, `KhieuNaiLuongTest`, `KhieuNaiWindowTest`, `RefundControllerTest`, `RefundServiceTest`, `RefundFlowTest` (lỗi), `HoanTienGiaLapDbTest` (lỗi), `ReviewControllerTest`, `ReviewServiceTest`.

## Implementation Steps
1. Chạy các lớp test; 2 lớp DB đang lỗi do dữ liệu nền và cấu hình thanh toán thật.
2. UI: tạo khiếu nại trong cửa sổ thời gian cho phép, quá hạn bị chặn, shop-owner duyệt/từ chối, hoàn tiền một phần và toàn phần, không hoàn trùng.

## Success Criteria
- [ ] Số tiền hoàn không vượt tiền đã thu.
- [ ] Lỗi baseline có nguyên nhân rõ, hoặc được xác nhận là nằm ngoài phạm vi.

## Risk Assessment
- Cần đơn đã giao thành công làm dữ liệu đầu vào: phụ thuộc phase 5.
