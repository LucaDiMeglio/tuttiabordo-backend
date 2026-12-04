package com.example.tuttiabordo.backend.dto;

import com.example.tuttiabordo.backend.model.CrowdingLevel;

public record CrowdingReportDto(
        String id,
        String tripId,
        String lineId,
        int minuteOfDay,
        CrowdingLevel level,
        String note
) {
}
