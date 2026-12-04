package com.example.tuttiabordo.backend.dto;

import com.example.tuttiabordo.backend.model.CrowdingLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateCrowdingReportRequest(
        @NotBlank(message = "Id corsa obbligatorio") String tripId,
        @NotBlank(message = "Id linea obbligatorio") String lineId,
        @Min(0) @Max(1439) int minuteOfDay,
        @NotNull(message = "Livello di affollamento obbligatorio") CrowdingLevel level,
        @Size(max = 255) String note
) {
}
