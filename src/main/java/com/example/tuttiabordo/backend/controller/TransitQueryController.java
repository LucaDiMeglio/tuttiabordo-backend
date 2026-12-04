package com.example.tuttiabordo.backend.controller;

import com.example.tuttiabordo.backend.dto.ScheduledTripDto;
import com.example.tuttiabordo.backend.dto.ServiceAlertDto;
import com.example.tuttiabordo.backend.dto.TransitBootstrapDto;
import com.example.tuttiabordo.backend.dto.VehiclePositionDto;
import com.example.tuttiabordo.backend.service.TransitService;
import com.example.tuttiabordo.backend.sse.TransitEventBroadcaster;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * Endpoint pubblici in sola lettura per i Passeggeri (bootstrap iniziale, snapshot e stream SSE).
 */
@RestController
@RequestMapping("/api/v1/transit")
@Tag(name = "Passeggero", description = "Snapshot iniziale e aggiornamenti live SSE")
public class TransitQueryController {

    private final TransitService transitService;
    private final TransitEventBroadcaster broadcaster;

    public TransitQueryController(TransitService transitService,
                                  TransitEventBroadcaster broadcaster) {
        this.transitService = transitService;
        this.broadcaster = broadcaster;
    }

    @GetMapping("/bootstrap")
    @Operation(summary = "Snapshot iniziale di fermate, linee, corse, mezzi attivi, avvisi e storico affollamento")
    public TransitBootstrapDto bootstrap() {
        return transitService.getBootstrap();
    }

    @GetMapping("/vehicles")
    @Operation(summary = "Posizioni GPS live correnti dei pullman attivi")
    public List<VehiclePositionDto> vehicles() {
        return transitService.getCurrentVehicles();
    }

    @GetMapping("/alerts")
    @Operation(summary = "Avvisi di servizio attualmente validi")
    public List<ServiceAlertDto> activeAlerts() {
        return transitService.getActiveAlerts();
    }

    @GetMapping("/trips")
    @Operation(summary = "Tutte le corse programmate con stato aggiornato")
    public List<ScheduledTripDto> trips() {
        return transitService.getAllTrips();
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream Server-Sent Events (SSE) per ricevere aggiornamenti in tempo reale")
    public SseEmitter stream(HttpServletResponse response) {
        // Disabilita il buffering nei reverse proxy (es. Azure App Service / nginx)
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        return broadcaster.register();
    }
}
