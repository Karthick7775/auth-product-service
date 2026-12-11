package com.example.authsystem.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown for any failed login. The message is deliberately identical for "unknown user" and
 * "wrong password" so the API does not reveal which usernames exist.
 */
public class LoginFailedException extends ApiException {

    public static final String MESSAGE = "Login Failed";
    public static final String ERROR_URL = "/api/error";

    public LoginFailedException() {
        super(HttpStatus.UNAUTHORIZED, MESSAGE);
    }
}
