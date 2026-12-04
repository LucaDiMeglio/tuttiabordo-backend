package com.example.tuttiabordo.backend.dto;

public record ServiceAlertDto(
        String id,
        String lineId,
        String tripId,
        String message,
        int delayMinutes,
        long createdAtMillis
) {
}
