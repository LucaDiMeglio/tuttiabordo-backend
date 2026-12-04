package com.example.tuttiabordo.backend.dto;

public record BusStopDto(
        String id,
        String name,
        double latitude,
        double longitude
) {
}
