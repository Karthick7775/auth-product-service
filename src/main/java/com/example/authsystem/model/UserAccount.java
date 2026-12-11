package com.example.authsystem.model;

import java.time.Instant;

/**
 * A registered user held purely in memory. OTP state is mutated only while holding this
 * object's monitor (see OtpService), so the OTP fields need no further synchronization.
 */
public class UserAccount {

    private final String username;
    private final String email;
    private final String passwordHash;
    private final UserType userType;

    private volatile boolean verified;

    private String otpHash;
    private Instant otpExpiresAt;
    private int otpFailedAttempts;

    public UserAccount(String username, String email, String passwordHash, UserType userType) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.userType = userType;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserType getUserType() {
        return userType;
    }

    public boolean isVerified() {
        return verified;
    }

    public void markVerified() {
        this.verified = true;
        clearOtp();
    }

    public String getOtpHash() {
        return otpHash;
    }

    public Instant getOtpExpiresAt() {
        return otpExpiresAt;
    }

    public int getOtpFailedAttempts() {
        return otpFailedAttempts;
    }

    public void setOtp(String hash, Instant expiresAt) {
        this.otpHash = hash;
        this.otpExpiresAt = expiresAt;
        this.otpFailedAttempts = 0;
    }

    public void incrementOtpFailedAttempts() {
        this.otpFailedAttempts++;
    }

    public void clearOtp() {
        this.otpHash = null;
        this.otpExpiresAt = null;
        this.otpFailedAttempts = 0;
    }
}
