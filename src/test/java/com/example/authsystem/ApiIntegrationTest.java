package com.example.authsystem;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.authsystem.exception.GeoLookupException;
import com.example.authsystem.geo.GeoLocationService;
import com.example.authsystem.service.OtpSender;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * End-to-end tests of the REST API through the full Spring Security filter chain.
 * Users are in memory; products use an in-memory H2 database (PostgreSQL mode) via the "test" profile.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

    private static final String PASSWORD = "Passw0rd!";
    private static final String STANDARD = "Standard User";
    private static final String ADMIN = "Administrator";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GeoLocationService geoLocationService;

    @MockitoBean
    private OtpSender otpSender;

    @BeforeEach
    void allowedCountryByDefault() {
        when(geoLocationService.resolveCountryCode(anyString())).thenReturn("IN");
    }

    // ------------------------------------------------------------------ sign-up

    @Test
    void signupRejectsInvalidPayloadWithFieldErrors() throws Exception {
        Map<String, String> body = Map.of(
                "username", "short",
                "email", "nounderscore@example.com",
                "password", "weak",
                "userType", "Guest");

        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.userType").exists());
    }

    @Test
    void signupFromBlockedCountryIsForbidden() throws Exception {
        when(geoLocationService.resolveCountryCode(anyString())).thenReturn("IR");

        signup(uniqueUsername(), STANDARD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Sign-up is not permitted from your country (IR)"));
    }

    @Test
    void signupFailsClosedWhenGeolocationIsUnavailable() throws Exception {
        when(geoLocationService.resolveCountryCode(anyString())).thenThrow(new GeoLookupException("down"));

        signup(uniqueUsername(), STANDARD).andExpect(status().isServiceUnavailable());
    }

    @Test
    void duplicateUsernameIsRejected() throws Exception {
        String username = uniqueUsername();
        signup(username, STANDARD).andExpect(status().isCreated());

        signup(username, STANDARD).andExpect(status().isConflict());
    }

    @Test
    void passwordIsNeverReturned() throws Exception {
        signup(uniqueUsername(), STANDARD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.otpRequired").value(true));
    }

    // ------------------------------------------------------------------ OTP + login

    @Test
    void loginBeforeOtpVerificationIsForbidden() throws Exception {
        String username = uniqueUsername();
        signup(username, STANDARD).andExpect(status().isCreated());

        login(username, PASSWORD).andExpect(status().isForbidden());
    }

    @Test
    void wrongOtpIsRejectedAndCorrectOtpActivatesAccount() throws Exception {
        String username = uniqueUsername();
        signup(username, STANDARD).andExpect(status().isCreated());
        String otp = capturedOtp(username);
        String wrong = otp.equals("000000") ? "111111" : "000000";

        verifyOtp(username, wrong).andExpect(status().isBadRequest());
        verifyOtp(username, otp).andExpect(status().isOk());
        login(username, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void invalidLoginReturnsLoginFailed() throws Exception {
        String username = uniqueUsername();
        registerVerified(username, STANDARD);

        login(username, "Wrong1234!")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Login Failed"))
                .andExpect(jsonPath("$.errorUrl").value("/api/error"));

        login("does_not_exist", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Login Failed"));
    }

    @Test
    void errorEndpointServesLoginFailedMessage() throws Exception {
        mvc.perform(get("/api/error"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Login Failed"));
    }

    // ------------------------------------------------------------------ dashboard / logout

    @Test
    void dashboardGreetsUserThenLogoutRevokesAccess() throws Exception {
        String username = uniqueUsername();
        String token = registerAndLogin(username, STANDARD);

        mvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Welcome " + username));

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(username + " Logged Out"));

        mvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointsRejectMissingAndGarbageTokens() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dashboard").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ role management

    @Test
    void settingsIsAdministratorOnly() throws Exception {
        String standardToken = registerAndLogin(uniqueUsername(), STANDARD);
        String adminName = uniqueUsername();
        String adminToken = registerAndLogin(adminName, ADMIN);

        mvc.perform(get("/api/settings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/settings").header("Authorization", "Bearer " + standardToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/settings").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ products

    @Test
    void productsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void productCrudLifecycle() throws Exception {
        String token = registerAndLogin(uniqueUsername(), STANDARD);
        String category = "cat-" + UUID.randomUUID();

        String createdJson = mvc.perform(post("/api/products").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Widget", 10.5, 5, category)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("Widget"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(createdJson).get("id").asLong();

        mvc.perform(get("/api/products/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value(category));

        mvc.perform(put("/api/products/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Widget Pro", 12.0, 7, category)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Widget Pro"))
                .andExpect(jsonPath("$.quantity").value(7));

        mvc.perform(delete("/api/products/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/products/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void productValidationRejectsBadInput() throws Exception {
        String token = registerAndLogin(uniqueUsername(), STANDARD);

        mvc.perform(post("/api/products").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("", -1.0, -3, "c")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.price").exists())
                .andExpect(jsonPath("$.fieldErrors.quantity").exists());

        mvc.perform(post("/api/products").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void productListSupportsPaginationSortingAndFiltering() throws Exception {
        String token = registerAndLogin(uniqueUsername(), STANDARD);
        String category = "cat-" + UUID.randomUUID();
        for (Object[] row : List.of(new Object[]{"Cheap", 10.5}, new Object[]{"Medium", 20.0},
                new Object[]{"Pricey", 30.0})) {
            mvc.perform(post("/api/products").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(productJson((String) row[0], (Double) row[1], 1, category)))
                    .andExpect(status().isCreated());
        }

        // pagination + ascending price sort, filtered to this test's category
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token)
                        .param("category", category).param("sortBy", "price").param("direction", "asc")
                        .param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].name").value("Cheap"));

        // descending sort
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token)
                        .param("category", category).param("sortBy", "price").param("direction", "desc"))
                .andExpect(jsonPath("$.content[0].name").value("Pricey"));

        // price range + name filter
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token)
                        .param("category", category).param("minPrice", "15").param("maxPrice", "25"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Medium"));
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token)
                        .param("category", category).param("name", "pric"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void productListRejectsUnsafeSortAndPaging() throws Exception {
        String token = registerAndLogin(uniqueUsername(), STANDARD);

        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token)
                        .param("sortBy", "password; DROP TABLE products"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token).param("size", "1000"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/not-a-number").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ helpers

    private static String uniqueUsername() {
        return "tester_" + UUID.randomUUID().toString().substring(0, 8);
    }

    private ResultActions signup(String username, String userType) throws Exception {
        Map<String, String> body = Map.of(
                "username", username,
                "email", username + "@example.com",
                "password", PASSWORD,
                "userType", userType);
        return mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions verifyOtp(String username, String otp) throws Exception {
        return mvc.perform(post("/api/auth/verify-otp").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", username, "otp", otp))));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))));
    }

    /** The most recent OTP "sent" to this user (captured from the mocked sender). */
    private String capturedOtp(String username) {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(otpSender, atLeastOnce()).send(anyString(), eq(username), captor.capture());
        List<String> all = captor.getAllValues();
        return all.get(all.size() - 1);
    }

    private void registerVerified(String username, String userType) throws Exception {
        signup(username, userType).andExpect(status().isCreated());
        verifyOtp(username, capturedOtp(username)).andExpect(status().isOk());
    }

    private String registerAndLogin(String username, String userType) throws Exception {
        registerVerified(username, userType);
        String json = login(username, PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("token").asText();
    }

    private String productJson(String name, double price, int quantity, String category) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "name", name,
                "description", "A test product",
                "price", price,
                "quantity", quantity,
                "category", category));
    }
}
