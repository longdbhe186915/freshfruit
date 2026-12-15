package com.group6.freshfruit.controller;

<<<<<<< HEAD:src/main/java/com/group6/freshfruit/controller/ThanhToanController.java
import com.group6.freshfruit.dto.KetQuaGiaLapRequest;
import com.group6.freshfruit.dto.TaoLinkThanhToanRequest;
import com.group6.freshfruit.service.ThanhToanService;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
=======
import com.group6.freshfruit.dto.SimulatedPaymentResultRequest;
import com.group6.freshfruit.dto.CreatePaymentLinkRequest;
import com.group6.freshfruit.service.PaymentService;
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/controller/PaymentController.java
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API thanh toán online qua VNPay (docs/api/CRMS-API.md, mục "Giỏ hàng, đặt hàng, thanh toán").
 * Quyền: khách đã đăng nhập; service chỉ cho chủ đơn (đơn người khác trả 404).
 * Riêng GET /api/thanh-toan/vnpay-ipn và GET /thanh-toan/vnpay-tra-ve mở công khai (BaoMatConfig): VNPay gọi, chỉ tin chữ ký.
 */
@RestController
class PaymentController {

    private final PaymentService service;

    PaymentController(PaymentService service) {
        this.service = service;
    }

    /** `{don_hang_id}` -> `{ma_giao_dich, url}`; dùng cả khi trả lại. */
    @PostMapping("/api/thanh-toan/tao-link")
    Map<String, String> taoLink(@Valid @RequestBody CreatePaymentLinkRequest form, Principal user) {
        return service.taoLink(form.don_hang_id(), user.getName());
    }

    /** URL sang VNPay đã ký cho giao dịch còn chờ trả: `{url}`. Chưa cấu hình VNPay thì 409 kèm câu cho khách. */
    @PostMapping("/api/thanh-toan/vnpay/{ma}")
    Map<String, String> urlVnpay(@PathVariable String ma, Principal user, HttpServletRequest req) {
        return service.urlVnpay(ma, user.getName(), req.getRemoteAddr());
    }

    /**
     * IPN của VNPay: tham số vnp_* trên query. Luôn trả 200 `{RspCode, Message}` theo tài liệu VNPay
     * (00 xong, 01 không thấy giao dịch, 02 đã xử lý, 04 sai số tiền, 97 sai chữ ký, 99 lỗi khác).
     */
    @GetMapping("/api/thanh-toan/vnpay-ipn")
    Map<String, String> vnpayIpn(@RequestParam Map<String, String> params) {
        try {
            var kq = service.vnpayBaoKetQua(params);
            return Map.of("RspCode", kq.rspCode(), "Message", kq.message());
        } catch (RuntimeException e) {
            return Map.of("RspCode", "99", "Message", "Unknown error");
        }
    }

    /**
     * VNPay đưa khách về đây sau khi trả (vnp_ReturnUrl). Kiểm chữ ký và ghi kết quả như IPN (chạy máy local thì
     * VNPay không gọi được IPN), rồi chuyển sang trang kết quả. Chữ ký sai hoặc không thấy giao dịch: về đơn hàng của tôi.
     */
    @GetMapping("/thanh-toan/vnpay-tra-ve")
    ResponseEntity<Void> vnpayTraVe(@RequestParam Map<String, String> params) {
        String ma;
        try {
            ma = service.vnpayBaoKetQua(params).ma();
        } catch (RuntimeException e) {
            // Cùng lúc IPN đang ghi: kết quả do IPN lưu, trang kết quả vẫn đọc được.
            ma = service.maHopLe(params);
        }
        String toi = ma == null ? "/don-hang-cua-toi" : "/thanh-toan/ket-qua?ma=" + URLEncoder.encode(ma, StandardCharsets.UTF_8);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(toi)).build();
    }

    /** Nút giả lập trên trang thanh toán: chỉ `{ket_qua: "that_bai"}`; trả hành động đã làm. */
    @PostMapping("/api/thanh-toan/gia-lap/{ma}")
    Map<String, String> giaLap(@PathVariable String ma, @RequestBody SimulatedPaymentResultRequest form, Principal user) {
        return Map.of("hanh_dong", service.giaLap(ma, form.ket_qua(), user.getName()).name());
    }

    /** Chỉ đọc, không ghi DB. */
    @GetMapping("/api/thanh-toan/ket-qua")
    Map<String, Object> ketQua(@RequestParam String ma, Principal user) {
        return service.ketQua(ma, user.getName());
    }
}
