package com.example.authsystem.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * DEVELOPMENT-ONLY sender: there is no mail/SMS provider in this project, so the OTP is written
 * to the application log. Replace with a real {@link OtpSender} before any real deployment.
 */
@Component
public class LoggingOtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingOtpSender.class);

    @Override
    public void send(String email, String username, String otp) {
        log.info("[DEV ONLY] OTP for user '{}' ({}): {}", clean(username), clean(email), otp);
    }

    /** Prevents log forging via CR/LF in user-controlled values. */
    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n]", "_");
    }
}
