package com.example.tuttiabordo.backend.dto;

public record LoginResponse(
        String token,
        String role,
        String driverId,
        String fullName,
        long expiresAtMillis
) {
}
