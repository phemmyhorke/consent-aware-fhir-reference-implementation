package com.syntheticexchange.web.error;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class UnprocessableEntityApiException extends ApiException {
    public UnprocessableEntityApiException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }

    public UnprocessableEntityApiException(String code, String message, Map<String, Object> details) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, code, message, details);
    }
}
