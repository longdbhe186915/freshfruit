package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.KiemTraRequest;
import com.group6.freshfruit.dto.PhieuMuaRequest;
import com.group6.freshfruit.repository.KhoRepository;
import com.group6.freshfruit.repository.PhieuMuaRepository;
import com.group6.freshfruit.util.MaChungTu;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc phiếu mua: nhà cung cấp còn hoạt động, hạn dùng sau ngày thu hoạch, kiểm chất lượng một lần, lô chỉ sinh khi có kg đạt.
 * LUỒNG: staff/nhap-hang.js -> PhieuMuaController -> PhieuMuaService -> PhieuMuaRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Lô chỉ sinh khi kiểm chất lượng có kg đạt (DB không cho tạo lô trước đó). Đừng chuyển việc tạo lô sang lúc lập phiếu.
 */
@Service
@Transactional
public class PhieuMuaService {

    private final PhieuMuaRepository receipts;
    private final KhoRepository kho;
    private final NguoiDungRepository people;

    PhieuMuaService(PhieuMuaRepository receipts, KhoRepository kho, NguoiDungRepository people) {
        this.people = people;
        this.receipts = receipts;
        this.kho = kho;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        return receipts.list();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(long id) {
        var detail = new LinkedHashMap<>(receipts.find(id).orElseThrow(() -> LoiApiException.notFound("Không có phiếu mua này.")));
        detail.put("dong", receipts.lines(id));
        return detail;
    }

    public long create(PhieuMuaRequest form, String email) {
        if (!receipts.supplierActive(form.ncc_id())) {
            throw LoiApiException.invalid("ncc_id", "Nhà cung cấp không tồn tại hoặc đã ngừng.");
        }
        var today = MaChungTu.homNay();
        for (int i = 0; i < form.dong().size(); i++) {
            var line = form.dong().get(i);
            String at = "dong[" + i + "].";
            if (!receipts.productExists(line.san_pham_id())) throw LoiApiException.invalid(at + "san_pham_id", "Sản phẩm không tồn tại.");
            if (line.ngay_thu_hoach().isAfter(today)) throw LoiApiException.invalid(at + "ngay_thu_hoach", "Ngày thu hoạch không được ở tương lai.");
            if (!line.han_dung().isAfter(line.ngay_thu_hoach())) throw LoiApiException.invalid(at + "han_dung", "Hạn dùng phải sau ngày thu hoạch.");
        }
        long userId = user(email);
        long id = receipts.insertReceipt(people.shopId(), form.ncc_id(), MaChungTu.tao("PM"), today, userId);
        for (var line : form.dong()) {
            String supplierLot = line.ma_lo_ncc() == null || line.ma_lo_ncc().isBlank() ? null : line.ma_lo_ncc().trim();
            receipts.insertLine(id, line.san_pham_id(), line.khoi_luong_kg(), line.don_gia(), line.ngay_thu_hoach(),
                    line.han_dung(), supplierLot);
        }
        return id;
    }

    /** Ghi kg đạt / không đạt một lần; có kg đạt thì sinh lô. */
    public void check(long lineId, KiemTraRequest form, String email) {
        var quantity = receipts.uncheckedQuantity(lineId)
                .orElseThrow(() -> LoiApiException.conflict("kg_dat", "Dòng không tồn tại hoặc đã được kiểm."));
        if (form.kg_dat().add(form.kg_khong_dat()).compareTo(quantity) > 0) {
            throw LoiApiException.invalid("kg_khong_dat", "Đạt cộng không đạt vượt khối lượng nhập.");
        }
        boolean noReason = form.ly_do() == null || form.ly_do().isBlank();
        if (form.kg_khong_dat().signum() > 0 && noReason) throw LoiApiException.invalid("ly_do", "Cần ghi lý do cho phần không đạt.");
        receipts.markChecked(lineId, form.kg_dat(), form.kg_khong_dat(), noReason ? null : form.ly_do().trim(), user(email));
        if (form.kg_dat().signum() > 0) receipts.insertLot(lineId, MaChungTu.tao("MN"));
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }
}
