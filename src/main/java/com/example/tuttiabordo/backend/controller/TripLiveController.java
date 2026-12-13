package com.example.tuttiabordo.backend.controller;

import com.example.tuttiabordo.backend.config.OpenApiConfig;
import com.example.tuttiabordo.backend.dto.ScheduledTripDto;
import com.example.tuttiabordo.backend.dto.UpdateCrowdingRequest;
import com.example.tuttiabordo.backend.dto.UpdatePositionRequest;
import com.example.tuttiabordo.backend.dto.VehiclePositionDto;
import com.example.tuttiabordo.backend.security.JwtService.AuthenticatedDriver;
import com.example.tuttiabordo.backend.service.TransitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Aggiornamenti periodici di una corsa in svolgimento (posizione GPS e affollamento a bordo).
 * Usa {@code PUT} perché entrambe le risorse rappresentano lo stato corrente sovrascrivibile
 * della corsa attiva; richiede JWT {@code DRIVER} e verifica l'ownership dell'autista.
 */
@RestController
@RequestMapping("/api/v1/driver/trips")
@Tag(name = "Autista - Live", description = "Posizione e affollamento della corsa attiva")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
public class TripLiveController {

    private final TransitService transitService;

    public TripLiveController(TransitService transitService) {
        this.transitService = transitService;
    }

    /** Riceve i fix GPS periodici (da ForegroundService o simulatore) e li rilancia via SSE. */
    @PutMapping("/{tripId}/position")
    @Operation(summary = "Aggiorna la posizione del mezzo")
    public VehiclePositionDto position(@PathVariable String tripId,
                                       @Valid @RequestBody UpdatePositionRequest body,
                                       @AuthenticationPrincipal AuthenticatedDriver user) {
        return transitService.updateVehiclePosition(tripId, body, user.driverId());
    }

    /** Aggiorna l'affollamento live percepito a bordo e notifica i passeggeri che seguono la corsa. */
    @PutMapping("/{tripId}/crowding")
    @Operation(summary = "Aggiorna il livello di affollamento")
    public ScheduledTripDto crowding(@PathVariable String tripId,
                                     @Valid @RequestBody UpdateCrowdingRequest body,
                                     @AuthenticationPrincipal AuthenticatedDriver user) {
        return transitService.updateLiveCrowding(tripId, body, user.driverId());
    }
}
