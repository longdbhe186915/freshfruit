package com.group6.freshfruit.config;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Mọi lỗi của @RestController trả JSON {errorCode, message, requestId, field}, không lộ stack trace (ARCH-03). */
@RestControllerAdvice(annotations = RestController.class)
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> business(ApiException e) {
        var response = body(e.status, e.field, e.getMessage());
        if (e.code != null) response.getBody().put("errorCode", e.code);
        return response;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException e) {
        var error = e.getBindingResult().getFieldError();
        if (error == null) {
            return body(HttpStatus.BAD_REQUEST, null, "Dữ liệu không hợp lệ.");
        }
        String message = error.getDefaultMessage();
        if (message == null || message.isBlank()) {
            message = "Dữ liệu không hợp lệ.";
        }
        return body(HttpStatus.BAD_REQUEST, error.getField(), message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> unreadable() {
        return body(HttpStatus.BAD_REQUEST, null, "Dữ liệu gửi lên sai định dạng.");
    }

    /** Ràng buộc UNIQUE, khóa ngoại, trigger của DB từ chối thao tác. Chi tiết chỉ ghi log. */
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Map<String, Object>> database(DataAccessException e) {
        log.warn("DB từ chối thao tác", e);
        return body(HttpStatus.CONFLICT, null, "Dữ liệu không được chấp nhận (trùng, thiếu hoặc sai trạng thái).");
    }

    private static ResponseEntity<Map<String, Object>> body(HttpStatus status, String field, String message) {
        var body = new LinkedHashMap<String, Object>();
        body.put("errorCode", status.name());
        body.put("message", message);
        body.put("requestId", UUID.randomUUID().toString());
        if (field != null) body.put("field", field);
        return ResponseEntity.status(status).body(body);
    }
}
