package com.group6.freshfruit.service.cart;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.cart.CartItemRequest;
import com.group6.freshfruit.dto.cart.AddComboToCartRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.util.GuestCartCookie;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.delivery.ShippingFee;

/**
 * Giỏ hàng: giỏ tài khoản (đã đăng nhập, theo email) hoặc giỏ tạm (chưa đăng nhập, theo mã cookie ff_guest).
 * Chỉ thêm SKU đang bán có giá; số lượng không vượt tồn khả dụng. Giá lúc thêm được lưu để báo khi giá đổi.
 * LUỒNG: customer/cart/gio-hang.html + js -> CartController -> CartService -> CartRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Mọi hàm public nhận `email` (null nếu chưa đăng nhập) và `guestToken` (null nếu chưa có cookie):
 *   có email thì luôn dùng giỏ tài khoản; giỏ tạm chỉ được gộp qua chonGop() hoặc sauDangNhap().
 * - Gộp giỏ: quyết định và phép cộng nằm ở CartMerge (thuần, có test). Gộp không kiểm tồn (giỏ không giữ hàng).
 * - sauDangNhap() do SecurityConfig (đăng nhập thành công, vai trò khách) gọi; nơi gọi tự xóa cookie (util/GuestCartCookie) khi kết quả
 *   là CHUYEN_HET hoặc GOP_LUON; đi từ nút thanh toán mà có gộp thì mở /gio-hang để khách xem lại.
 * - business.md ghi giỏ không kiểm tồn, code hiện kiểm khi thêm và đổi số lượng (câu hỏi Q1 trong feat-dat-hang).
 * - Gợi ý đổi gói (DoiQuyCach, thuần, có test): trangThai() gắn `goi_y_doi` vào dòng SKU có gói cùng sản phẩm nặng hơn mà
 *   tổng tiền không cao hơn. Khách chọn Mua thêm (add() 1 gói), Đổi (setQuantity() với `sku_id` mới, server xét lại) hoặc Từ chối.
 */
@Service
@Transactional
public class CartService {

    private final CartRepository cart;
    private final ComboRepository combos;
    private final UserRepository users;
    private final Clock clock;

    // Ngưỡng và phụ phí lô như OrderService; gán qua field để CartStockTest vẫn dựng bằng constructor cũ.
    @Value("${freshfruit.ship.nguong-lo-kg:30}")
    private BigDecimal nguongLoKg = new BigDecimal("30");
    @Value("${freshfruit.ship.phu-phi-lo:20000}")
    private BigDecimal phuPhiLo = new BigDecimal("20000");

    CartService(CartRepository cart, ComboRepository combos, UserRepository users, Clock clock) {
        this.cart = cart;
        this.combos = combos;
        this.users = users;
        this.clock = clock;
    }

    /**
     * `{dong, can_hoi_gop, so_dong_gio_tam}`. `can_hoi_gop` = đã đăng nhập, giỏ tạm và giỏ tài khoản đều có hàng
     * (khách đóng hộp thoại mà chưa chọn thì lần mở trang giỏ sau vẫn được hỏi).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> trangThai(String email, String guestToken) {
        var out = new LinkedHashMap<String, Object>();
        if (email == null) {
            var tam = gioTam(guestToken);
            out.put("dong", tam.map(id -> ganGoiY(cart.itemsOfCart(id), id)).orElse(List.of()));
            out.put("can_hoi_gop", false);
            out.put("so_dong_gio_tam", 0);
            return out;
        }
        long userId = user(email);
        var dong = cart.userCartId(userId).map(id -> ganGoiY(cart.items(userId), id)).orElse(List.of());
        int soDongTam = gioTam(guestToken).map(cart::countLines).orElse(0);
        out.put("dong", dong);
        out.put("can_hoi_gop", soDongTam > 0 && !dong.isEmpty());
        out.put("so_dong_gio_tam", soDongTam);
        return out;
    }

    public void add(CartItemRequest form, String email, String guestToken) {
        if (form.sku_id() == null) throw ApiException.invalid("sku_id", "Chọn sản phẩm.");
        var price = cart.sellingPrice(form.sku_id()).orElseThrow(() -> ApiException.conflict("sku_id", "Sản phẩm đã ngừng bán hoặc chưa có giá."));
        long cartId = taoHoacLayGio(email, guestToken);
        int total = cart.quantityOf(cartId, form.sku_id()) + form.so_luong();
        checkMax(total);
        checkStock(form.sku_id(), total);
        cart.upsert(cartId, form.sku_id(), total, price);
    }

    public void addCombo(AddComboToCartRequest form, String email, String guestToken) {
        long shopId = users.shopId();
        var combo = combos.dangBanMot(shopId, form.combo_id())
                .orElseThrow(() -> ApiException.conflict("combo_id", "Combo không tồn tại hoặc đã ngừng bán."));
        if (combos.thanhPhan(form.combo_id()).isEmpty()) {
            throw ApiException.conflict("combo_id", "Combo chưa có thành phần, chưa bán được.");
        }
        long cartId = taoHoacLayGio(email, guestToken);
        int total = cart.comboQuantityOf(cartId, form.combo_id()) + form.so_luong();
        checkMax(total);
        cart.upsertCombo(cartId, form.combo_id(), total, combo.gia());
    }

    public void setQuantity(long itemId, CartItemRequest form, String email, String guestToken) {
        checkMax(form.so_luong());
        long cartId = gioDangCo(email, guestToken);
        var dong = cart.itemsOfCart(cartId);
        var item = dong.stream().filter(i -> ((Number) i.get("id")).longValue() == itemId).findFirst()
                .orElseThrow(() -> ApiException.notFound("Không có dòng này trong giỏ."));
        Object comboId = item.get("combo_id");
        if (comboId == null && form.sku_id() != null && form.sku_id() != ((Number) item.get("sku_id")).longValue()) {
            doiGoi(cartId, dong, item, form.sku_id());
            return;
        }
        if (comboId != null) {
            combos.dangBanMot(users.shopId(), ((Number) comboId).longValue())
                    .orElseThrow(() -> ApiException.conflict("combo_id", "Combo đã ngừng bán, hãy xóa khỏi giỏ."));
        } else {
            checkStock(((Number) item.get("sku_id")).longValue(), form.so_luong());
        }
        cart.setQuantity(cartId, itemId, form.so_luong());
    }

    public void remove(long itemId, String email, String guestToken) {
        if (cart.remove(gioDangCo(email, guestToken), itemId) == 0) throw ApiException.notFound("Không có dòng này trong giỏ.");
    }

    public void clear(String email, String guestToken) {
        cart.clear(gioDangCo(email, guestToken));
    }

    public void acceptNewPrices(String email, String guestToken) {
        cart.refreshPrices(gioDangCo(email, guestToken));
    }

    // ---------- Gợi ý đổi gói ----------

    /** Gắn `goi_y_doi` {sku_id, so_luong_quy_cach, don_vi, gia, gia_goc, tiet_kiem, them_kg} vào các dòng có gói lợi hơn. Trả lại `dong`. */
    private List<Map<String, Object>> ganGoiY(List<Map<String, Object>> dong, long cartId) {
        var bienThe = cart.bienTheCungSanPham(dong.stream().filter(d -> d.get("combo_id") == null).map(d -> so(d.get("sku_id"))).toList());
        if (bienThe.size() < 2) return dong;
        var kgGio = ShippingFee.tongKgTuHang(cart.khoiLuongGio(cartId));
        for (var d : dong) {
            goiY(d, dong, bienThe, kgGio, null).ifPresent(g -> {
                var b = g.bienThe();
                var goiY = new LinkedHashMap<String, Object>(Map.of("sku_id", b.skuId(), "so_luong_quy_cach", b.soLuongQuyCach(),
                        "don_vi", b.donVi(), "gia", b.gia(), "tiet_kiem", g.tietKiem(), "them_kg", g.themKg()));
                goiY.put("gia_goc", b.giaGoc());
                d.put("goi_y_doi", goiY);
            });
        }
        return dong;
    }

    /** Khách bấm Đổi: xét lại (giá, tồn, phụ phí lô có thể đã đổi) rồi bỏ dòng cũ, cộng số gói vào dòng gói mới. */
    private void doiGoi(long cartId, List<Map<String, Object>> dong, Map<String, Object> item, long skuMoi) {
        var g = goiY(item, dong, cart.bienTheCungSanPham(List.of(so(item.get("sku_id")))),
                ShippingFee.tongKgTuHang(cart.khoiLuongGio(cartId)), skuMoi)
                .orElseThrow(() -> ApiException.conflict("sku_id", "Ưu đãi đổi gói đã thay đổi, giỏ hàng vừa được cập nhật lại."));
        int tong = daCo(dong, skuMoi) + ((Number) item.get("so_luong")).intValue();
        checkMax(tong);
        cart.remove(cartId, so(item.get("id")));
        cart.upsert(cartId, skuMoi, tong, g.bienThe().gia());
    }

    /** Gói nên đổi cho một dòng SKU: `skuMoi` null thì chọn gói lợi nhất, có thì chỉ xét gói đó. */
    private Optional<DoiQuyCach.GoiY> goiY(Map<String, Object> d, List<Map<String, Object>> dong, List<Map<String, Object>> bienThe,
            BigDecimal kgGio, Long skuMoi) {
        if (d.get("combo_id") != null) return Optional.empty();
        long sku = so(d.get("sku_id"));
        var hienTai = bienThe.stream().filter(b -> so(b.get("sku_id")) == sku).findFirst();
        if (hienTai.isEmpty()) return Optional.empty();
        var cungSanPham = bienThe.stream().filter(b -> b.get("san_pham_id").equals(hienTai.get().get("san_pham_id")))
                .map(CartService::bienThe).filter(b -> skuMoi == null || b.skuId() == skuMoi).toList();
        int soLuong = ((Number) d.get("so_luong")).intValue();
        return DoiQuyCach.chon(bienThe(hienTai.get()), soLuong, cungSanPham, id -> daCo(dong, id), kgGio, nguongLoKg, phuPhiLo);
    }

    private static DoiQuyCach.BienThe bienThe(Map<String, Object> r) {
        var quyCach = (BigDecimal) r.get("so_luong_quy_cach");
        return new DoiQuyCach.BienThe(so(r.get("sku_id")), quyCach.multiply((BigDecimal) r.get("he_so_kg")), quyCach,
                (String) r.get("don_vi"), (BigDecimal) r.get("gia"), (BigDecimal) r.get("gia_goc"), so(r.get("ton_kha_dung")));
    }

    /** Số gói của biến thể `sku` đang có trong giỏ. */
    private static int daCo(List<Map<String, Object>> dong, long sku) {
        return dong.stream().filter(d -> d.get("combo_id") == null && so(d.get("sku_id")) == sku)
                .mapToInt(d -> ((Number) d.get("so_luong")).intValue()).sum();
    }

    private static long so(Object n) {
        return ((Number) n).longValue();
    }

    // ---------- Gộp giỏ ----------

    /** Khách đã đăng nhập trả lời câu hỏi gộp: `gop` cộng giỏ tạm vào giỏ tài khoản, `bo` bỏ giỏ tạm. Cả hai xóa giỏ tạm. */
    public void chonGop(String luaChon, String email, String guestToken) {
        if (!"gop".equals(luaChon) && !"bo".equals(luaChon)) throw ApiException.invalid("lua_chon", "Chọn gop hoặc bo.");
        long userId = user(email);
        var tam = gioTam(guestToken);
        if (tam.isEmpty()) return;
        if ("gop".equals(luaChon)) ghiGop(userId, tam.get());
        cart.deleteGuestCart(tam.get());
    }

    /**
     * Gọi ngay sau khi đăng nhập thành công (Hiếu). Giỏ tạm rỗng: không làm gì. Giỏ tài khoản rỗng: chuyển hết.
     * Hai giỏ có hàng: đi từ nút thanh toán thì gộp, ngược lại để nguyên cho trang giỏ hỏi (HOI).
     * Nơi gọi xóa cookie ff_guest khi kết quả là CHUYEN_HET hoặc GOP_LUON.
     */
    public CartMerge.QuyetDinh sauDangNhap(String guestToken, String email, boolean tuThanhToan) {
        return sauDangNhap(guestToken, user(email), tuThanhToan);
    }

    public CartMerge.QuyetDinh sauDangNhap(String guestToken, long userId, boolean tuThanhToan) {
        var tam = gioTam(guestToken);
        boolean tamCoHang = tam.map(cart::countLines).orElse(0) > 0;
        boolean taiKhoanCoHang = cart.userCartId(userId).map(cart::countLines).orElse(0) > 0;
        var quyetDinh = CartMerge.quyetDinh(tamCoHang, taiKhoanCoHang, tuThanhToan);
        if (quyetDinh == CartMerge.QuyetDinh.CHUYEN_HET || quyetDinh == CartMerge.QuyetDinh.GOP_LUON) {
            ghiGop(userId, tam.get());
            cart.deleteGuestCart(tam.get());
        }
        return quyetDinh;
    }

    /** Ghi kết quả CartMerge.gop() vào giỏ tài khoản: upsert đổi số lượng dòng có sẵn, thêm dòng mới với giá lúc thêm của giỏ tạm. */
    private void ghiGop(long userId, long gioTamId) {
        long cartId = cart.cartId(userId);
        for (var d : CartMerge.gop(dong(cartId), dong(gioTamId))) {
            if (d.comboId() != null) cart.upsertCombo(cartId, d.comboId(), d.soLuong(), d.gia());
            else cart.upsert(cartId, d.variantId(), d.soLuong(), d.gia());
        }
    }

    private List<CartMerge.Dong> dong(long cartId) {
        return cart.lines(cartId).stream().map(r -> new CartMerge.Dong(
                r.get("variant_id") == null ? null : ((Number) r.get("variant_id")).longValue(),
                r.get("combo_id") == null ? null : ((Number) r.get("combo_id")).longValue(),
                ((Number) r.get("quantity")).intValue(), (BigDecimal) r.get("unit_price_when_added"))).toList();
    }

    // ---------- Chọn giỏ ----------

    private Optional<Long> gioTam(String guestToken) {
        return guestToken == null ? Optional.empty() : cart.guestCartId(guestToken, TimeUtil.utc(clock));
    }

    /** Giỏ để thêm hàng: giỏ tài khoản, hoặc giỏ tạm (tạo/gia hạn 7 ngày). Chưa đăng nhập phải có mã cookie. */
    private long taoHoacLayGio(String email, String guestToken) {
        if (email != null) return cart.cartId(user(email));
        if (guestToken == null) throw ApiException.invalid(null, "Thiếu mã giỏ tạm.");
        return cart.guestCart(guestToken, TimeUtil.utc(clock).plus(GuestCartCookie.HAN));
    }

    /** Giỏ đang có để sửa/xóa; chưa có thì 404. */
    private long gioDangCo(String email, String guestToken) {
        var id = email != null ? cart.userCartId(user(email)) : gioTam(guestToken);
        return id.orElseThrow(() -> ApiException.notFound("Giỏ hàng đang trống."));
    }

    /** Mỗi dòng giỏ tối đa 99 (như gộp giỏ ở CartMerge). */
    private static void checkMax(int quantity) {
        if (quantity > CartMerge.TOI_DA) {
            throw ApiException.conflict("so_luong", "Mỗi sản phẩm trong giỏ tối đa " + CartMerge.TOI_DA + ", hãy giảm số lượng.");
        }
    }

    private void checkStock(long skuId, int quantity) {
        long available = cart.available(skuId);
        if (quantity <= available) return;
        throw ApiException.conflict("so_luong", available == 0 ? "Sản phẩm tạm hết hàng." : "Chỉ còn " + available + " sản phẩm trong kho.");
    }

    private long user(String email) {
        return users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
