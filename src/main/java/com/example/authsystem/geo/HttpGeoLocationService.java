package com.example.authsystem.geo;

import com.example.authsystem.config.AppProperties;
import com.example.authsystem.exception.GeoLookupException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Looks the country up through an HTTP geolocation provider (default: ipapi.co, plain-text
 * "country" endpoint). For loopback / private addresses (local development) the provider cannot
 * locate the IP, so the "self" endpoint is used, which geolocates this machine's public IP.
 */
@Service
public class HttpGeoLocationService implements GeoLocationService {

    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9a-fA-F:.]+$");
    private static final Pattern COUNTRY_CODE = Pattern.compile("^[A-Z]{2}$");

    private final RestClient client;
    private final AppProperties.Geo config;

    public HttpGeoLocationService(AppProperties props) {
        this.config = props.geo();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(config.timeoutMs());
        factory.setReadTimeout(config.timeoutMs());
        this.client = RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("User-Agent", "auth-product-service/1.0")
                .build();
    }

    @Override
    public String resolveCountryCode(String ipAddress) {
        if (ipAddress == null || !IP_LITERAL.matcher(ipAddress).matches()) {
            throw new GeoLookupException("Client IP address is missing or malformed");
        }
        try {
            String body = isPubliclyRoutable(ipAddress)
                    ? client.get().uri(config.lookupUrl(), ipAddress).retrieve().body(String.class)
                    : client.get().uri(config.selfLookupUrl()).retrieve().body(String.class);

            String code = body == null ? "" : body.trim().toUpperCase(Locale.ROOT);
            if (!COUNTRY_CODE.matcher(code).matches()) {
                throw new GeoLookupException("Unexpected response from geolocation provider");
            }
            return code;
        } catch (RestClientException e) {
            throw new GeoLookupException("Geolocation provider request failed", e);
        }
    }

    private static boolean isPubliclyRoutable(String ip) {
        try {
            // Safe from DNS lookups: the value was already validated as an IP literal above.
            InetAddress address = InetAddress.getByName(ip);
            byte[] raw = address.getAddress();
            boolean ipv6UniqueLocal = raw.length == 16 && (raw[0] & 0xfe) == 0xfc;
            return !(address.isAnyLocalAddress() || address.isLoopbackAddress()
                    || address.isSiteLocalAddress() || address.isLinkLocalAddress() || ipv6UniqueLocal);
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
