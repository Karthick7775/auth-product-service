package com.example.authsystem.web;

import com.example.authsystem.dto.MessageResponse;
import com.example.authsystem.exception.LoginFailedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Authentication")
public class ErrorMessageController {

    @GetMapping(LoginFailedException.ERROR_URL)
    @Operation(summary = "Error endpoint", description = "Public. Returns the \"Login Failed\" message.")
    public ResponseEntity<MessageResponse> loginFailed() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new MessageResponse(LoginFailedException.MESSAGE));
    }
}
