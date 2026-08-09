package com.syntheticexchange.service;

public class EnvelopeVerificationException extends CryptoOperationException {
    public EnvelopeVerificationException(String message) {
        super(message);
    }

    public EnvelopeVerificationException(String message, Throwable cause) {
        super(message, cause);
    }
}
