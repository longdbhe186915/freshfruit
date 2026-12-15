package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.CartItemRequest;
import com.group6.freshfruit.dto.AddComboToCartRequest;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.CartRepository;
import com.group6.freshfruit.util.GuestCartCookie;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
 *   là CHUYEN_HET hoặc GOP_VA_THANH_TOAN, và mở /thanh-toan khi đi từ nút thanh toán.
 * - business.md ghi giỏ không kiểm tồn, code hiện kiểm khi thêm và đổi số lượng (câu hỏi Q1 trong feat-dat-hang).
 */
@Service
@Transactional
public class CartService {

    private final CartRepository cart;
    private final ComboRepository combos;
    private final UserRepository users;
    private final Clock clock;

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
            out.put("dong", gioTam(guestToken).map(cart::itemsOfCart).orElse(List.of()));
            out.put("can_hoi_gop", false);
            out.put("so_dong_gio_tam", 0);
            return out;
        }
        var dong = cart.items(user(email));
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
        cart.upsertCombo(cartId, form.combo_id(), total, combo.gia());
    }

    public void setQuantity(long itemId, CartItemRequest form, String email, String guestToken) {
        long cartId = gioDangCo(email, guestToken);
        var item = cart.itemsOfCart(cartId).stream().filter(i -> ((Number) i.get("id")).longValue() == itemId).findFirst()
                .orElseThrow(() -> ApiException.notFound("Không có dòng này trong giỏ."));
        Object comboId = item.get("combo_id");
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
     * Nơi gọi xóa cookie ff_guest khi kết quả là CHUYEN_HET hoặc GOP_VA_THANH_TOAN.
     */
    public CartMerge.QuyetDinh sauDangNhap(String guestToken, String email, boolean tuThanhToan) {
        return sauDangNhap(guestToken, user(email), tuThanhToan);
    }

    public CartMerge.QuyetDinh sauDangNhap(String guestToken, long userId, boolean tuThanhToan) {
        var tam = gioTam(guestToken);
        boolean tamCoHang = tam.map(cart::countLines).orElse(0) > 0;
        boolean taiKhoanCoHang = cart.userCartId(userId).map(cart::countLines).orElse(0) > 0;
        var quyetDinh = CartMerge.quyetDinh(tamCoHang, taiKhoanCoHang, tuThanhToan);
        if (quyetDinh == CartMerge.QuyetDinh.CHUYEN_HET || quyetDinh == CartMerge.QuyetDinh.GOP_VA_THANH_TOAN) {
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

    private void checkStock(long skuId, int quantity) {
        long available = cart.available(skuId);
        if (quantity <= available) return;
        throw ApiException.conflict("so_luong", available == 0 ? "Sản phẩm tạm hết hàng." : "Chỉ còn " + available + " sản phẩm trong kho.");
    }

    private long user(String email) {
        return users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
