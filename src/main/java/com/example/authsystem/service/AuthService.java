package com.example.authsystem.service;

import com.example.authsystem.config.AppProperties;
import com.example.authsystem.dto.LoginRequest;
import com.example.authsystem.dto.LoginResponse;
import com.example.authsystem.dto.MessageResponse;
import com.example.authsystem.dto.ResendOtpRequest;
import com.example.authsystem.dto.SignupRequest;
import com.example.authsystem.dto.SignupResponse;
import com.example.authsystem.dto.VerifyOtpRequest;
import com.example.authsystem.exception.ApiException;
import com.example.authsystem.exception.LoginFailedException;
import com.example.authsystem.geo.GeoRestrictionService;
import com.example.authsystem.model.UserAccount;
import com.example.authsystem.model.UserType;
import com.example.authsystem.security.JwtService;
import com.example.authsystem.security.TokenBlacklist;
import com.example.authsystem.store.InMemoryUserStore;
import io.jsonwebtoken.Claims;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final InMemoryUserStore users;
    private final PasswordEncoder encoder;
    private final OtpService otpService;
    private final JwtService jwtService;
    private final TokenBlacklist blacklist;
    private final GeoRestrictionService geoRestriction;
    private final boolean otpRequired;

    /** Hash compared against when the username is unknown, so response time doesn't leak existence. */
    private final String dummyHash;

    public AuthService(InMemoryUserStore users, PasswordEncoder encoder, OtpService otpService,
                       JwtService jwtService, TokenBlacklist blacklist,
                       GeoRestrictionService geoRestriction, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.otpService = otpService;
        this.jwtService = jwtService;
        this.blacklist = blacklist;
        this.geoRestriction = geoRestriction;
        this.otpRequired = props.otp().requiredForLogin();
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public SignupResponse signup(SignupRequest request, String clientIp) {
        // 1. Country restriction is checked first, before any account state is created.
        geoRestriction.assertSignupAllowed(clientIp);

        UserType type = UserType.fromLabel(request.userType());
        UserAccount account = new UserAccount(
                request.username(), request.email(), encoder.encode(request.password()), type);
        users.register(account);

        String message;
        if (otpRequired) {
            otpService.issue(account);
            message = "Registration successful. Enter the OTP sent to your email to activate your account.";
        } else {
            account.markVerified();
            message = "Registration successful. You can now log in.";
        }
        return new SignupResponse(message, account.getUsername(), account.getEmail(), type.getLabel(), otpRequired);
    }

    public MessageResponse verifyOtp(VerifyOtpRequest request) {
        UserAccount account = users.findByUsername(request.username())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, OtpService.invalidMessage()));
        otpService.verify(account, request.otp());
        return new MessageResponse("Account verified. You can now log in.");
    }

    public MessageResponse resendOtp(ResendOtpRequest request) {
        users.findByUsername(request.username())
                .filter(u -> !u.isVerified())
                .ifPresent(otpService::issue);
        // Same answer whether or not the account exists, to avoid username enumeration.
        return new MessageResponse("If the account exists and is not yet verified, a new OTP has been sent.");
    }

    public LoginResponse login(LoginRequest request) {
        Optional<UserAccount> found = users.findByUsername(request.username());
        String hash = found.map(UserAccount::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = encoder.matches(request.password(), hash);

        if (found.isEmpty() || !passwordMatches) {
            throw new LoginFailedException();
        }
        UserAccount account = found.get();
        if (!account.isVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Account is not verified. Please verify the OTP sent during sign-up.");
        }

        String token = jwtService.generateToken(account.getUsername(), account.getUserType().name());
        return new LoginResponse("Login successful", token, "Bearer",
                jwtService.getExpirationSeconds(), account.getUsername(), account.getUserType().getLabel());
    }

    /** Revokes the presented token until its natural expiry so it can no longer be used. */
    public MessageResponse logout(String username, Claims claims) {
        blacklist.revoke(claims.getId(), claims.getExpiration().toInstant());
        return new MessageResponse(username + " Logged Out");
    }
}
