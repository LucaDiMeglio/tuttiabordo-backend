package com.example.tuttiabordo.backend.controller;

import com.example.tuttiabordo.backend.dto.LoginRequest;
import com.example.tuttiabordo.backend.dto.LoginResponse;
import com.example.tuttiabordo.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint di autenticazione per il ruolo Autista.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticazione", description = "Login JWT riservato agli autisti")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "Autentica un autista e restituisce un token Bearer JWT")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.loginDriver(request);
    }
}
