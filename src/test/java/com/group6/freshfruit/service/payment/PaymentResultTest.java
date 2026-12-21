package com.group6.freshfruit.service.payment;

import static com.group6.freshfruit.service.payment.PaymentResult.HanhDong.BO_QUA_DA_XU_LY;
import static com.group6.freshfruit.service.payment.PaymentResult.HanhDong.DANH_DAU_THAT_BAI;
import static com.group6.freshfruit.service.payment.PaymentResult.HanhDong.GHI_LATE_PAYMENT;
import static com.group6.freshfruit.service.payment.PaymentResult.HanhDong.GHI_PAID_AFTER_CANCEL;
import static com.group6.freshfruit.service.payment.PaymentResult.HanhDong.KHONG_HOP_LE;
import static com.group6.freshfruit.service.payment.PaymentResult.HanhDong.XAC_NHAN_DON;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** Mỗi tổ hợp trạng thái đơn, hạn, trạng thái giao dịch và kết quả cổng ra đúng một hành động. */
class PaymentResultTest {

    private static final LocalDateTime HAN = LocalDateTime.of(2026, 12, 13, 10, 30);
    private static final LocalDateTime TRUOC_HAN = HAN.minusMinutes(1);
    private static final LocalDateTime SAU_HAN = HAN.plusSeconds(1);

    private static PaymentResult.HanhDong q(String don, LocalDateTime han, String gd, boolean ok, LocalDateTime now) {
        return PaymentResult.quyetDinh(don, han, gd, ok, now);
    }

    @Test
    void thanhCongTrongHanXacNhanDon() {
        assertEquals(XAC_NHAN_DON, q("pending_payment", HAN, "created", true, TRUOC_HAN));
        assertEquals(XAC_NHAN_DON, q("pending_payment", HAN, "created", true, HAN), "đúng hạn vẫn tính là trong hạn");
    }

    @Test
    void thatBaiDanhDauGiaoDichDonGiuNguyen() {
        assertEquals(DANH_DAU_THAT_BAI, q("pending_payment", HAN, "created", false, TRUOC_HAN));
        assertEquals(DANH_DAU_THAT_BAI, q("pending_payment", HAN, "created", false, SAU_HAN));
        assertEquals(DANH_DAU_THAT_BAI, q("cancelled", HAN, "created", false, SAU_HAN), "thất bại trên đơn đã hủy: không có tiền, không ngoại lệ");
    }

    @Test
    void thanhCongSauHanGhiLatePayment() {
        assertEquals(GHI_LATE_PAYMENT, q("pending_payment", HAN, "created", true, SAU_HAN));
        assertEquals(GHI_LATE_PAYMENT, q("pending_payment", null, "created", true, TRUOC_HAN), "không có hạn: không xác nhận được");
    }

    @Test
    void thanhCongKhiDonDaHuyGhiPaidAfterCancel() {
        assertEquals(GHI_PAID_AFTER_CANCEL, q("cancelled", HAN, "created", true, TRUOC_HAN));
        assertEquals(GHI_PAID_AFTER_CANCEL, q("cancelled", HAN, "created", true, SAU_HAN));
        assertEquals(GHI_PAID_AFTER_CANCEL, q("cancelled", HAN, "expired", true, SAU_HAN), "giao dịch đã hết hạn mà tiền vẫn về");
    }

    @Test
    void giaoDichDaCoKetQuaThiBoQua() {
        for (String gd : new String[] {"success", "failed"}) {
            assertEquals(BO_QUA_DA_XU_LY, q("pending_payment", HAN, gd, true, TRUOC_HAN), gd);
            assertEquals(BO_QUA_DA_XU_LY, q("pending_confirm", HAN, gd, true, TRUOC_HAN), gd);
            assertEquals(BO_QUA_DA_XU_LY, q("cancelled", HAN, gd, false, SAU_HAN), gd);
        }
    }

    @Test
    void donDaQuaBuocChoThanhToanThiKhongHopLe() {
        assertEquals(KHONG_HOP_LE, q("pending_confirm", HAN, "created", true, TRUOC_HAN));
        assertEquals(KHONG_HOP_LE, q("confirmed", HAN, "expired", true, SAU_HAN));
    }
}
