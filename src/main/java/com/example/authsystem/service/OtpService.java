package com.example.authsystem.service;

import com.example.authsystem.config.AppProperties;
import com.example.authsystem.exception.ApiException;
import com.example.authsystem.model.UserAccount;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Issues and verifies 6-digit one-time passwords (stored hashed, expiring, attempt-limited). */
@Service
public class OtpService {

    private static final String INVALID = "Invalid username or OTP";

    private final SecureRandom random = new SecureRandom();
    private final PasswordEncoder encoder;
    private final OtpSender sender;
    private final AppProperties.Otp config;

    public OtpService(PasswordEncoder encoder, OtpSender sender, AppProperties props) {
        this.encoder = encoder;
        this.sender = sender;
        this.config = props.otp();
    }

    /** Generates a fresh OTP, replaces any previous one, and hands it to the sender. */
    public void issue(UserAccount user) {
        String otp = String.format("%06d", random.nextInt(1_000_000));
        synchronized (user) {
            user.setOtp(encoder.encode(otp), Instant.now().plus(Duration.ofMinutes(config.ttlMinutes())));
        }
        sender.send(user.getEmail(), user.getUsername(), otp);
    }

    /** Verifies the code and marks the account verified; throws {@link ApiException} otherwise. */
    public void verify(UserAccount user, String code) {
        synchronized (user) {
            if (user.isVerified()) {
                throw new ApiException(HttpStatus.CONFLICT, "Account is already verified");
            }
            if (user.getOtpHash() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "No OTP pending. Please request a new one.");
            }
            if (Instant.now().isAfter(user.getOtpExpiresAt())) {
                user.clearOtp();
                throw new ApiException(HttpStatus.BAD_REQUEST, "OTP has expired. Please request a new one.");
            }
            if (user.getOtpFailedAttempts() >= config.maxAttempts()) {
                user.clearOtp();
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many incorrect attempts. Please request a new OTP.");
            }
            if (!encoder.matches(code, user.getOtpHash())) {
                user.incrementOtpFailedAttempts();
                throw new ApiException(HttpStatus.BAD_REQUEST, INVALID);
            }
            user.markVerified();
        }
    }

    public static String invalidMessage() {
        return INVALID;
    }
}
