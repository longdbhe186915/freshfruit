package com.group6.freshfruit.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Chuẩn hóa tiếng Việt không dấu để tìm kiếm không phân biệt dấu và chữ hoa/thường. */
public final class TextSearch {

    private static final Pattern DAU = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");

    private TextSearch() {}

    public static String boDau(String text) {
        if (text == null) return "";
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFD);
        return DAU.matcher(normalized).replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
    }

    public static boolean khop(String text, String tuKhoa) {
        if (tuKhoa == null || tuKhoa.isBlank()) return true;
        return boDau(text).contains(boDau(tuKhoa).trim());
    }

    public static boolean khopMotTrong(String tuKhoa, String... fields) {
        if (tuKhoa == null || tuKhoa.isBlank()) return true;
        String key = boDau(tuKhoa).trim();
        for (String field : fields) {
            if (boDau(field).contains(key)) return true;
        }
        return false;
    }
}
