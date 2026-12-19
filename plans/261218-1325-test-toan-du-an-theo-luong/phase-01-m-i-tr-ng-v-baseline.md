---
phase: 1
title: "Môi trường và baseline"
status: pending
priority: P1
dependencies: []
---

# Phase 1: Môi trường và baseline

## Overview
Dựng môi trường test cô lập và chốt baseline tự động, để mọi phase sau chạy trên cùng một nền.

## Requirements
- Không ghi dữ liệu test vào DB Railway dùng chung. Phiếu kho, lịch sử giá, lịch sử trạng thái bị trigger chặn sửa/xóa (`IMMUTABLE_ROW`), nên không dọn được.
- Schema test riêng `freshfruit_etest` trên MySQL local (service `MySQL80`), copy từ DB local đã có dữ liệu nền. Xóa cả schema sau khi test.
- Chạy app bằng biến môi trường `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`, không đọc hay sửa `application-local.yml`.

## Related Code Files
- Create: không có file code. Kết quả ghi trong `plans/.../reports/`.
- Modify: không.

## Implementation Steps
1. Người dùng tạo `freshfruit_etest` bằng `mysqldump` + `mysql` (đường dẫn `C:\Program Files\MySQL\MySQL Server 8.0\bin`). Kiểm tra 55 bảng, 23 trigger.
2. Chạy `mvn -o test` toàn bộ làm baseline: hiện 541 test, 2 Failures, 11 Errors ở 5 lớp (`StorefrontProductDbTest`, `StockCostReconciliationDbTest`, `RefundFlowTest`, `HoanTienGiaLapDbTest`, `RevenueReportDbTest`).
3. Phân loại từng lỗi: lỗi code test, thiếu dữ liệu nền, hay cần cấu hình VNPay. Chạy lại cả 5 lớp trên `freshfruit_etest` để xem lỗi nào là do DB local.
4. Chốt tài khoản demo mỗi vai trò (nguồn: README, `util/DemoAccounts`). Không in mật khẩu ra báo cáo.
5. Chạy app lên `localhost:8080` trỏ vào `freshfruit_etest`, mở bằng trình duyệt trong app, xác nhận dữ liệu test không xuất hiện ở DB cũ.

## Success Criteria
- [ ] `freshfruit_etest` có 55 bảng, 23 trigger.
- [ ] Báo cáo baseline liệt kê mỗi test lỗi kèm nguyên nhân.
- [ ] App chạy được, đăng nhập được cả 6 vai trò.

## Risk Assessment
- App vẫn trỏ DB cũ nếu biến môi trường không thắng `application-local.yml`: kiểm bằng cách tạo một bản ghi thử và xem nó ở schema nào.
- MySQL local 8.0 khác Railway 9.7: chỉ chạy được nếu schema không dùng tính năng 9.x. Nếu import lỗi thì dừng và báo.
