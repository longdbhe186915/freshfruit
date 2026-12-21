package com.group6.freshfruit.service.promotion;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.promotion.ComboDto;
import com.group6.freshfruit.dto.promotion.ComboRequest;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository.SellableLot;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.util.ImageStorage;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import com.group6.freshfruit.service.catalog.StorefrontStock;

/**
 * Combo phía shop: danh sách, tạo, sửa, ngừng bán.
 *
 * LUỒNG: templates/shop-owner/catalog/combo.html + static/js/shop-owner/combo.js
 *        -> ComboController -> ComboService -> ComboRepository -> combos, combo_items, order_items.
 *
 * LƯU Ý KHI SỬA:
 * - Đã phát sinh đơn cho combo thì KHÔNG sửa thành phần được: phải ngừng bán combo cũ rồi tạo combo mới
 *   (tên khác), để hóa đơn cũ vẫn trỏ đúng thành phần lúc bán. Đây là quyết định nghiệp vụ của nhóm.
 * - Tạo combo mới với thành phần đã thay đổi cần tên mới: trùng tên trả 409, không tự đổi tên.
 * - Combo `inactive` không bán được; mở bán lại được nếu thành phần vẫn đang bán.
 */
@Service
@Transactional
public class ComboService {

    private static final List<String> TRANG_THAI = List.of("draft", "active", "inactive");

    private final ComboRepository combos;
    private final UserRepository people;
    private final ProductVariantRepository variants;

    ComboService(ComboRepository combos, UserRepository people, ProductVariantRepository variants) {
        this.combos = combos;
        this.people = people;
        this.variants = variants;
    }

    @Transactional(readOnly = true)
    public List<ComboDto> list(String trangThai, String tuKhoa) {
        return combos.cuaShop(people.shopId(), blank(trangThai) ? null : trangThai.trim(),
                blank(tuKhoa) ? null : tuKhoa.trim()).stream().map(ComboDto::tu).toList();
    }

    /** Combo đang mở bán cho khách xem ở trang sản phẩm. */
    @Transactional(readOnly = true)
    public List<PublicCombo> dangBan() {
        return publicCombos(combos.dangBan(people.shopId()), false);
    }

    public record PublicCombo(long id, String ten, String mo_ta, java.math.BigDecimal gia, String anh, String trang_thai,
                              int so_thanh_phan, long so_luong_con_ban, LocalDate han_gan_nhat, boolean het_hang,
                              List<ComboDto.ThanhPhanDto> thanh_phan) {}

    @Transactional(readOnly = true)
    public PublicCombo publicDetail(long id) {
        var combo = combos.dangBanMot(people.shopId(), id)
                .orElseThrow(() -> ApiException.notFound("Không có combo này."));
        return publicCombos(List.of(combo), true).getFirst();
    }

    private List<PublicCombo> publicCombos(List<ComboRepository.Combo> rows, boolean detail) {
        var components = combos.publicComponents(rows.stream().map(ComboRepository.Combo::id).toList());
        var ids = components.values().stream().flatMap(List::stream)
                .map(ComboRepository.ThanhPhan::variantId).distinct().toList();
        var stock = ids.isEmpty() ? Map.<Long, List<SellableLot>>of() : variants.sellableLots(ids, StorefrontStock.today())
                .stream().collect(Collectors.groupingBy(SellableLot::getVariantId));
        return rows.stream().map(c -> {
            var items = components.getOrDefault(c.id(), List.of());
            var required = new LinkedHashMap<Long, Integer>();
            items.forEach(item -> required.merge(item.variantId(), item.soLuongTrongCombo(), Integer::sum));
            var availability = StorefrontStock.combo(required, stock);
            return new PublicCombo(c.id(), c.ten(), c.moTa(), c.gia(), c.anh(), c.trangThai(), c.soThanhPhan(),
                    availability.quantity(), availability.expiry(), availability.quantity() == 0,
                    detail ? items.stream().map(ComboDto.ThanhPhanDto::tu).toList() : List.of());
        }).toList();
    }

    @Transactional(readOnly = true)
    public ComboDto detail(long id) {
        long shopId = people.shopId();
        var combo = combos.motCuaShop(shopId, id).orElseThrow(() -> ApiException.notFound("Không có combo này."));
        return ComboDto.tu(combo, combos.thanhPhan(id));
    }

    @Transactional(readOnly = true)
    public List<ComboDto.LuaChonBienTheDto> bienThe() {
        return combos.bienTheDangBan(people.shopId()).stream().map(ComboDto.LuaChonBienTheDto::tu).toList();
    }

    public long create(ComboRequest form) {
        long shopId = people.shopId();
        String ten = form.ten().trim();
        if (combos.findIdByName(shopId, ten).isPresent()) {
            throw ApiException.conflict("ten", "Đã có combo cùng tên. Combo cũ đã phát sinh đơn thì đặt tên mới.");
        }
        String trangThai = comboStatus(form.trang_thai(), "draft");
        long id = combos.insert(shopId, ten, form.mo_ta(), form.gia(), trangThai);
        combos.thayThanhPhan(id, form.thanh_phan());
        return id;
    }

    /** Sửa combo: đổi thông tin luôn được (trừ combo đã ngừng), đổi thành phần chỉ khi chưa có đơn. */
    public void update(long id, ComboRequest form) {
        long shopId = people.shopId();
        var combo = combos.motCuaShop(shopId, id).orElseThrow(() -> ApiException.notFound("Không có combo này."));
        if ("inactive".equals(combo.trangThai())) {
            throw ApiException.conflict(null, "Combo đã ngừng bán, không sửa được. Hãy tạo combo mới.");
        }
        String ten = form.ten().trim();
        combos.findIdByName(shopId, ten)
                .filter(other -> other != id)
                .ifPresent(other -> {
                    throw ApiException.conflict("ten", "Đã có combo cùng tên.");
                });

        boolean doiThanhPhan = !cungThanhPhan(combos.thanhPhan(id), form.thanh_phan());
        if (doiThanhPhan && combo.daBan() > 0) {
            throw ApiException.conflict("thanh_phan",
                    "Combo đã có " + combo.daBan() + " đơn. Ngừng bán combo này và tạo combo mới khi đổi thành phần.");
        }
        if (combos.update(shopId, id, ten, form.mo_ta(), form.gia()) == 0) {
            throw ApiException.conflict(null, "Combo vừa thay đổi trạng thái, hãy tải lại.");
        }
        if (doiThanhPhan) combos.thayThanhPhan(id, form.thanh_phan());
    }

    /** Tải ảnh đại diện; combo không thuộc shop hoặc đã ngừng bán không được ghi. */
    public void addImage(long id, MultipartFile file) {
        long shopId = people.shopId();
        combos.motCuaShop(shopId, id).orElseThrow(() -> ApiException.notFound("Không có combo này."));
        String url = ImageStorage.luu(file);
        if (combos.updateImage(shopId, id, url) == 0) {
            throw ApiException.conflict(null, "Combo đã ngừng bán, không sửa được.");
        }
    }

    /** Ngừng bán hoặc mở bán lại; `draft` chỉ dùng khi tạo. */
    public void doiTrangThai(long id, String den) {
        long shopId = people.shopId();
        var combo = combos.motCuaShop(shopId, id).orElseThrow(() -> ApiException.notFound("Không có combo này."));
        String tu = combo.trangThai();
        if (!"active".equals(den) && !"inactive".equals(den) && !"draft".equals(den)) {
            throw ApiException.invalid("trang_thai", "Trạng thái combo không hợp lệ.");
        }
        if (den.equals(tu)) throw ApiException.conflict(null, "Combo đang ở trạng thái này.");
        if (combos.doiTrangThai(shopId, id, tu, den) == 0) {
            throw ApiException.conflict(null, "Combo vừa thay đổi, hãy tải lại.");
        }
    }

    /** So sánh thành phần cũ với yêu cầu: chỉ đổi khi tập biến thể hoặc số lượng khác. */
    private static boolean cungThanhPhan(List<ComboRepository.ThanhPhan> cu, Map<Long, Integer> moi) {
        if (cu.size() != moi.size()) return false;
        return cu.stream().allMatch(tp -> moi.containsKey(tp.variantId())
                && moi.get(tp.variantId()) == tp.soLuongTrongCombo());
    }

    private static String comboStatus(String value, String macDinh) {
        if (blank(value)) return macDinh;
        if (!TRANG_THAI.contains(value)) throw ApiException.invalid("trang_thai", "Trạng thái combo không hợp lệ.");
        return value;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
