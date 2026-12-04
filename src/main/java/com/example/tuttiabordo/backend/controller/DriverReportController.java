package com.example.tuttiabordo.backend.controller;

import com.example.tuttiabordo.backend.config.OpenApiConfig;
import com.example.tuttiabordo.backend.dto.BusLineDto;
import com.example.tuttiabordo.backend.dto.CreateCrowdingReportRequest;
import com.example.tuttiabordo.backend.dto.CrowdingReportDto;
import com.example.tuttiabordo.backend.dto.PublishAlertRequest;
import com.example.tuttiabordo.backend.dto.ServiceAlertDto;
import com.example.tuttiabordo.backend.dto.UpdateRoadPathRequest;
import com.example.tuttiabordo.backend.service.TransitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Avvisi di servizio, segnalazioni e percorsi stradali delle linee.
 */
@RestController
@RequestMapping("/api/v1/driver")
@Tag(name = "Autista - Segnalazioni", description = "Avvisi, segnalazioni e percorsi")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
public class DriverReportController {

    private final TransitService transitService;

    public DriverReportController(TransitService transitService) {
        this.transitService = transitService;
    }

    @PostMapping("/alerts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Pubblica un avviso di servizio")
    public ServiceAlertDto publishAlert(@Valid @RequestBody PublishAlertRequest body) {
        return transitService.publishAlert(body);
    }

    @PostMapping("/crowding-reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registra una segnalazione di affollamento")
    public CrowdingReportDto submitReport(@Valid @RequestBody CreateCrowdingReportRequest body) {
        return transitService.submitCrowdingReport(body);
    }

    @PutMapping("/lines/{lineId}/road-path")
    @Operation(summary = "Aggiorna il percorso stradale di una linea")
    public BusLineDto updateRoadPath(@PathVariable String lineId,
                                     @Valid @RequestBody UpdateRoadPathRequest body) {
        return transitService.updateLineRoadPath(lineId, body.path());
    }
}
