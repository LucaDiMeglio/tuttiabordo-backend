package com.example.tuttiabordo.backend.dto;

import com.example.tuttiabordo.backend.model.CrowdingLevel;
import com.example.tuttiabordo.backend.model.ServiceDays;
import com.example.tuttiabordo.backend.model.TripStatus;

import java.util.Map;

public record ScheduledTripDto(
        String id,
        String lineId,
        int departureMinute,
        ServiceDays serviceDays,
        TripStatus status,
        int delayMinutes,
        String cancellationReason,
        CrowdingLevel liveCrowdingLevel,
        Map<String, String> cancelledDates
) {
}
