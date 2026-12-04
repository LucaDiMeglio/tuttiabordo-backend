package com.example.tuttiabordo.backend.dto;

public record ApiErrorResponse(
        int status,
        String error,
        String message,
        long timestampMillis
) {
}
