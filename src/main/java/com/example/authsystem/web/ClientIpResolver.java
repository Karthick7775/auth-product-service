package com.example.authsystem.web;

import com.example.authsystem.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Determines the caller's IP. X-Forwarded-For is client-controllable, so it is honoured only when
 * explicitly enabled (app.geo.trust-forward-headers) for deployments behind a trusted proxy.
 */
@Component
public class ClientIpResolver {

    private final boolean trustForwardHeaders;

    public ClientIpResolver(AppProperties props) {
        this.trustForwardHeaders = props.geo().trustForwardHeaders();
    }

    public String resolve(HttpServletRequest request) {
        if (trustForwardHeaders) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }
}
