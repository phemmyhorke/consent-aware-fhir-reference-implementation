package com.syntheticexchange.web.error;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class BadRequestApiException extends ApiException {
    public BadRequestApiException(String code, String message) {
        super(HttpStatus.BAD_REQUEST, code, message);
    }

    public BadRequestApiException(String code, String message, Map<String, Object> details) {
        super(HttpStatus.BAD_REQUEST, code, message, details);
    }
}
