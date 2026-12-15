package com.group6.freshfruit.service;

import java.time.LocalDateTime;

/**
 * Quyết định khi cổng thanh toán báo kết quả (SPEC feat-dat-hang 2.5). Thuần, không đọc DB, để test đủ nhánh.
<<<<<<< HEAD:src/main/java/com/group6/freshfruit/service/KetQuaThanhToan.java
 * IPN, ReturnUrl VNPay (đã kiểm chữ ký) và nút giả lập thất bại đi qua cùng hàm này (ThanhToanService.xuLy).
=======
 * Cổng mô phỏng FreshFruit Pay và IPN cổng thật sau này đi qua cùng hàm này (PaymentService.xuLy).
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/service/PaymentResult.java
 */
public final class PaymentResult {

    public enum HanhDong {
        /** Giao dịch `success`, đơn `pending_payment → pending_confirm`, `payment_status` = `paid`. */
        XAC_NHAN_DON,
        /** Giao dịch `failed`, đơn giữ nguyên chờ tới hạn. */
        DANH_DAU_THAT_BAI,
        /** Giao dịch `success` + `late_payment`: tiền về sau hạn, không mở lại đơn. */
        GHI_LATE_PAYMENT,
        /** Giao dịch `success` + `paid_after_cancel`: đơn đã hủy, không mở lại đơn. */
        GHI_PAID_AFTER_CANCEL,
        /** Giao dịch đã có kết quả cuối: báo lại không xử lý lần hai. */
        BO_QUA_DA_XU_LY,
        /** Đơn đã qua bước chờ thanh toán bằng đường khác; SPEC chưa nói, service báo 409 và không ghi. */
        KHONG_HOP_LE
    }

    private PaymentResult() {}

    /**
     * @param trangThaiDon  `orders.status_code`
     * @param hanThanhToan  `orders.payment_due_at` (UTC); null coi như đã quá hạn
     * @param trangThaiGd   `payment_transactions.status_code`
     * @param thanhCong     cổng báo thành công hay thất bại
     * @param now           bây giờ (UTC, cùng gốc với cột datetime)
     */
    public static HanhDong quyetDinh(String trangThaiDon, LocalDateTime hanThanhToan, String trangThaiGd,
            boolean thanhCong, LocalDateTime now) {
        // `expired` chưa phải kết quả từ cổng: tiền vẫn có thể về sau đó, nên vẫn xử lý.
        if (!"created".equals(trangThaiGd) && !"expired".equals(trangThaiGd)) return HanhDong.BO_QUA_DA_XU_LY;
        if (!thanhCong) return HanhDong.DANH_DAU_THAT_BAI;
        if ("cancelled".equals(trangThaiDon)) return HanhDong.GHI_PAID_AFTER_CANCEL;
        if (!"pending_payment".equals(trangThaiDon)) return HanhDong.KHONG_HOP_LE;
        return hanThanhToan == null || now.isAfter(hanThanhToan) ? HanhDong.GHI_LATE_PAYMENT : HanhDong.XAC_NHAN_DON;
    }
}
