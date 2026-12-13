package com.example.tuttiabordo.backend.dto;

import jakarta.validation.constraints.Size;

/**
 * Richiesta opzionale per il ripristino di una corsa precedentemente cancellata in una data ISO {@code yyyy-MM-dd}.
 */
public record RestoreTripRequest(
        @Size(max = 16) String serviceDate
) {
}
