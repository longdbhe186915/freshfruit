---
phase: 4
title: "Giỏ hàng, đặt hàng, thanh toán"
status: pending
priority: P1
dependencies: [1, 3]
---

# Phase 4: Giỏ hàng, đặt hàng, thanh toán

## Overview
Luồng customer từ giỏ hàng đến đặt đơn, voucher, điểm thưởng, phí ship, thanh toán COD và online.

## Requirements
- Spec: `feat-dat-hang`, `feat-voucher-tiers`, `feat-loyalty-tiers`; `docs/api/CRMS-API.md`.
- Tồn kho và trạng thái đơn do trigger DB giữ; app chỉ gọi. Đặt đơn ghi `packing` rồi `reserve`.
- Thanh toán VNPay thật cần khóa sandbox; không có khóa thì chỉ test được phần giả lập.

## Related Code Files
- Test tự động: `CartStockTest`, `CartRepositoryTest`, `OrderFlowTest`, `OrderMultiLotTest`, `OrderApiPermissionTest`, `DiscountSplitTest`, `ShippingFeeTest`, `VoucherServiceTest`, `ShopVoucherServiceTest`, `CustomerVoucherControllerTest`, `VoucherRepositoryDbTest`, `RewardPointServiceTest`, `PointConfigServiceTest`, `PaymentServiceTest`, `PaymentResultTest`, `QuyenApiThanhToanTest`, `OverdueCancelTest`, `OverdueOrderCancelJobTest`, `MyOrdersTest`, `MuaLaiTest`, `StoreHoursTest`.

## Implementation Steps
1. Chạy các lớp test trên (`OrderFlowTest` chạy luồng thật trên DB và tự hoàn tác).
2. UI: thêm/sửa/xóa giỏ, vượt tồn, sản phẩm hết hạn; chọn địa chỉ, vùng giao, phí ship; áp voucher hợp lệ/hết hạn/không đủ điều kiện; dùng điểm.
3. UI: đặt đơn COD, đặt ngoài giờ mở cửa; kiểm tồn sau đặt (gói reserve), tổng tiền = hàng + ship - giảm.
4. Hủy đơn, đơn quá hạn thanh toán tự hủy, mua lại.
5. Thanh toán online: chạy giả lập; ghi rõ phần chưa test được vì thiếu khóa VNPay.

## Success Criteria
- [ ] Tổng tiền đơn khớp tính tay cho 3 kịch bản (không voucher, voucher %, điểm + voucher).
- [ ] Tồn kho trước và sau đặt/hủy đúng với sổ kho.

## Risk Assessment
- Tiền: mọi con số phải so với tính tay, không chỉ tin giao diện.
- Test ghi dữ liệu đơn vào DB: chỉ chạy trên `freshfruit_etest`.
