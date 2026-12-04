package com.example.tuttiabordo.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelTripRequest(
        @NotBlank(message = "Motivazione della cancellazione obbligatoria")
        @Size(max = 255) String reason
) {
}
