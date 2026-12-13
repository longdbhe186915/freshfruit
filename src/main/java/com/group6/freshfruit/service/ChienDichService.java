package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.ChienDichDto;
import com.group6.freshfruit.dto.ChienDichRequest;
import com.group6.freshfruit.repository.ChienDichRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.util.ThoiGian;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chiến dịch khuyến mãi phía shop: danh sách, tạo, sửa, đổi trạng thái và gán sản phẩm.
 *
 * LUỒNG: templates/shop-owner/catalog/chien-dich.html + static/js/shop-owner/chien-dich.js
 *        -> ChienDichController -> ChienDichService -> ChienDichRepository -> campaigns, campaign_products.
 *
 * LƯU Ý KHI SỬA:
 * - Trạng thái lưu trong DB chỉ là ý định của shop (draft/active/ended). Giao diện khách phải kiểm thêm
 *   cửa sổ thời gian; service `dangChay()` là chỗ duy nhất quyết định "đang chạy".
 * - Sửa chiến dịch đã `ended` bị chặn: banner/lịch sử của chiến dịch cũ phải giữ nguyên.
 */
@Service
@Transactional
public class ChienDichService {

    private static final Set<String> TRANG_THAI = Set.of("draft", "active", "ended");

    private final ChienDichRepository campaigns;
    private final NguoiDungRepository people;

    ChienDichService(ChienDichRepository campaigns, NguoiDungRepository people) {
        this.campaigns = campaigns;
        this.people = people;
    }

    @Transactional(readOnly = true)
    public List<ChienDichDto> list(String trangThai, String tuKhoa) {
        return campaigns.cuaShop(people.shopId(), blank(trangThai) ? null : trangThai.trim(),
                blank(tuKhoa) ? null : tuKhoa.trim()).stream().map(ChienDichDto::tu).toList();
    }

    @Transactional(readOnly = true)
    public ChienDichDto detail(long id) {
        var campaign = campaigns.motCuaShop(people.shopId(), id)
                .orElseThrow(() -> LoiApiException.notFound("Không có chiến dịch này."));
        return ChienDichDto.tu(campaign, campaigns.sanPham(id));
    }

    @Transactional(readOnly = true)
    public List<ChienDichRepository.LuaChonSanPham> sanPham() {
        return campaigns.sanPhamDangBan(people.shopId());
    }

    public long create(ChienDichRequest form) {
        LocalDateTime batDau = ngay(form.bat_dau(), "bat_dau");
        LocalDateTime ketThuc = ngay(form.ket_thuc(), "ket_thuc");
        if (!ketThuc.isAfter(batDau)) throw LoiApiException.invalid("ket_thuc", "Ngày kết thúc phải sau ngày bắt đầu.");
        String trangThai = blank(form.trang_thai()) ? "draft" : form.trang_thai();
        if (!TRANG_THAI.contains(trangThai)) throw LoiApiException.invalid("trang_thai", "Trạng thái không hợp lệ.");
        long id = campaigns.insert(people.shopId(), form.ten().trim(), form.banner(), form.mo_ta(),
                batDau, ketThuc, trangThai);
        campaigns.thaySanPham(id, form.san_pham());
        return id;
    }

    public void update(long id, ChienDichRequest form) {
        long shopId = people.shopId();
        var hienTai = campaigns.motCuaShop(shopId, id)
                .orElseThrow(() -> LoiApiException.notFound("Không có chiến dịch này."));
        if ("ended".equals(hienTai.trangThai())) {
            throw LoiApiException.conflict(null, "Chiến dịch đã kết thúc, không sửa được.");
        }
        LocalDateTime batDau = ngay(form.bat_dau(), "bat_dau");
        LocalDateTime ketThuc = ngay(form.ket_thuc(), "ket_thuc");
        if (!ketThuc.isAfter(batDau)) throw LoiApiException.invalid("ket_thuc", "Ngày kết thúc phải sau ngày bắt đầu.");
        if (campaigns.update(shopId, id, form.ten().trim(), form.banner(), form.mo_ta(), batDau, ketThuc) == 0) {
            throw LoiApiException.conflict(null, "Chiến dịch vừa đổi trạng thái, hãy tải lại.");
        }
        campaigns.thaySanPham(id, form.san_pham());
    }

    /** `draft` → `active` → `ended`; không mở lại chiến dịch đã kết thúc. */
    public void doiTrangThai(long id, String den) {
        long shopId = people.shopId();
        var hienTai = campaigns.motCuaShop(shopId, id)
                .orElseThrow(() -> LoiApiException.notFound("Không có chiến dịch này."));
        if (!TRANG_THAI.contains(den)) throw LoiApiException.invalid("trang_thai", "Trạng thái không hợp lệ.");
        if ("ended".equals(hienTai.trangThai())) {
            throw LoiApiException.conflict(null, "Chiến dịch đã kết thúc, không đổi trạng thái được.");
        }
        if (den.equals(hienTai.trangThai())) throw LoiApiException.conflict(null, "Chiến dịch đang ở trạng thái này.");
        if ("active".equals(den) && !hienTai.ketThuc().isAfter(ThoiGian.nowUtc())) {
            throw LoiApiException.conflict("ket_thuc", "Ngày kết thúc đã qua, hãy sửa lịch trước khi chạy.");
        }
        if (campaigns.doiTrangThai(shopId, id, hienTai.trangThai(), den) == 0) {
            throw LoiApiException.conflict(null, "Chiến dịch vừa thay đổi, hãy tải lại.");
        }
    }

    /** Đọc ngày người dùng gửi (giờ Việt Nam) → UTC để lưu DB; sai định dạng báo lỗi tại trường. */
    private static LocalDateTime ngay(String value, String field) {
        return ThoiGian.docNgay(value).orElseThrow(() ->
                LoiApiException.invalid(field, "Ngày không đúng định dạng (yyyy-MM-dd hoặc yyyy-MM-ddTHH:mm)."));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
