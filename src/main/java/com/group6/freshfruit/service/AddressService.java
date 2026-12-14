package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.AddressRequest;
import com.group6.freshfruit.repository.AddressRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sổ địa chỉ của khách: tối đa theo cấu hình, vùng phải là vùng giao đang mở, địa chỉ đầu tiên tự thành mặc định.
 * LUỒNG: customer/account, customer/checkout -> AddressController -> AddressService -> AddressRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Mỗi người chỉ một địa chỉ mặc định: luôn đổi qua AddressRepository.setDefault (bỏ mặc định cũ trước), đừng UPDATE is_default trực tiếp.
 */
@Service
@Transactional
public class AddressService {

    private final AddressRepository addresses;
    private final UserRepository people;

    AddressService(AddressRepository addresses, UserRepository people) {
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

    public long create(AddressRequest form, String email) {
        long userId = user(email);
        checkZone(form.vung_id());
        if (addresses.count(userId) >= addresses.maxPerUser(people.shopId())) {
            throw ApiException.conflict(null, "Đã đủ số địa chỉ tối đa, hãy xóa bớt trước khi thêm.");
        }
        boolean first = addresses.count(userId) == 0;
        long id = addresses.insert(userId, form.ten_nguoi_nhan().trim(), form.sdt(), form.dia_chi().trim(), form.vung_id());
        if (first) addresses.setDefault(userId, id);
        return id;
    }

    public void update(long id, AddressRequest form, String email) {
        checkZone(form.vung_id());
        if (addresses.update(user(email), id, form.ten_nguoi_nhan().trim(), form.sdt(), form.dia_chi().trim(), form.vung_id()) == 0) {
            throw ApiException.notFound("Không có địa chỉ này.");
        }
    }

    public void delete(long id, String email) {
        if (addresses.delete(user(email), id) == 0) throw ApiException.notFound("Không có địa chỉ này.");
    }

    public void makeDefault(long id, String email) {
        long userId = user(email);
        addresses.find(userId, id).orElseThrow(() -> ApiException.notFound("Không có địa chỉ này."));
        addresses.setDefault(userId, id);
    }

    private void checkZone(long zoneId) {
        addresses.zone(zoneId).orElseThrow(() -> ApiException.invalid("vung_id", "Vùng giao không tồn tại hoặc đã đóng."));
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
