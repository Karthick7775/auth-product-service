package com.example.authsystem.web;

import com.example.authsystem.config.OpenApiConfig;
import com.example.authsystem.dto.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Dashboard & Settings")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
public class DashboardController {

    @GetMapping("/api/dashboard")
    @Operation(summary = "Dashboard", description = "Any authenticated user. Returns \"Welcome <Username>\".")
    public MessageResponse dashboard(Authentication authentication) {
        return new MessageResponse("Welcome " + authentication.getName());
    }

    @GetMapping("/api/settings")
    @Operation(summary = "Settings (Administrator only)",
            description = "Restricted to the Administrator role; Standard Users receive 403.")
    public MessageResponse settings(Authentication authentication) {
        return new MessageResponse("Settings access granted to administrator " + authentication.getName());
    }
}
