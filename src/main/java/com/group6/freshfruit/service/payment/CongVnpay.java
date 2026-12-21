package com.group6.freshfruit.service.payment;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cổng VNPay (API thanh toán 2.1.0): tạo URL thanh toán có chữ ký và kiểm chữ ký VNPay gửi về (SPEC feat-dat-hang 2.5).
 * LUỒNG: PaymentService.urlVnpay() gọi taoUrl(); PaymentService.vnpayBaoKetQua() (IPN và trang trả về) gọi dungChuKy().
 * LƯU Ý KHI SỬA:
 * - Mã TMN và chuỗi bí mật đọc từ biến môi trường VNPAY_TMN_CODE, VNPAY_HASH_SECRET (đặt trong application-local.yml).
 *   Không ghi giá trị thật vào code hay application.yml.
 * - Chữ ký: HMAC-SHA512 trên chuỗi các tham số vnp_* (trừ vnp_SecureHash, vnp_SecureHashType, giá trị rỗng),
 *   sắp theo tên, giá trị mã hóa URL (US-ASCII, khoảng trắng thành +) như code mẫu của VNPay.
 * - vnp_TxnRef là mã giao dịch bỏ dấu "-" (TT-261215-AB12CD -> TT261215AB12CD); maTuTxnRef() đổi ngược.
 * - Giờ gửi VNPay (vnp_CreateDate, vnp_ExpireDate) là giờ Việt Nam, dạng yyyyMMddHHmmss.
 */
@Component
public class CongVnpay {

    static final String PHIEN_BAN = "2.1.0";
    private static final DateTimeFormatter GIO_VNPAY = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;
    private final String returnUrl;

    CongVnpay(@Value("${freshfruit.vnpay.tmn-code:}") String tmnCode,
              @Value("${freshfruit.vnpay.hash-secret:}") String hashSecret,
              @Value("${freshfruit.vnpay.pay-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String payUrl,
              @Value("${freshfruit.vnpay.return-url:http://localhost:8080/thanh-toan/vnpay-tra-ve}") String returnUrl) {
        this.tmnCode = tmnCode == null ? "" : tmnCode.trim();
        this.hashSecret = hashSecret == null ? "" : hashSecret.trim();
        this.payUrl = payUrl;
        this.returnUrl = returnUrl;
    }

    /** Đủ mã TMN và chuỗi bí mật thì mới tạo được URL. */
    public boolean daCauHinh() {
        return !tmnCode.isEmpty() && !hashSecret.isEmpty();
    }

    /**
     * URL chuyển khách sang VNPay.
     * @param ma        mã giao dịch của mình (`payment_transactions.gateway_txn_ref`)
     * @param soTien    số tiền VND; gửi VNPay nhân 100
     * @param noiDung   nội dung chuyển khoản, chỉ chữ không dấu
     * @param taoLuc    giờ Việt Nam lúc tạo
     * @param hetHan    giờ Việt Nam hết hạn thanh toán (hạn của đơn)
     * @param ip        IP của khách
     */
    public String taoUrl(String ma, BigDecimal soTien, String noiDung, LocalDateTime taoLuc, LocalDateTime hetHan, String ip) {
        var p = new TreeMap<String, String>();
        p.put("vnp_Version", PHIEN_BAN);
        p.put("vnp_Command", "pay");
        p.put("vnp_TmnCode", tmnCode);
        p.put("vnp_Amount", soTienGui(soTien));
        p.put("vnp_CurrCode", "VND");
        p.put("vnp_TxnRef", txnRef(ma));
        p.put("vnp_OrderInfo", noiDung);
        p.put("vnp_OrderType", "other");
        p.put("vnp_Locale", "vn");
        p.put("vnp_ReturnUrl", returnUrl);
        p.put("vnp_IpAddr", ip == null || ip.isBlank() ? "127.0.0.1" : ip);
        p.put("vnp_CreateDate", taoLuc.format(GIO_VNPAY));
        p.put("vnp_ExpireDate", hetHan.format(GIO_VNPAY));
        String query = p.entrySet().stream()
                .map(e -> maHoa(e.getKey()) + "=" + maHoa(e.getValue()))
                .collect(Collectors.joining("&"));
        return payUrl + "?" + query + "&vnp_SecureHash=" + ky(p, hashSecret);
    }

    /** Tham số VNPay gửi về có đúng chữ ký không. Chưa cấu hình chuỗi bí mật thì coi như sai. */
    public boolean dungChuKy(Map<String, String> params) {
        String chuKy = params.get("vnp_SecureHash");
        if (hashSecret.isEmpty() || chuKy == null) return false;
        byte[] mongDoi = ky(params, hashSecret).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(mongDoi, chuKy.toLowerCase().getBytes(StandardCharsets.US_ASCII));
    }

    /** Chữ ký HMAC-SHA512 (hex thường) cho bộ tham số; test dùng để giả lời VNPay. */
    public static String ky(Map<String, String> params, String secret) {
        String duLieu = new TreeMap<>(params).entrySet().stream()
                .filter(e -> e.getKey().startsWith("vnp_") && !e.getKey().equals("vnp_SecureHash")
                        && !e.getKey().equals("vnp_SecureHashType") && e.getValue() != null && !e.getValue().isEmpty())
                .map(e -> e.getKey() + "=" + maHoa(e.getValue()))
                .collect(Collectors.joining("&"));
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(duLieu.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Không ký được tham số VNPay", e);
        }
    }

    /** Số tiền theo đơn vị VNPay (VND nhân 100, số nguyên). */
    public static String soTienGui(BigDecimal soTien) {
        return soTien.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    public static String txnRef(String ma) {
        return ma.replace("-", "");
    }

    /** TT261215AB12CD -> TT-261215-AB12CD (định dạng util/DocumentCode); sai dạng thì trả nguyên. */
    static String maTuTxnRef(String txnRef) {
        if (txnRef == null || txnRef.length() != 14 || txnRef.contains("-")) return txnRef;
        return txnRef.substring(0, 2) + "-" + txnRef.substring(2, 8) + "-" + txnRef.substring(8);
    }

    private static String maHoa(String s) {
        return URLEncoder.encode(s, StandardCharsets.US_ASCII);
    }
}
