package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.DongGioHangRequest;
import com.group6.freshfruit.dto.ThemVaoGioComboRequest;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.GioHangRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giỏ hàng của khách. Chỉ thêm SKU đang bán có giá; số lượng không vượt tồn khả dụng.
 * Giá lúc thêm được lưu để báo khi giá đổi; khách bấm chấp nhận thì cập nhật về giá hiện hành.
 * LUỒNG: customer/cart/gio-hang.html + js -> GioHangController -> GioHangService -> GioHangRepository.
 *
 * LƯU Ý KHI SỬA:
 * - business.md ghi giỏ không kiểm tồn, code hiện kiểm khi thêm và đổi số lượng (câu hỏi Q1 trong feat-dat-hang). Người phụ trách giỏ hàng quyết giữ hay bỏ.
 * - Chưa có giỏ guest và gộp giỏ (CartService.mergeGuestCart trong shared_context.md).
 */
@Service
@Transactional
public class GioHangService {

    private final GioHangRepository cart;
    private final ComboRepository combos;
    private final NguoiDungRepository users;

    GioHangService(GioHangRepository cart, ComboRepository combos, NguoiDungRepository users) {
        this.cart = cart;
        this.combos = combos;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> items(String email) {
        return cart.items(user(email));
    }

    public void add(DongGioHangRequest form, String email) {
        if (form.sku_id() == null) throw LoiApiException.invalid("sku_id", "Chọn sản phẩm.");
        long userId = user(email);
        var price = cart.sellingPrice(form.sku_id()).orElseThrow(() -> LoiApiException.conflict("sku_id", "Sản phẩm đã ngừng bán hoặc chưa có giá."));
        long cartId = cart.cartId(userId);
        int total = cart.quantityOf(cartId, form.sku_id()) + form.so_luong();
        checkStock(form.sku_id(), total);
        cart.upsert(cartId, form.sku_id(), total, price);
    }

    public void addCombo(ThemVaoGioComboRequest form, String email) {
        long userId = user(email);
        long shopId = users.shopId();
        var combo = combos.dangBanMot(shopId, form.combo_id())
                .orElseThrow(() -> LoiApiException.conflict("combo_id", "Combo không tồn tại hoặc đã ngừng bán."));
        if (combos.thanhPhan(form.combo_id()).isEmpty()) {
            throw LoiApiException.conflict("combo_id", "Combo chưa có thành phần, chưa bán được.");
        }
        int total = cart.comboQuantityOf(cart.cartId(userId), form.combo_id()) + form.so_luong();
        cart.upsertCombo(cart.cartId(userId), form.combo_id(), total, combo.gia());
    }

    public void setQuantity(long itemId, DongGioHangRequest form, String email) {
        long userId = user(email);
        var item = cart.items(userId).stream().filter(i -> ((Number) i.get("id")).longValue() == itemId).findFirst()
                .orElseThrow(() -> LoiApiException.notFound("Không có dòng này trong giỏ."));
        Object comboId = item.get("combo_id");
        if (comboId != null) {
            combos.dangBanMot(users.shopId(), ((Number) comboId).longValue())
                    .orElseThrow(() -> LoiApiException.conflict("combo_id", "Combo đã ngừng bán, hãy xóa khỏi giỏ."));
        } else {
            checkStock(((Number) item.get("sku_id")).longValue(), form.so_luong());
        }
        cart.setQuantity(userId, itemId, form.so_luong());
    }

    public void remove(long itemId, String email) {
        if (cart.remove(user(email), itemId) == 0) throw LoiApiException.notFound("Không có dòng này trong giỏ.");
    }

    public void clear(String email) {
        cart.clear(cart.cartId(user(email)));
    }

    public void acceptNewPrices(String email) {
        cart.refreshPrices(user(email));
    }

    private void checkStock(long skuId, int quantity) {
        long available = cart.available(skuId);
        if (quantity > available) throw LoiApiException.conflict("so_luong", "Chỉ còn " + available + " sản phẩm trong kho.");
    }

    private long user(String email) {
        return users.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }
}
