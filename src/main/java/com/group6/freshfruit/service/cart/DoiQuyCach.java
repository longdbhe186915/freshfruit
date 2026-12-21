package com.group6.freshfruit.service.cart;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import com.group6.freshfruit.service.delivery.ShippingFee;

/**
 * Gợi ý đổi một dòng giỏ sang biến thể khác cùng sản phẩm, nặng hơn mà tổng tiền không cao hơn
 * (vd. đang khuyến mãi: gói 12 kg 200.000 đ rẻ hơn gói 10 kg 210.000 đ). Thuần, không đọc DB, có test.
 * Tổng tiền tính cả phụ phí hàng lô: đổi làm giỏ chạm ngưỡng lô mà mất hết phần rẻ hơn thì không gợi ý.
 */
final class DoiQuyCach {

    /**
     * Một biến thể đang bán: `kg` = khối lượng một gói, `gia` = đơn giá hiện hành (đã tính khuyến mãi),
     * `giaGoc` = giá trước khuyến mãi (null nếu không khuyến mãi), `ton` = số gói còn bán được.
     */
    record BienThe(long skuId, BigDecimal kg, BigDecimal soLuongQuyCach, String donVi, BigDecimal gia, BigDecimal giaGoc, long ton) {
    }

    /** Biến thể nên đổi sang, khách trả ít hơn `tietKiem` đồng và được thêm `themKg` kg. */
    record GoiY(BienThe bienThe, BigDecimal tietKiem, BigDecimal themKg) {
    }

    private DoiQuyCach() {
    }

    /**
     * Xét đổi `soLuong` gói `hienTai` sang `moi`. Rỗng nếu không lợi hơn: khác biến thể, nặng hơn, đơn giá không cao hơn,
     * đủ tồn cho cả số gói `moi` đã có trong giỏ (`daCoTrongGio`) và tiền tiết kiệm (trừ phụ phí lô phát sinh) không âm.
     */
    static Optional<GoiY> xet(BienThe hienTai, int soLuong, BienThe moi, int daCoTrongGio,
            BigDecimal kgGio, BigDecimal nguongLoKg, BigDecimal phuPhiLo) {
        if (moi.skuId() == hienTai.skuId() || moi.kg().compareTo(hienTai.kg()) <= 0 || moi.gia().compareTo(hienTai.gia()) > 0) {
            return Optional.empty();
        }
        if (moi.ton() < (long) daCoTrongGio + soLuong) return Optional.empty();
        var n = BigDecimal.valueOf(soLuong);
        var themKg = moi.kg().subtract(hienTai.kg()).multiply(n);
        var phiTruoc = ShippingFee.tinh(kgGio, nguongLoKg, phuPhiLo).tong();
        var phiSau = ShippingFee.tinh(kgGio.add(themKg), nguongLoKg, phuPhiLo).tong();
        var tietKiem = hienTai.gia().subtract(moi.gia()).multiply(n).subtract(phiSau.subtract(phiTruoc));
        return tietKiem.signum() < 0 ? Optional.empty() : Optional.of(new GoiY(moi, tietKiem, themKg));
    }

    /** Biến thể lợi nhất trong `cungSanPham`: nặng nhất, bằng nhau thì tiết kiệm nhiều hơn. `daCo` = số gói mỗi biến thể đã có trong giỏ. */
    static Optional<GoiY> chon(BienThe hienTai, int soLuong, List<BienThe> cungSanPham, ToIntFunction<Long> daCo,
            BigDecimal kgGio, BigDecimal nguongLoKg, BigDecimal phuPhiLo) {
        return cungSanPham.stream()
                .flatMap(b -> xet(hienTai, soLuong, b, daCo.applyAsInt(b.skuId()), kgGio, nguongLoKg, phuPhiLo).stream())
                .max(Comparator.comparing((GoiY g) -> g.bienThe().kg()).thenComparing(GoiY::tietKiem));
    }
}
