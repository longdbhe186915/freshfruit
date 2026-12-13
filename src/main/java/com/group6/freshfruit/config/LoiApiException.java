package com.group6.freshfruit.config;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ của API: service ném ra, XuLyLoiApi đổi thành JSON {errorCode, message, field}. */
public class LoiApiException extends RuntimeException {

    final HttpStatus status;
    final String field;

    private LoiApiException(HttpStatus status, String field, String message) {
        super(message);
        this.status = status;
        this.field = field;
    }

    public static LoiApiException invalid(String field, String message) {
        return new LoiApiException(HttpStatus.BAD_REQUEST, field, message);
    }

    public static LoiApiException conflict(String field, String message) {
        return new LoiApiException(HttpStatus.CONFLICT, field, message);
    }

    public static LoiApiException notFound(String message) {
        return new LoiApiException(HttpStatus.NOT_FOUND, null, message);
    }

    /** Mã HTTP của lỗi, cho test và cho lớp khác đọc mà không mở field. */
    public HttpStatus status() {
        return status;
    }

    /** Tên trường gây lỗi (camelCase như body JSON), cho test; null nếu lỗi không gắn trường. */
    public String field() {
        return field;
    }
}
