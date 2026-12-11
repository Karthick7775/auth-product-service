package com.example.authsystem.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.authsystem.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-with-at-least-32-bytes!!";

    private static JwtService serviceWith(String secret, long minutes) {
        return new JwtService(new AppProperties(new AppProperties.Jwt(secret, minutes, "test-issuer"), null, null));
    }

    @Test
    void generatedTokenCarriesAllRequiredClaims() {
        JwtService service = serviceWith(SECRET, 30);

        Claims claims = service.parse(service.generateToken("alice_user", "ADMINISTRATOR"));

        assertThat(claims.getSubject()).isEqualTo("alice_user");
        assertThat(claims.get("role", String.class)).isEqualTo("ADMINISTRATOR");
        assertThat(claims.getIssuer()).isEqualTo("test-issuer");
        assertThat(claims.getId()).isNotBlank();
        assertThat(claims.getIssuedAt()).isNotNull();
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService service = serviceWith(SECRET, -1);

        String token = service.generateToken("alice_user", "STANDARD_USER");

        assertThatThrownBy(() -> service.parse(token)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService service = serviceWith(SECRET, 30);
        String token = service.generateToken("alice_user", "STANDARD_USER");
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("aa") ? "bb" : "aa");

        assertThatThrownBy(() -> service.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithDifferentSecretIsRejected() {
        String token = serviceWith(SECRET, 30).generateToken("alice_user", "STANDARD_USER");
        JwtService other = serviceWith("another-secret-key-with-at-least-32-bytes!!", 30);

        assertThatThrownBy(() -> other.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretIsRejectedAtStartup() {
        assertThatThrownBy(() -> serviceWith("too-short", 30)).isInstanceOf(IllegalStateException.class);
    }
}
