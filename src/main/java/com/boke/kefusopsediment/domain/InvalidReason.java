package com.boke.kefusopsediment.domain;

public enum InvalidReason {
    NONE,
    MISSING_KEY,
    EMPTY_CONTENT,
    NOISE_ONLY,
    SENDER_INVALID,
    DUPLICATE,
    BASE36_INVALID,
    SESSION_NOT_FOUND
}
