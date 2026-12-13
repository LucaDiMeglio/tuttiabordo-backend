package com.example.tuttiabordo.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Richiesta di cancellazione di una corsa per la data di servizio indicata (ISO {@code yyyy-MM-dd};
 * se omessa o vuota si applica alla data odierna).
 */
public record CancelTripRequest(
        @NotBlank(message = "Motivazione della cancellazione obbligatoria")
        @Size(max = 255) String reason,
        @Size(max = 16) String serviceDate
) {
    public CancelTripRequest(String reason) {
        this(reason, null);
    }
}
