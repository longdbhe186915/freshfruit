package com.group6.freshfruit.service.account;

import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.account.AddressRequest;
import com.group6.freshfruit.repository.account.AddressRepository;
import com.group6.freshfruit.util.TextSearch;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.delivery.DeliveryAddressCatalog;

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

    @Transactional(readOnly = true)
    public Map<String, Object> profileDeliveryOptions() {
        return Map.of("tinh", DeliveryAddressCatalog.PROVINCES,
                "xa_giao", DeliveryAddressCatalog.deliverable(addresses.zones()));
    }

    public long create(AddressRequest form, String email) {
        long userId = user(email);
        var address = resolve(form);
        if (addresses.count(userId) >= addresses.maxPerUser(people.shopId())) {
            throw ApiException.conflict(null, "Đã đủ số địa chỉ tối đa, hãy xóa bớt trước khi thêm.");
        }
        boolean first = addresses.count(userId) == 0;
        long id = addresses.insert(userId, form.ten_nguoi_nhan().trim(), form.sdt(), address.line(), address.zoneId());
        if (first) addresses.setDefault(userId, id);
        return id;
    }

    public void update(long id, AddressRequest form, String email) {
        var address = resolve(form);
        if (addresses.update(user(email), id, form.ten_nguoi_nhan().trim(), form.sdt(), address.line(), address.zoneId()) == 0) {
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

    private record ResolvedAddress(String line, long zoneId) {}

    private ResolvedAddress resolve(AddressRequest form) {
        var line = form.dia_chi().trim();
        if (!hasAddressDetails(line)) {
            throw ApiException.invalid("dia_chi", "Nhập số nhà và tên đường hoặc tên thôn, xóm.");
        }
        if (form.tinh_ma() != null || form.xa_ma() != null) {
            var ward = DeliveryAddressCatalog.requireWard(form.tinh_ma(), form.xa_ma(), addresses.zones());
            var fullLine = line + ", " + ward.name() + ", Hà Nội";
            if (fullLine.length() > 500) throw ApiException.invalid("dia_chi", "Địa chỉ tối đa 500 ký tự.");
            return new ResolvedAddress(fullLine, ward.zoneId());
        }
        if (form.vung_id() == null || addresses.zone(form.vung_id()).isEmpty()) {
            throw ApiException.invalid("vung_id", "Vùng giao không tồn tại hoặc đã đóng.");
        }
        return new ResolvedAddress(line, form.vung_id());
    }

    private static boolean hasAddressDetails(String line) {
        var text = TextSearch.boDau(line).replaceAll("\\s+", " ").strip();
        if (text.matches("(thon|xom|ap|ban|lang) [a-z]{2,}.*")) return true;
        if (!text.matches(".*\\d.*")) return false;
        var name = text.replaceAll("\\b(so|nha|ngo|ngach|hem|duong|pho|thon|xom|ap|ban)\\b", " ");
        return name.matches(".*\\b[a-z]{2,}\\b.*") || text.matches(".*\\d.*\\b(duong|pho) (so )?\\d+.*");
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
