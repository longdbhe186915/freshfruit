package com.group6.freshfruit.service.cart;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Gộp giỏ tạm (khách chưa đăng nhập) vào giỏ tài khoản (SPEC feat-dat-hang 2.2). Thuần, không đọc DB, để test.
 * CartService đọc hai giỏ, gọi quyetDinh() rồi gop(), sau đó ghi kết quả.
 */
public final class CartMerge {

    /** Tối đa mỗi dòng giỏ, như khi thêm vào giỏ. */
    public static final int TOI_DA = 99;

    /** Một dòng giỏ: đúng một trong `variantId`, `comboId` khác null. `gia` là giá lúc thêm. */
    public record Dong(Long variantId, Long comboId, int soLuong, BigDecimal gia) {}

    public enum QuyetDinh {
        /** Giỏ tạm rỗng: không làm gì. */
        KHONG_LAM_GI,
        /** Giỏ tài khoản rỗng: chuyển hết giỏ tạm sang, không hỏi. */
        CHUYEN_HET,
        /** Hai giỏ có hàng, khách đi từ nút thanh toán: gộp luôn không hỏi, rồi mở giỏ hàng để khách xem lại. */
        GOP_LUON,
        /** Hai giỏ có hàng, khách đăng nhập bình thường: hỏi "Gộp" hay "Bỏ giỏ tạm", giữ giỏ tạm tới khi chọn. */
        HOI
    }

    private CartMerge() {}

    public static QuyetDinh quyetDinh(boolean tamCoHang, boolean taiKhoanCoHang, boolean tuThanhToan) {
        if (!tamCoHang) return QuyetDinh.KHONG_LAM_GI;
        if (!taiKhoanCoHang) return QuyetDinh.CHUYEN_HET;
        return tuThanhToan ? QuyetDinh.GOP_LUON : QuyetDinh.HOI;
    }

    /**
     * Giỏ sau khi gộp: dòng trùng (cùng biến thể hoặc cùng combo) cộng số lượng, tối đa 99, giữ giá lúc thêm của
     * giỏ tài khoản; dòng chỉ có ở giỏ tạm thêm vào cuối với giá lúc thêm của giỏ tạm. Thứ tự giỏ tài khoản giữ nguyên.
     */
    public static List<Dong> gop(List<Dong> taiKhoan, List<Dong> tam) {
        Map<String, Dong> ketQua = new LinkedHashMap<>();
        for (Dong d : taiKhoan) ketQua.merge(khoa(d), d, CartMerge::cong);
        for (Dong d : tam) ketQua.merge(khoa(d), d, CartMerge::cong);
        return new ArrayList<>(ketQua.values());
    }

    private static Dong cong(Dong cu, Dong moi) {
        return new Dong(cu.variantId(), cu.comboId(), Math.min(TOI_DA, cu.soLuong() + moi.soLuong()), cu.gia());
    }

    private static String khoa(Dong d) {
        return d.comboId() != null ? "c" + d.comboId() : "v" + Objects.requireNonNull(d.variantId());
    }
}
