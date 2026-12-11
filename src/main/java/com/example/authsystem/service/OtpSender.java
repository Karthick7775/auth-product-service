package com.example.authsystem.service;

/** Delivery channel for one-time passwords. Swap the implementation for email/SMS in production. */
public interface OtpSender {

    void send(String email, String username, String otp);
}
