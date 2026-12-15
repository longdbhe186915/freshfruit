package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.ComboDto;
import com.group6.freshfruit.dto.ComboRequest;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.util.ImageStorage;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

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

    ComboService(ComboRepository combos, UserRepository people) {
        this.combos = combos;
        this.people = people;
    }

    @Transactional(readOnly = true)
    public List<ComboDto> list(String trangThai, String tuKhoa) {
        return combos.cuaShop(people.shopId(), blank(trangThai) ? null : trangThai.trim(),
                blank(tuKhoa) ? null : tuKhoa.trim()).stream().map(ComboDto::tu).toList();
    }

    /** Combo đang mở bán cho khách xem ở trang sản phẩm. */
    @Transactional(readOnly = true)
    public List<ComboDto> dangBan() {
        return combos.dangBan(people.shopId()).stream().map(ComboDto::tu).toList();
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
