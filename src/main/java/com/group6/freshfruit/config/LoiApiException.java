package com.group6.freshfruit.config;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ của API: service ném ra, XuLyLoiApi đổi thành JSON {errorCode, message, field}. */
public class LoiApiException extends RuntimeException {

    final HttpStatus status;
    final String field;
    /** Mã lỗi nghiệp vụ trong JSON (vd `STORE_CLOSED`); null thì dùng tên HTTP status. */
    final String code;

    private LoiApiException(HttpStatus status, String field, String message) {
        this(status, field, message, null);
    }

    private LoiApiException(HttpStatus status, String field, String message, String code) {
        super(message);
        this.status = status;
        this.field = field;
        this.code = code;
    }

    public static LoiApiException invalid(String field, String message) {
        return new LoiApiException(HttpStatus.BAD_REQUEST, field, message);
    }

    public static LoiApiException conflict(String field, String message) {
        return new LoiApiException(HttpStatus.CONFLICT, field, message);
    }

    /** 409 có mã nghiệp vụ riêng để giao diện phân biệt, vd `STORE_CLOSED`. */
    public static LoiApiException conflictCode(String code, String message) {
        return new LoiApiException(HttpStatus.CONFLICT, null, message, code);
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

    /** Mã lỗi nghiệp vụ, cho test; null nếu chỉ có HTTP status. */
    public String code() {
        return code;
    }
}
