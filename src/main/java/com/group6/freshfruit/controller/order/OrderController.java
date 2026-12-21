package com.group6.freshfruit.controller.order;

import com.group6.freshfruit.dto.order.PlaceOrderRequest;
import com.group6.freshfruit.dto.inventory.ReasonRequest;
import com.group6.freshfruit.dto.order.OrderPreviewRequest;
import com.group6.freshfruit.service.order.OrderService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API đơn hàng của khách (/api/don-hang) và duyệt đơn của shop (/api/quan-tri/don-hang). Quyền ở config/SecurityConfig. */
@RestController
@RequestMapping
class OrderController {

    private final OrderService service;

    OrderController(OrderService service) {
        this.service = service;
    }

    /**
     * Tính tạm: giỏ + địa chỉ + voucher + điểm, không ghi gì.
     * JS thanh toán gọi mỗi lần khách đổi địa chỉ, mã giảm giá hay số điểm.
     */
    @PostMapping("/api/dat-hang/tinh-tam")
    Object tinhTam(@RequestBody OrderPreviewRequest form, Principal user) {
        return service.tinhTam(form, user.getName());
    }

    /**
     * Hai lần gửi cùng khóa chạy song song: lần sau đụng UNIQUE uq_orders_idem. Bắt ở đây (ngoài transaction của place,
     * nên phiếu giữ hàng của lần lỗi đã rollback) rồi trả đơn đã tạo của chính khách; khóa của người khác thì giữ lỗi 409.
     */
    @PostMapping("/api/don-hang")
    Object place(@Valid @RequestBody PlaceOrderRequest form, Principal user) {
        try {
            return Map.of("id", service.place(form, user.getName()));
        } catch (DuplicateKeyException e) {
            return Map.of("id", service.donTheoKhoa(form.khoa_chong_trung(), user.getName()).orElseThrow(() -> e));
        }
    }

    @GetMapping("/api/don-hang")
    Object mine(Principal user) {
        return service.lichSuMua(user.getName());
    }

    @GetMapping("/api/don-hang/{id}")
    Object get(@PathVariable Long id, Principal user) {
        return service.detailForCustomer(id, user.getName());
    }

    @PostMapping("/api/don-hang/{id}/huy")
    Object cancel(@PathVariable Long id, @RequestBody(required = false) ReasonRequest form, Principal user) {
        service.cancel(id, form == null ? null : form.ly_do(), user.getName());
        return Map.of("ok", true);
    }

    /** Mua lại đơn đã hủy hoặc đã nhận: cho các món vào giỏ, trả `{so_dong_da_them, bo_qua}`. */
    @PostMapping("/api/don-hang/{id}/mua-lai")
    Object buyAgain(@PathVariable Long id, Principal user) {
        return service.muaLai(id, user.getName());
    }

    @PostMapping("/api/don-hang/{id}/xac-nhan-da-nhan")
    Object confirmReceived(@PathVariable Long id, Principal user) {
        service.confirmReceived(id, user.getName());
        return Map.of("ok", true);
    }

    @GetMapping("/api/quan-tri/don-hang")
    Object listForShop(@RequestParam(value = "trangThai", required = false) String status) {
        return service.listForShop(status);
    }

    @GetMapping("/api/quan-tri/san-pham/{id}/don-mua")
    Object salesOfProduct(@PathVariable Long id) {
        return service.salesOfProduct(id);
    }

    @GetMapping("/api/quan-tri/don-hang/{id}")
    Object detail(@PathVariable Long id) {
        return service.detail(id);
    }

    @GetMapping("/api/quan-tri/don-hang/{id}/canh-bao-gia-von")
    Object costWarning(@PathVariable Long id) {
        return service.costWarning(id);
    }

    @PostMapping("/api/quan-tri/don-hang/{id}/duyet")
    Object approve(@PathVariable Long id, Principal user) {
        service.approve(id, user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/quan-tri/don-hang/{id}/tu-choi")
    Object reject(@PathVariable Long id, @RequestBody ReasonRequest form, Principal user) {
        service.reject(id, form.ly_do(), user.getName());
        return Map.of("ok", true);
    }
}
