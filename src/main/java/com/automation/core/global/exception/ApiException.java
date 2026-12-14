package com.automation.core.global.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** An expected failure that should reach the client with a specific HTTP status. */
@Getter
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
