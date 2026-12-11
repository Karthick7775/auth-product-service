package com.example.authsystem.geo;

import com.example.authsystem.config.AppProperties;
import com.example.authsystem.exception.ApiException;
import com.example.authsystem.exception.GeoLookupException;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Rejects sign-ups that originate from a blocked country. */
@Service
public class GeoRestrictionService {

    private static final Logger log = LoggerFactory.getLogger(GeoRestrictionService.class);

    private final GeoLocationService geoLocationService;
    private final AppProperties.Geo config;
    private final Set<String> blocked;

    public GeoRestrictionService(GeoLocationService geoLocationService, AppProperties props) {
        this.geoLocationService = geoLocationService;
        this.config = props.geo();
        Set<String> configured = config.blockedCountries() == null ? Set.of() : config.blockedCountries();
        this.blocked = configured.stream()
                .map(c -> c.trim().toUpperCase(Locale.ROOT))
                .filter(c -> !c.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    public void assertSignupAllowed(String clientIp) {
        if (!config.enabled()) {
            return;
        }
        String country;
        try {
            country = geoLocationService.resolveCountryCode(clientIp);
        } catch (GeoLookupException e) {
            log.warn("Country lookup failed: {}", e.getMessage());
            if (config.failOpen()) {
                return;
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to verify your location right now. Please try again later.");
        }
        if (blocked.contains(country)) {
            log.info("Sign-up rejected for blocked country {}", country);
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Sign-up is not permitted from your country (" + country + ")");
        }
    }
}
