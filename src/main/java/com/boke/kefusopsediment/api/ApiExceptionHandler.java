package com.boke.kefusopsediment.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.time.LocalDateTime;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> badRequest(Exception exception) {
        return Map.of("timestamp", LocalDateTime.now(), "status", 400, "error", "Bad Request",
                "message", exception.getMessage() == null ? "invalid request" : exception.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public Map<String, Object> serviceUnavailable(IllegalStateException exception) {
        return Map.of("timestamp", LocalDateTime.now(), "status", 503, "error", "Service Unavailable",
                "message", exception.getMessage() == null ? "AI service unavailable" : exception.getMessage());
    }
}
