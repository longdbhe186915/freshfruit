package com.group6.freshfruit.service;

import com.group6.freshfruit.dto.QuyTacDiemRequest;
import com.group6.freshfruit.repository.CauHinhDiemRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc tích/đổi điểm cho màn Shop Owner.
 *
 * LUỒNG: templates/shop-owner/catalog/cau-hinh-diem.html + static/js/shop-owner/cau-hinh-diem.js
 *        -> CauHinhDiemController -> CauHinhDiemService -> CauHinhDiemRepository -> app_settings.
 *        DiemThuongService đọc cùng repository nên đổi ở đây là khách thấy ngay, không cần khởi động lại.
 *
 * LƯU Ý KHI SỬA: ba khóa hợp lệ nằm trong CauHinhDiemRepository; không thêm khóa khác ở đây.
 */
@Service
@Transactional
public class CauHinhDiemService {

    private final CauHinhDiemRepository settings;
    private final NguoiDungRepository people;

    CauHinhDiemService(CauHinhDiemRepository settings, NguoiDungRepository people) {
        this.settings = settings;
        this.people = people;
    }

    @Transactional(readOnly = true)
    public CauHinhDiemRepository.QuyTacDiem doc() {
        return settings.doc(people.shopId());
    }

    /** Ghi cả ba khóa trong một transaction: không để cấu hình rơi vào trạng thái nửa mới nửa cũ. */
    public CauHinhDiemRepository.QuyTacDiem luu(QuyTacDiemRequest form) {
        long shopId = people.shopId();
        settings.ghi(shopId, CauHinhDiemRepository.TICH, form.diem_moi_vnd());
        settings.ghi(shopId, CauHinhDiemRepository.DOI, form.vnd_moi_diem());
        settings.ghi(shopId, CauHinhDiemRepository.TRAN_PCT, BigDecimal.valueOf(form.tran_phan_tram()));
        return settings.doc(shopId);
    }
}
