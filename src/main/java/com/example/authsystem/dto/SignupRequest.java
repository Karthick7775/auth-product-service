package com.example.authsystem.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(

        @NotBlank(message = "Username is required")
        @Size(min = 8, max = 50, message = "Username must be 8 to 50 characters")
        String username,

        @NotBlank(message = "Email is required")
        @Size(max = 254, message = "Email must be at most 254 characters")
        @Email(message = "Email must be a valid email address")
        @Pattern(regexp = "^(?=.*@)(?=.*_).*$", message = "Email must contain '@' and '_'")
        String email,

        @NotBlank(message = "Password is required")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s]).{8,12}$",
                message = "Password must be 8 to 12 characters with at least 1 uppercase letter, "
                        + "1 lowercase letter, 1 number and 1 special character")
        String password,

        @NotBlank(message = "User type is required")
        @Pattern(regexp = "^(Standard User|Administrator)$",
                message = "User type must be 'Standard User' or 'Administrator'")
        String userType) {

    /** Never print the password, even by accident. */
    @Override
    public String toString() {
        return "SignupRequest[username=" + username + ", email=" + email + ", userType=" + userType + "]";
    }
}
