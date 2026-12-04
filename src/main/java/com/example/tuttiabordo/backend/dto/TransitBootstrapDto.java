package com.example.tuttiabordo.backend.dto;

import java.util.List;

/**
 * Snapshot iniziale unico restituito al client Android all'apertura per ridurre la latenza di bootstrap.
 */
public record TransitBootstrapDto(
        long serverTimeMillis,
        List<BusStopDto> stops,
        List<BusLineDto> lines,
        List<ScheduledTripDto> trips,
        List<VehiclePositionDto> vehicles,
        List<ServiceAlertDto> activeAlerts,
        List<CrowdingReportDto> crowdingReports
) {
}
