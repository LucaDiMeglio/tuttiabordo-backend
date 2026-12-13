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
 * Controller REST dedicato alle operazioni editoriali e di segnalazione dell'autista:
 * pubblicazione di avvisi di servizio, registrazione di rilevazioni storiche di affollamento
 * e aggiornamento del tracciato stradale (polilinea) di una linea.
 *
 * <p>Tutti gli endpoint sotto {@code /api/v1/driver/**} sono protetti da {@code SecurityConfig}
 * con ruolo {@code ROLE_DRIVER} tramite JWT Bearer. La logica di validazione del dominio,
 * persistenza transazionale e pubblicazione degli eventi SSE verso i passeggeri è delegata
 * interamente a {@link TransitService}.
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

    /**
     * Pubblica un nuovo avviso di servizio su una linea (e opzionalmente su una specifica corsa).
     *
     * <p>Se l'avviso specifica un {@code tripId} e un ritardo positivo, {@link TransitService}
     * aggiorna anche il ritardo della corsa e propaga via SSE sia {@code ALERT_PUBLISHED}
     * sia l'eventuale {@code TRIP_UPDATED}/{@code TRIP_EVENT}.
     *
     * @param body dati dell'avviso validati tramite Bean Validation ({@code @Valid})
     * @return l'avviso creato con identificativo e timestamp assegnati dal server (HTTP 201)
     */
    @PostMapping("/alerts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Pubblica un avviso di servizio")
    public ServiceAlertDto publishAlert(@Valid @RequestBody PublishAlertRequest body) {
        return transitService.publishAlert(body);
    }

    /**
     * Registra una segnalazione storica di affollamento per una fascia oraria e una linea.
     *
     * <p>A differenza dell'affollamento live della corsa (gestito in {@code TripLiveController}),
     * questi record alimentano la serie storica usata dal modello di stima dell'affollamento
     * lato client; al salvataggio viene emesso l'evento SSE {@code CROWDING_REPORT_ADDED}.
     *
     * @param body rilevazione di affollamento validata ({@code minuteOfDay}, livello, linea)
     * @return la segnalazione persistita (HTTP 201)
     */
    @PostMapping("/crowding-reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registra una segnalazione di affollamento")
    public CrowdingReportDto submitReport(@Valid @RequestBody CreateCrowdingReportRequest body) {
        return transitService.submitCrowdingReport(body);
    }

    /**
     * Sostituisce la polilinea stradale ({@code path}) associata a una linea di autobus.
     *
     * <p>Viene invocato quando l'app calcola un percorso stradale reale (es. tramite servizio
     * di routing) al posto della spezzata diretta tra fermate, così tutti i passeggeri
     * ricevono la geometria aggiornata via evento SSE {@code LINE_PATH_UPDATED} e al successivo
     * bootstrap.
     *
     * @param lineId identificativo della linea da aggiornare
     * @param body   nuova sequenza ordinata di coordinate geografiche (almeno 2 punti)
     * @return il DTO della linea comprensivo del nuovo percorso persistito
     */
    @PutMapping("/lines/{lineId}/road-path")
    @Operation(summary = "Aggiorna il percorso stradale di una linea")
    public BusLineDto updateRoadPath(@PathVariable String lineId,
                                     @Valid @RequestBody UpdateRoadPathRequest body) {
        return transitService.updateLineRoadPath(lineId, body.path());
    }
}
