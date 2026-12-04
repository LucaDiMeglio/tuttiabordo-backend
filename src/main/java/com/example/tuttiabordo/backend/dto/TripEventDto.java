package com.example.tuttiabordo.backend.dto;

import com.example.tuttiabordo.backend.model.TripEventType;

public record TripEventDto(
        TripEventType type,
        String tripId,
        String lineId,
        String message,
        int delayMinutes,
        long emittedAtMillis
) {
}
