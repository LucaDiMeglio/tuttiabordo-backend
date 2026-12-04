package com.example.tuttiabordo.backend.dto;

public record VehiclePositionDto(
        String tripId,
        String lineId,
        double latitude,
        double longitude,
        float bearing,
        long timestampMillis
) {
}
