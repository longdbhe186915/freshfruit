---
title: "Test toàn dự án theo từng luồng"
description: "Kế hoạch test mọi luồng của dự án theo vai trò, trên DB test cô lập"
status: pending
priority: P2
branch: "TanPTH"
tags: []
blockedBy: []
blocks: []
created: "2026-12-18T06:25:53.753Z"
createdBy: "ck:plan"
source: skill
---

# Test toàn dự án theo từng luồng

## Overview

Test toàn bộ FreshFruit theo từng luồng nghiệp vụ: tự động bằng JUnit đã có, thủ công trên giao diện, rồi điền báo cáo vào mẫu D/E/F.

Dự án có 6 vai trò (guest, customer, admin, shop-owner, staff, field-staff), 103 file nguồn test JUnit, 11 spec. Baseline hiện tại: 541 test, 2 Failures, 11 Errors ở 5 lớp (xem phase 1).

**Nguyên tắc**
- Chạy trên schema `freshfruit_etest` (MySQL local), không đụng DB Railway: dữ liệu kho và lịch sử bị trigger chặn xóa nên không dọn được.
- Không điền Passed khi chưa chạy. Case chưa chạy giữ Pending.
- Không sửa code ứng dụng trong kế hoạch này. Lỗi tìm được thì ghi lại và hỏi.
- Luồng hoàn hàng: người dùng không quan tâm, phase 7 ưu tiên thấp.

**Câu hỏi chưa có lời đáp**
- Ai phụ trách từng phase khi chạy tay (AGENTS.md chia theo người: Long, Hiếu, Tấn, Khánh, Ngọc, TanPTH)?
- Có khóa sandbox VNPay để test thanh toán online không?
- Tính năng đánh giá còn dùng không?
- Lỗi baseline ở 5 lớp DB test: sửa hay chỉ ghi nhận?

## Phases

| Phase | Name | Status |
|-------|------|--------|
| 1 | [Môi trường và baseline](./phase-01-m-i-tr-ng-v-baseline.md) | Pending |
| 2 | [Xác thực và tài khoản](./phase-02-x-c-th-c-v-t-i-kho-n.md) | Pending |
| 3 | [Catalog và trang khách](./phase-03-catalog-v-trang-kh-ch.md) | Pending |
| 4 | [Giỏ hàng đặt hàng thanh toán](./phase-04-gi-h-ng-t-h-ng-thanh-to-n.md) | Pending |
| 5 | [Xử lý đơn kho giao hàng](./phase-05-x-l-n-kho-giao-h-ng.md) | Pending |
| 6 | [Sản phẩm nhà cung cấp nhập hàng tồn kho](./phase-06-s-n-ph-m-nh-cung-c-p-nh-p-h-ng-t-n-kho.md) | Pending |
| 7 | [Khiếu nại hoàn tiền đánh giá](./phase-07-khi-u-n-i-ho-n-ti-n-nh-gi.md) | Pending |
| 8 | [Canh tác báo cáo thông báo admin](./phase-08-canh-t-c-b-o-c-o-th-ng-b-o-admin.md) | Pending |
| 9 | [Luồng chéo vai trò và báo cáo](./phase-09-lu-ng-ch-o-vai-tr-v-b-o-c-o.md) | Pending |

## Dependencies

Không có kế hoạch khác chưa xong. Phase 1 chặn mọi phase còn lại; phase 9 cần phase 2 đến 8.
