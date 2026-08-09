package com.syntheticexchange.web.error;

import org.springframework.http.HttpStatus;

public class UnauthorizedApiException extends ApiException {
    public UnauthorizedApiException(String code, String message) {
        super(HttpStatus.UNAUTHORIZED, code, message);
    }
}
