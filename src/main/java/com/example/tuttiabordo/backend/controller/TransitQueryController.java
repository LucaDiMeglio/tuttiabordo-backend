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
 * Endpoint pubblici in sola lettura per i Passeggeri (nessun JWT richiesto).
 * <p>
 * Flusso tipico del client Android:
 * <ol>
 *     <li>chiama {@code GET /bootstrap} all'avvio per popolare tutta la cache in una sola richiesta;</li>
 *     <li>apre {@code GET /stream} (SSE) per ricevere in push le sole variazioni incrementali.</li>
 * </ol>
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

    /** Restituisce l'intero stato iniziale (fermate, linee, corse, mezzi, avvisi, report) in un solo round-trip. */
    @GetMapping("/bootstrap")
    @Operation(summary = "Snapshot iniziale di fermate, linee, corse, mezzi attivi, avvisi e storico affollamento")
    public TransitBootstrapDto bootstrap() {
        return transitService.getBootstrap();
    }

    /** Endpoint puntuale per consultare le sole posizioni GPS attive (utile per debug o client leggeri). */
    @GetMapping("/vehicles")
    @Operation(summary = "Posizioni GPS live correnti dei pullman attivi")
    public List<VehiclePositionDto> vehicles() {
        return transitService.getCurrentVehicles();
    }

    /** Restituisce gli avvisi di servizio non ancora scaduti (validità 60 minuti dalla pubblicazione). */
    @GetMapping("/alerts")
    @Operation(summary = "Avvisi di servizio attualmente validi")
    public List<ServiceAlertDto> activeAlerts() {
        return transitService.getActiveAlerts();
    }

    /** Restituisce l'orario completo delle corse con stato live aggiornato. */
    @GetMapping("/trips")
    @Operation(summary = "Tutte le corse programmate con stato aggiornato")
    public List<ScheduledTripDto> trips() {
        return transitService.getAllTrips();
    }

    /**
     * Apre una connessione persistente Server-Sent Events ({@code text/event-stream}).
     * <p>
     * Gli header {@code X-Accel-Buffering: no} e {@code Cache-Control: no-cache, no-transform}
     * impediscono al reverse proxy di Azure App Service (e ad eventuali CDN/nginx intermedi)
     * di trattenere gli eventi in buffer prima di inoltrarli al dispositivo mobile.
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream Server-Sent Events (SSE) per ricevere aggiornamenti in tempo reale")
    public SseEmitter stream(HttpServletResponse response) {
        // Disabilita il buffering e la ricodifica chunk-by-chunk sui proxy cloud (Azure App Service / nginx)
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        return broadcaster.register();
    }
}
