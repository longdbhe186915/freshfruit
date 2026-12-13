package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.CauHinhBanHangRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.util.ThoiGian;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giờ mở cửa (SPEC feat-dat-hang 2.3).
 * LUỒNG: shop-owner/config/cau-hinh-ban-hang.html + js/shop-owner/cau-hinh-ban-hang.js
 *        -> GioMoCuaController -> GioMoCuaService -> CauHinhBanHangRepository -> app_settings.
 *        DonHangService gọi kiemTraDangMo() ở đầu tinhTam() và place().
 * LƯU Ý KHI SỬA: quyết định mở/đóng nằm ở GioMoCua (thuần, có test); service chỉ đọc DB và ném lỗi.
 */
@Service
@Transactional
public class GioMoCuaService {

    private static final DateTimeFormatter HIEN_THI = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");

    private final CauHinhBanHangRepository settings;
    private final NguoiDungRepository people;
    private final Clock clock;

    @Autowired
    GioMoCuaService(CauHinhBanHangRepository settings, NguoiDungRepository people) {
        this(settings, people, Clock.system(ThoiGian.VN));
    }

    /** Cho test: cố định đồng hồ. */
    GioMoCuaService(CauHinhBanHangRepository settings, NguoiDungRepository people, Clock clock) {
        this.settings = settings;
        this.people = people;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public GioMoCua doc() {
        return settings.gioMoCua(people.shopId());
    }

    /** Kiểm định dạng và thứ tự rồi ghi; trả giá trị đọc lại từ DB. */
    public GioMoCua luu(String gioMo, String gioDong) {
        var gio = GioMoCua.tuChuoi(gioMo, gioDong);
        long shopId = people.shopId();
        settings.luuGioMoCua(shopId, gio);
        return settings.gioMoCua(shopId);
    }

    /** Ngoài giờ mở cửa thì ném 409 `STORE_CLOSED` kèm giờ mở lại. */
    @Transactional(readOnly = true)
    public void kiemTraDangMo() {
        var gio = doc();
        if (gio.dangMo(clock)) return;
        throw LoiApiException.conflictCode("STORE_CLOSED", "Cửa hàng đang đóng cửa (" + gio.mo() + " - " + gio.dong()
                + "), mở lại lúc " + gio.moLaiLuc(clock).format(HIEN_THI) + ". Bạn vẫn sửa được giỏ hàng.");
    }
}
