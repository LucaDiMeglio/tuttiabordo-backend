package com.example.tuttiabordo.backend.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PublishAlertRequest(
        @NotBlank(message = "Id linea obbligatorio") String lineId,
        String tripId,
        @NotBlank(message = "Messaggio dell'avviso obbligatorio")
        @Size(max = 255) String message,
        @Min(value = 0, message = "Il ritardo non può essere negativo") int delayMinutes
) {
}
