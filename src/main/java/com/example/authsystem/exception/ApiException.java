package com.example.authsystem.exception;

import org.springframework.http.HttpStatus;

/** Business-rule failure that maps directly to an HTTP status and a client-safe message. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
