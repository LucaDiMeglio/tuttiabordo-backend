package com.example.tuttiabordo.backend.dto;

import java.util.List;

public record BusLineDto(
        String id,
        String code,
        String name,
        String colorHex,
        double averageSpeedKmh,
        List<String> stopIds,
        List<Integer> stopOffsetMinutes,
        List<GeoPointDto> path
) {
}
