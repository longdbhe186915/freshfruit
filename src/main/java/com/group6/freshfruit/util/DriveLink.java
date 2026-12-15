package com.group6.freshfruit.util;

import com.group6.freshfruit.config.ApiException;

/** Link Drive của hợp đồng, chứng từ: một link https, khớp CHECK `like 'https://%'` của DB. */
public final class DriveLink {

    private DriveLink() {}

    /** Chuỗi rỗng hoặc null trả null (xóa link). Sai định dạng ném 400 tại field. */
    public static String clean(String field, String raw, String label) {
        if (raw == null) return null;
        String url = raw.trim();
        if (url.isEmpty()) return null;
        boolean bad = !url.startsWith("https://") || url.length() < 12
                || url.chars().anyMatch(c -> Character.isWhitespace(c) || c == '<' || c == '>' || c == '"');
        if (bad) throw ApiException.invalid(field, label + " phải bắt đầu bằng https:// và không có khoảng trắng.");
        if (url.length() > 500) throw ApiException.invalid(field, label + " dài quá 500 ký tự, hãy rút gọn link.");
        return url;
    }
}
