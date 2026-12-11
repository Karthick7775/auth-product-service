package com.example.authsystem.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** Uniform error body returned by every failing request. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors,
        String errorUrl) {

    public static ApiError of(HttpStatus status, String message, String path) {
        return new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message, path, null, null);
    }

    public ApiError withFieldErrors(Map<String, String> errors) {
        return new ApiError(timestamp, status, error, message, path, errors, errorUrl);
    }

    public ApiError withErrorUrl(String url) {
        return new ApiError(timestamp, status, error, message, path, fieldErrors, url);
    }
}
