package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.DiaChiRequest;
import com.group6.freshfruit.repository.DiaChiRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sổ địa chỉ của khách: tối đa theo cấu hình, vùng phải là vùng giao đang mở, địa chỉ đầu tiên tự thành mặc định.
 * LUỒNG: customer/account, customer/checkout -> DiaChiController -> DiaChiService -> DiaChiRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Mỗi người chỉ một địa chỉ mặc định: luôn đổi qua DiaChiRepository.setDefault (bỏ mặc định cũ trước), đừng UPDATE is_default trực tiếp.
 */
@Service
@Transactional
public class DiaChiService {

    private final DiaChiRepository addresses;
    private final NguoiDungRepository people;

    DiaChiService(DiaChiRepository addresses, NguoiDungRepository people) {
        this.people = people;
        this.addresses = addresses;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String email) {
        return addresses.list(user(email));
    }

    /** Vùng giao và khung giờ cho màn thêm địa chỉ và thanh toán. */
    @Transactional(readOnly = true)
    public Map<String, Object> deliveryOptions() {
        return Map.of("vung", addresses.zones(), "khung_gio", addresses.slots());
    }

    public long create(DiaChiRequest form, String email) {
        long userId = user(email);
        checkZone(form.vung_id());
        if (addresses.count(userId) >= addresses.maxPerUser(people.shopId())) {
            throw LoiApiException.conflict(null, "Đã đủ số địa chỉ tối đa, hãy xóa bớt trước khi thêm.");
        }
        boolean first = addresses.count(userId) == 0;
        long id = addresses.insert(userId, form.ten_nguoi_nhan().trim(), form.sdt(), form.dia_chi().trim(), form.vung_id());
        if (first) addresses.setDefault(userId, id);
        return id;
    }

    public void update(long id, DiaChiRequest form, String email) {
        checkZone(form.vung_id());
        if (addresses.update(user(email), id, form.ten_nguoi_nhan().trim(), form.sdt(), form.dia_chi().trim(), form.vung_id()) == 0) {
            throw LoiApiException.notFound("Không có địa chỉ này.");
        }
    }

    public void delete(long id, String email) {
        if (addresses.delete(user(email), id) == 0) throw LoiApiException.notFound("Không có địa chỉ này.");
    }

    public void makeDefault(long id, String email) {
        long userId = user(email);
        addresses.find(userId, id).orElseThrow(() -> LoiApiException.notFound("Không có địa chỉ này."));
        addresses.setDefault(userId, id);
    }

    private void checkZone(long zoneId) {
        addresses.zone(zoneId).orElseThrow(() -> LoiApiException.invalid("vung_id", "Vùng giao không tồn tại hoặc đã đóng."));
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }
}
