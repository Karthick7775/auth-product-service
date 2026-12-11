package com.example.authsystem.config;

import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed binding for the {@code app.*} section of application.yml. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Geo geo, Otp otp) {

    public record Jwt(String secret, long expirationMinutes, String issuer) {
    }

    public record Geo(
            boolean enabled,
            Set<String> blockedCountries,
            boolean failOpen,
            boolean trustForwardHeaders,
            String lookupUrl,
            String selfLookupUrl,
            int timeoutMs) {
    }

    public record Otp(int ttlMinutes, int maxAttempts, boolean requiredForLogin) {
    }
}
