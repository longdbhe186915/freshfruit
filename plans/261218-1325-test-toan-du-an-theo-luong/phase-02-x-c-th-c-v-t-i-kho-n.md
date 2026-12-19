---
phase: 2
title: "Xác thực và tài khoản"
status: pending
priority: P1
dependencies: [1]
---

# Phase 2: Xác thực và tài khoản

## Overview
Luồng guest, customer, admin về đăng ký, OTP, đăng nhập, quên mật khẩu, hồ sơ, địa chỉ, quản lý tài khoản.

## Requirements
- Spec: `.sdd/specs/feat-auth-otp`, `feat-quan-ly-tai-khoan`.
- Phân quyền URL theo `config/SecurityConfig.java` (dòng khớp đầu tiên thắng).

## Related Code Files
- Test tự động có sẵn: `AuthControllerTest`, `AuthServiceTest`, `ForgotPasswordControllerTest`, `RegisterMissingPasswordTest`, `LoginCartMergeTest`, `CartMergeTest`, `HoSoControllerTest`, `HoSoServiceTest`, `AddressServiceTest`, `AccountApiPermissionTest`, `AdminAccountServiceTest`, `ActorPathTest`.
- UI: `templates/guest/*`, `templates/customer/account`, `templates/admin/*`.

## Implementation Steps
1. Chạy nhóm lớp test trên, ghi Passed/Failed.
2. UI: đăng ký (đủ, thiếu mật khẩu, trùng email), OTP đúng/sai/hết hạn, đăng nhập đúng/sai, đăng xuất, quên mật khẩu, khóa tài khoản sau nhiều lần sai (nếu spec có).
3. UI: sửa hồ sơ, thêm/sửa/xóa địa chỉ, địa chỉ mặc định.
4. UI admin: tạo/khóa/mở tài khoản, đổi vai trò. Kiểm cách ly quyền: customer vào `/admin/**`, `/staff/**` phải bị chặn.
5. Ghép giỏ khách vãng lai vào giỏ sau đăng nhập.

## Success Criteria
- [ ] Mỗi case ghi Passed/Failed kèm bằng chứng (kết quả test hoặc ảnh chụp màn hình).
- [ ] Không vai trò nào vào được trang của vai trò khác.

## Risk Assessment
- OTP gửi qua kênh ngoài: kiểm cách lấy OTP ở môi trường dev trước khi chạy, không dùng email thật của người khác.
