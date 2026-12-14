package com.group6.freshfruit.config;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ của API: service ném ra, ApiExceptionHandler đổi thành JSON {errorCode, message, field}. */
public class ApiException extends RuntimeException {

    final HttpStatus status;
    final String field;

    private ApiException(HttpStatus status, String field, String message) {
        super(message);
        this.status = status;
        this.field = field;
    }

    public static ApiException invalid(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, field, message);
    }

    public static ApiException conflict(String field, String message) {
        return new ApiException(HttpStatus.CONFLICT, field, message);
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, null, message);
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
