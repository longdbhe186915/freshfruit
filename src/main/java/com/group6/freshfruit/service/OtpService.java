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

/** Mã OTP kích hoạt tài khoản: sinh, lưu bản băm vào auth_tokens, gửi email, kiểm tra. Không ghi mã vào log. */
@Service
public class OtpService {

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

    /** Thu hồi mã cũ rồi tạo mã mới. Trả null nếu chưa đủ 60 giây từ lần tạo trước. */
    @Transactional
    public String newCode(long userId) {
        boolean tooSoon = users.otpSentWithin60s(userId);
        users.revokeOtps(userId);
        if (tooSoon) return null;
        // token_hash là duy nhất: cùng người ra lại mã cũ thì sinh mã khác.
        for (int i = 0; ; i++) {
            String code = String.format("%06d", random.nextInt(1_000_000));
            try {
                users.insertOtp(userId, hash(userId, code));
                return code;
            } catch (DuplicateKeyException e) {
                if (i == 2) throw e;
            }
        }
    }

    /** Gọi sau khi transaction tạo mã đã commit. */
    public boolean send(String email, String code) {
        var sender = mail.getIfAvailable();
        if (sender == null) {
            log.warn("Chưa cấu hình spring.mail.*, không gửi được mã OTP");
            return false;
        }
        var message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("Mã xác nhận FreshFruit");
        message.setText("Mã xác nhận của bạn là " + code + ". Mã có hiệu lực trong 5 phút.");
        try {
            sender.send(message);
            return true;
        } catch (MailException e) {
            log.warn("Gửi mã OTP thất bại: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    /** Đúng mã còn hạn thì tiêu thụ mã và kích hoạt tài khoản. */
    @Transactional
    public boolean verify(String email, String code) {
        var userId = users.pendingId(email);
        if (userId.isEmpty()) return false;
        var otp = users.liveOtp(userId.get());
        if (otp.isEmpty() || !users.takeAttempt(otp.get().id())) return false;
        if (!hash(userId.get(), code).equals(otp.get().tokenHash()) || !users.consumeOtp(otp.get().id())) return false;
        users.activate(userId.get());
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
