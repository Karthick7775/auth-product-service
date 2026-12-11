package com.example.authsystem.geo;

import com.example.authsystem.exception.GeoLookupException;

/** Resolves the ISO 3166-1 alpha-2 country code for an IP address. */
public interface GeoLocationService {

    /**
     * @param ipAddress the caller's IP (may be loopback/private in local development)
     * @return upper-case two-letter country code, e.g. "IN"
     * @throws GeoLookupException if the country cannot be determined
     */
    String resolveCountryCode(String ipAddress);
}
