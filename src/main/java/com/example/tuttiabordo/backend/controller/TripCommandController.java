package com.example.tuttiabordo.backend.controller;

import com.example.tuttiabordo.backend.config.OpenApiConfig;
import com.example.tuttiabordo.backend.dto.CancelTripRequest;
import com.example.tuttiabordo.backend.dto.RestoreTripRequest;
import com.example.tuttiabordo.backend.dto.ScheduledTripDto;
import com.example.tuttiabordo.backend.security.JwtService.AuthenticatedDriver;
import com.example.tuttiabordo.backend.service.TransitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Comandi sul ciclo di vita di una corsa (avvio, conclusione, cancellazione, ripristino).
 * Tutti gli endpoint richiedono un JWT valido con ruolo {@code DRIVER}; l'identità
 * dell'autista viene estratta dal token via {@code @AuthenticationPrincipal} per far rispettare
 * l'ownership esclusiva sulla corsa attiva.
 */
@RestController
@RequestMapping("/api/v1/driver/trips")
@Tag(name = "Autista - Corse", description = "Avvio, conclusione, cancellazione e ripristino delle corse")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
public class TripCommandController {

    private final TransitService transitService;

    public TripCommandController(TransitService transitService) {
        this.transitService = transitService;
    }

    /** Avvia la corsa e la assegna all'autista corrente (HTTP 409 se cancellata o guidata da un collega). */
    @PostMapping("/{tripId}/start")
    @Operation(summary = "Avvia la corsa indicata")
    public ScheduledTripDto start(@PathVariable String tripId,
                                  @AuthenticationPrincipal AuthenticatedDriver user) {
        return transitService.startTrip(tripId, user.driverId());
    }

    /** Conclude la corsa in modo idempotente, rimuovendo la posizione live dai passeggeri. */
    @PostMapping("/{tripId}/end")
    @Operation(summary = "Conclude la corsa indicata (idempotente)")
    public ScheduledTripDto end(@PathVariable String tripId,
                                @AuthenticationPrincipal AuthenticatedDriver user) {
        return transitService.endTrip(tripId, user.driverId());
    }

    /** Cancella la corsa per la data indicata (default oggi) con motivazione obbligatoria. */
    @PostMapping("/{tripId}/cancel")
    @Operation(summary = "Cancella la corsa indicata per una specifica data con motivazione")
    public ScheduledTripDto cancel(@PathVariable String tripId,
                                   @Valid @RequestBody CancelTripRequest body,
                                   @AuthenticationPrincipal AuthenticatedDriver user) {
        return transitService.cancelTrip(tripId, body, user.driverId());
    }

    /** Ripristina una corsa cancellata nella data indicata (default oggi) e notifica i passeggeri. */
    @PostMapping("/{tripId}/restore")
    @Operation(summary = "Ripristina la corsa cancellata nella data indicata")
    public ScheduledTripDto restore(@PathVariable String tripId,
                                    @Valid @RequestBody(required = false) RestoreTripRequest body,
                                    @AuthenticationPrincipal AuthenticatedDriver user) {
        return transitService.restoreTrip(tripId, body, user.driverId());
    }
}
