package com.example.authsystem.web;

import com.example.authsystem.config.OpenApiConfig;
import com.example.authsystem.dto.LoginRequest;
import com.example.authsystem.dto.LoginResponse;
import com.example.authsystem.dto.MessageResponse;
import com.example.authsystem.dto.ResendOtpRequest;
import com.example.authsystem.dto.SignupRequest;
import com.example.authsystem.dto.SignupResponse;
import com.example.authsystem.dto.VerifyOtpRequest;
import com.example.authsystem.security.JwtAuthenticationFilter;
import com.example.authsystem.service.AuthService;
import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Sign-up, OTP verification, login and logout")
public class AuthController {

    private final AuthService authService;
    private final ClientIpResolver clientIpResolver;

    public AuthController(AuthService authService, ClientIpResolver clientIpResolver) {
        this.authService = authService;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/signup")
    @Operation(summary = "Register a user",
            description = "Validates the payload, rejects sign-ups from blocked countries (resolved from the "
                    + "caller's IP), stores the BCrypt-hashed password and issues an OTP.")
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest request,
                                                 HttpServletRequest http) {
        SignupResponse response = authService.signup(request, clientIpResolver.resolve(http));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify-otp")
    @Operation(summary = "Verify the OTP issued at sign-up")
    public MessageResponse verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return authService.verifyOtp(request);
    }

    @PostMapping("/resend-otp")
    @Operation(summary = "Request a new OTP for an unverified account")
    public MessageResponse resendOtp(@Valid @RequestBody ResendOtpRequest request) {
        return authService.resendOtp(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Log in and receive a JWT",
            description = "Success returns a Bearer token. Failure returns 401 \"Login Failed\" "
                    + "(also served by GET /api/error).")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
    @Operation(summary = "Log out",
            description = "Revokes the presented JWT. It cannot be used on any endpoint afterwards.")
    public MessageResponse logout(Authentication authentication, HttpServletRequest http) {
        Claims claims = (Claims) http.getAttribute(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE);
        return authService.logout(authentication.getName(), claims);
    }
}
