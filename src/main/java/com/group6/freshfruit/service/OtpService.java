package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.NguoiDungRepository;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mã OTP: sinh, lưu bản băm vào auth_tokens, gửi email, kiểm tra. Không ghi mã vào log.
 * Luồng đặt mật khẩu của lời mời Admin dùng mật khẩu ngẫu nhiên gửi trong email, KHÔNG dùng OTP.
 * OTP phục vụ đăng ký (`otp_activate`) và quên mật khẩu (`otp_reset`).
 * LUỒNG: XacThucController / QuenMatKhauController -> XacThucService -> OtpService -> NguoiDungRepository.
 */
@Service
public class OtpService {

    /** Loại mã cho luồng khách tự đăng ký. */
    public static final String KICH_HOAT = "otp_activate";

    /** Loại mã cho luồng quên mật khẩu (tài khoản đã active). */
    public static final String DAT_LAI = "otp_reset";

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    private final NguoiDungRepository users;
    private final ObjectProvider<JavaMailSender> mail;
    private final SecureRandom random = new SecureRandom();
    // shortcut: khóa HMAC nằm trong bộ nhớ (khởi động lại thì mã cũ hỏng); chạy nhiều instance thì đưa vào cấu hình.
    private final SecretKeySpec key;

    OtpService(NguoiDungRepository users, ObjectProvider<JavaMailSender> mail) {
        this.users = users;
        this.mail = mail;
        var bytes = new byte[32];
        random.nextBytes(bytes);
        key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    /** Mã kích hoạt đăng ký. Giữ chữ ký cũ để luồng đăng ký không phải đổi. */
    @Transactional
    public String newCode(long userId) {
        return newCode(userId, KICH_HOAT);
    }

    /** Thu hồi mã cũ cùng loại rồi tạo mã mới. Trả null nếu chưa đủ 60 giây từ lần tạo trước. */
    @Transactional
    public String newCode(long userId, String tokenType) {
        boolean tooSoon = users.otpSentWithin60s(userId, tokenType);
        // Chỉ thu hồi mã cũ khi chắc chắn có mã mới. Nếu SMTP hỏng ở bước sau thì mã cũ vẫn còn
        // và Admin có thể bấm "Gửi lại" sau 60 giây; revoked trước khi sinh mã sẽ làm mất cả hai.
        if (tooSoon) return null;
        users.revokeOtps(userId, tokenType);
        // token_hash là duy nhất: cùng người ra lại mã cũ thì sinh mã khác.
        for (int i = 0; ; i++) {
            String code = String.format("%06d", random.nextInt(1_000_000));
            try {
                users.insertOtp(userId, hash(userId, code), tokenType);
                return code;
            } catch (DuplicateKeyException e) {
                if (i == 2) throw e;
            }
        }
    }

    /** Mã kích hoạt đăng ký, gửi bằng mẫu thư mặc định. */
    public boolean send(String email, String code) {
        return send(email, code, "Mã xác nhận FreshFruit",
                "Mã xác nhận của bạn là " + code + ". Mã có hiệu lực trong 5 phút.");
    }

    /**
     * Gửi mã sau khi transaction tạo mã đã commit. Trả false khi chưa cấu hình SMTP
     * hoặc máy chủ thư từ chối; controller phải hiện trạng thái này cho người dùng.
     */
    public boolean send(String email, String code, String subject, String text) {
        var sender = mail.getIfAvailable();
        if (sender == null) {
            log.warn("Chưa cấu hình spring.mail.*, không gửi được mã OTP");
            return false;
        }
        var message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject(subject);
        message.setText(text);
        try {
            sender.send(message);
            return true;
        } catch (MailException e) {
            log.warn("Gửi mã OTP thất bại: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Kiểm tra mã kích hoạt đăng ký: tiêu thụ mã rồi kích hoạt tài khoản trong cùng transaction.
     */
    @Transactional
    public boolean verify(String email, String code) {
        var userId = users.pendingId(email);
        if (userId.isEmpty()) return false;
        var otp = users.liveOtp(userId.get(), KICH_HOAT);
        if (otp.isEmpty() || !users.takeAttempt(otp.get().id())) return false;
        if (!hash(userId.get(), code).equals(otp.get().tokenHash()) || !users.consumeOtp(otp.get().id())) return false;
        users.activate(userId.get());
        return true;
    }

    /** Kiểm tra và tiêu thụ mã quên mật khẩu; không đổi trạng thái tài khoản. */
    @Transactional
    public boolean verifyReset(long userId, String code) {
        var otp = users.liveOtp(userId, DAT_LAI);
        if (otp.isEmpty() || !users.takeAttempt(otp.get().id())) return false;
        if (!hash(userId, code).equals(otp.get().tokenHash()) || !users.consumeOtp(otp.get().id())) return false;
        return true;
    }

    private String hash(long userId, String code) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal((userId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
