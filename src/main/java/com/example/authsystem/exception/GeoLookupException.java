package com.example.authsystem.exception;

/** The geolocation provider could not (or would not) tell us the caller's country. */
public class GeoLookupException extends RuntimeException {

    public GeoLookupException(String message) {
        super(message);
    }

    public GeoLookupException(String message, Throwable cause) {
        super(message, cause);
    }
}
