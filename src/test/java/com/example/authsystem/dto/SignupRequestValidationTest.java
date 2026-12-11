package com.example.authsystem.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SignupRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static Set<String> invalidFields(SignupRequest request) {
        return validator.validate(request).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    private static SignupRequest valid() {
        return new SignupRequest("john_smith", "john_smith@example.com", "Passw0rd!", "Standard User");
    }

    @Test
    void validRequestPasses() {
        assertThat(invalidFields(valid())).isEmpty();
    }

    @Test
    void usernameLengthBoundaries() {
        assertThat(invalidFields(new SignupRequest("1234567", "a_b@example.com", "Passw0rd!", "Administrator")))
                .containsExactly("username");
        assertThat(invalidFields(new SignupRequest("12345678", "a_b@example.com", "Passw0rd!", "Administrator")))
                .isEmpty();
        assertThat(invalidFields(new SignupRequest("x".repeat(50), "a_b@example.com", "Passw0rd!", "Administrator")))
                .isEmpty();
        assertThat(invalidFields(new SignupRequest("x".repeat(51), "a_b@example.com", "Passw0rd!", "Administrator")))
                .containsExactly("username");
    }

    @ParameterizedTest
    @ValueSource(strings = {"nounderscore@example.com", "no_at_sign.example.com", "plain", "@_"})
    void emailMustContainAtAndUnderscore(String email) {
        assertThat(invalidFields(new SignupRequest("john_smith", email, "Passw0rd!", "Standard User")))
                .contains("email");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Short1!",          // 7 chars
            "WayTooLongPass1!", // 16 chars
            "alllowercase1!",   // too long and no capital
            "NoDigits!!",       // no number
            "NoSpecial123",     // no special character
            "NOLOWER123!",      // no lowercase
            "nocapital1!"       // no uppercase
    })
    void weakPasswordsAreRejected(String password) {
        assertThat(invalidFields(new SignupRequest("john_smith", "john_smith@example.com", password, "Standard User")))
                .containsExactly("password");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Passw0rd!", "Abcdef1@", "Zz9#Zz9#Zz9#"})
    void strongPasswordsAreAccepted(String password) {
        assertThat(invalidFields(new SignupRequest("john_smith", "john_smith@example.com", password, "Standard User")))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"standard user", "Admin", "Superuser", ""})
    void onlyKnownUserTypesAreAccepted(String userType) {
        assertThat(invalidFields(new SignupRequest("john_smith", "john_smith@example.com", "Passw0rd!", userType)))
                .contains("userType");
    }
}
