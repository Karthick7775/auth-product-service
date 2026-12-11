package com.example.authsystem.dto;

public record SignupResponse(
        String message,
        String username,
        String email,
        String userType,
        boolean otpRequired) {
}
