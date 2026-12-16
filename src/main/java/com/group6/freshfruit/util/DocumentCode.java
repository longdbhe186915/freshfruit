package com.group6.freshfruit.util;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** Sinh mã phiếu và mã lô: tiền tố, ngày theo giờ Việt Nam, 6 ký tự ngẫu nhiên. Trùng thì DB (UNIQUE) từ chối. */
public final class DocumentCode {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private DocumentCode() {}

    public static LocalDate homNay() {
        return LocalDate.now(VN);
    }

    public static String tao(String prefix) {
        return prefix + "-" + homNay().format(DateTimeFormatter.ofPattern("yyMMdd")) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
