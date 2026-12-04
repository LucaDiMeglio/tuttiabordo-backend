package com.example.tuttiabordo.backend.dto;

import com.example.tuttiabordo.backend.model.CrowdingLevel;
import jakarta.validation.constraints.NotNull;

public record UpdateCrowdingRequest(
        @NotNull(message = "Livello di affollamento obbligatorio") CrowdingLevel level
) {
}
