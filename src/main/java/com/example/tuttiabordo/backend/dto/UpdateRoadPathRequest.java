package com.example.tuttiabordo.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateRoadPathRequest(
        @Size(min = 2, message = "Il tracciato richiede almeno due punti")
        List<@Valid GeoPointDto> path
) {
}
