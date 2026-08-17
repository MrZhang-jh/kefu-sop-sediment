package com.boke.kefusopsediment.integration.udesk;

public class UdeskRateLimitException extends RuntimeException {
    public UdeskRateLimitException(String message) {
        super(message);
    }
}
