package com.example.tuttiabordo.backend.service;

import com.example.tuttiabordo.backend.config.AppProperties;
import com.example.tuttiabordo.backend.dto.BusLineDto;
import com.example.tuttiabordo.backend.dto.BusStopDto;
import com.example.tuttiabordo.backend.dto.CancelTripRequest;
import com.example.tuttiabordo.backend.dto.CreateCrowdingReportRequest;
import com.example.tuttiabordo.backend.dto.CrowdingReportDto;
import com.example.tuttiabordo.backend.dto.GeoPointDto;
import com.example.tuttiabordo.backend.dto.PublishAlertRequest;
import com.example.tuttiabordo.backend.dto.RestoreTripRequest;
import com.example.tuttiabordo.backend.dto.ScheduledTripDto;
import com.example.tuttiabordo.backend.dto.ServiceAlertDto;
import com.example.tuttiabordo.backend.dto.TransitBootstrapDto;
import com.example.tuttiabordo.backend.dto.TripEventDto;
import com.example.tuttiabordo.backend.dto.UpdateCrowdingRequest;
import com.example.tuttiabordo.backend.dto.UpdatePositionRequest;
import com.example.tuttiabordo.backend.dto.VehiclePositionDto;
import com.example.tuttiabordo.backend.exception.ResourceNotFoundException;
import com.example.tuttiabordo.backend.exception.TripStateConflictException;
import com.example.tuttiabordo.backend.model.BusLineEntity;
import com.example.tuttiabordo.backend.model.BusLineStopEntity;
import com.example.tuttiabordo.backend.model.BusStopEntity;
import com.example.tuttiabordo.backend.model.CrowdingLevel;
import com.example.tuttiabordo.backend.model.CrowdingReportEntity;
import com.example.tuttiabordo.backend.model.ScheduledTripEntity;
import com.example.tuttiabordo.backend.model.ServiceAlertEntity;
import com.example.tuttiabordo.backend.model.TripCancellationEntity;
import com.example.tuttiabordo.backend.model.TripCancellationId;
import com.example.tuttiabordo.backend.model.TripEventType;
import com.example.tuttiabordo.backend.model.TripStatus;
import com.example.tuttiabordo.backend.model.VehiclePositionEntity;
import com.example.tuttiabordo.backend.repository.BusLineRepository;
import com.example.tuttiabordo.backend.repository.BusLineStopRepository;
import com.example.tuttiabordo.backend.repository.BusStopRepository;
import com.example.tuttiabordo.backend.repository.CrowdingReportRepository;
import com.example.tuttiabordo.backend.repository.ScheduledTripRepository;
import com.example.tuttiabordo.backend.repository.ServiceAlertRepository;
import com.example.tuttiabordo.backend.repository.TripCancellationRepository;
import com.example.tuttiabordo.backend.repository.VehiclePositionRepository;
import com.example.tuttiabordo.backend.sse.TransitEventBroadcaster;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Servizio applicativo centrale che coordina persistenza transazionale e push real-time SSE.
 * <p>
 * Principi progettuali:
 * <ul>
 *     <li>Ogni mutazione valida le transizioni di stato della corsa ({@code SCHEDULED → ACTIVE/DELAYED → COMPLETED}
 *         oppure {@code CANCELLED}) e verifica l'ownership dell'autista tramite {@link #assertDriverOwnership}.</li>
 *     <li>Gli eventi SSE vengono inviati tramite {@link #broadcastAfterCommit} solo dopo il commit effettivo
 *         su database, evitando che i passeggeri ricevano notifiche di operazioni poi andate in rollback.</li>
 * </ul>
 */
@Service
public class TransitService {

    private static final Logger log = LoggerFactory.getLogger(TransitService.class);
    private static final long ALERT_VALIDITY_MILLIS = 60L * 60L * 1000L;
    private static final DateTimeFormatter SHORT_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM");
    private static final TypeReference<List<GeoPointDto>> GEO_PATH_TYPE = new TypeReference<>() {};

    private final BusStopRepository stopRepository;
    private final BusLineRepository lineRepository;
    private final BusLineStopRepository lineStopRepository;
    private final ScheduledTripRepository tripRepository;
    private final TripCancellationRepository tripCancellationRepository;
    private final VehiclePositionRepository vehicleRepository;
    private final ServiceAlertRepository alertRepository;
    private final CrowdingReportRepository crowdingReportRepository;
    private final TransitEventBroadcaster broadcaster;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;

    public TransitService(BusStopRepository stopRepository,
                          BusLineRepository lineRepository,
                          BusLineStopRepository lineStopRepository,
                          ScheduledTripRepository tripRepository,
                          TripCancellationRepository tripCancellationRepository,
                          VehiclePositionRepository vehicleRepository,
                          ServiceAlertRepository alertRepository,
                          CrowdingReportRepository crowdingReportRepository,
                          TransitEventBroadcaster broadcaster,
                          ObjectMapper objectMapper,
                          AppProperties properties) {
        this.stopRepository = stopRepository;
        this.lineRepository = lineRepository;
        this.lineStopRepository = lineStopRepository;
        this.tripRepository = tripRepository;
        this.tripCancellationRepository = tripCancellationRepository;
        this.vehicleRepository = vehicleRepository;
        this.alertRepository = alertRepository;
        this.crowdingReportRepository = crowdingReportRepository;
        this.broadcaster = broadcaster;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * Assembla in un'unica transazione di sola lettura lo snapshot completo richiesto dal client
     * Android all'avvio o dopo una riconnessione SSE, riducendo a una sola chiamata HTTP
     * l'inizializzazione della cache locale.
     */
    @Transactional(readOnly = true)
    public TransitBootstrapDto getBootstrap() {
        long now = System.currentTimeMillis();
        List<BusStopDto> stops = stopRepository.findAllByOrderByNameAsc().stream()
                .map(this::toStopDto)
                .toList();

        // Carica tutte le associazioni linea-fermata in una sola query per evitare N+1 sul DB
        Map<String, List<BusLineStopEntity>> stopsByLine = new LinkedHashMap<>();
        for (BusLineStopEntity rel : lineStopRepository.findAllByOrderByIdLineIdAscIdStopOrderAsc()) {
            stopsByLine.computeIfAbsent(rel.getLineId(), k -> new ArrayList<>()).add(rel);
        }

        List<BusLineDto> lines = lineRepository.findAllByOrderByIdAsc().stream()
                .map(line -> toLineDto(line, stopsByLine.getOrDefault(line.getId(), Collections.emptyList())))
                .toList();

        LocalDate today = LocalDate.now();
        Map<String, Map<String, String>> cancelledByTrip = loadAllCancelledDates(today);
        List<ScheduledTripEntity> tripEntities = tripRepository.findAllByOrderByDepartureMinuteAscLineIdAsc();
        Map<String, TripStatus> todayStatusByTrip = new LinkedHashMap<>();
        List<ScheduledTripDto> trips = new ArrayList<>(tripEntities.size());
        for (ScheduledTripEntity tripEntity : tripEntities) {
            ScheduledTripDto tripDto = toTripDto(tripEntity, cancelledByTrip.get(tripEntity.getId()), today);
            todayStatusByTrip.put(tripDto.id(), tripDto.status());
            trips.add(tripDto);
        }

        List<VehiclePositionDto> vehicles = vehicleRepository.findAll().stream()
                .map(this::toVehicleDto)
                .toList();

        List<ServiceAlertDto> alerts = filterActiveAlerts(
                alertRepository.findByExpiresAtMillisGreaterThanOrderByCreatedAtMillisDesc(now),
                todayStatusByTrip);

        List<CrowdingReportDto> reports = crowdingReportRepository.findAllByOrderByCreatedAtMillisAsc().stream()
                .map(this::toCrowdingReportDto)
                .toList();

        return new TransitBootstrapDto(now, stops, lines, trips, vehicles, alerts, reports);
    }

    @Transactional(readOnly = true)
    public List<VehiclePositionDto> getCurrentVehicles() {
        return vehicleRepository.findAll().stream().map(this::toVehicleDto).toList();
    }

    @Transactional(readOnly = true)
    public List<ServiceAlertDto> getActiveAlerts() {
        LocalDate today = LocalDate.now();
        Map<String, Map<String, String>> cancelledByTrip = loadAllCancelledDates(today);
        Map<String, TripStatus> todayStatusByTrip = new LinkedHashMap<>();
        for (ScheduledTripEntity trip : tripRepository.findAll()) {
            ScheduledTripDto dto = toTripDto(trip, cancelledByTrip.get(trip.getId()), today);
            todayStatusByTrip.put(dto.id(), dto.status());
        }
        return filterActiveAlerts(
                alertRepository.findByExpiresAtMillisGreaterThanOrderByCreatedAtMillisDesc(System.currentTimeMillis()),
                todayStatusByTrip);
    }

    @Transactional(readOnly = true)
    public List<ScheduledTripDto> getAllTrips() {
        LocalDate today = LocalDate.now();
        Map<String, Map<String, String>> cancelledByTrip = loadAllCancelledDates(today);
        return tripRepository.findAllByOrderByDepartureMinuteAscLineIdAsc().stream()
                .map(trip -> toTripDto(trip, cancelledByTrip.get(trip.getId()), today))
                .toList();
    }

    /**
     * Transizione {@code SCHEDULED/COMPLETED → ACTIVE} e presa in carico della corsa da parte di {@code driverId}.
     * <p>
     * Precondizioni: la corsa esiste, non è cancellata nella data odierna e non è già guidata da un altro autista
     * (altrimenti solleva {@link TripStateConflictException} → HTTP 409).
     * Postcondizione: salva stato {@code ACTIVE}, azzera eventuali ritardi/affollamento live residui
     * e propaga via SSE {@code TRIP_UPDATED} + {@code TRIP_EVENT(STARTED)}.
     */
    @Transactional
    public ScheduledTripDto startTrip(String tripId, String driverId) {
        ScheduledTripEntity trip = requireTrip(tripId);
        LocalDate today = LocalDate.now();
        if (isCancelledToday(trip, today)) {
            throw new TripStateConflictException("Impossibile avviare una corsa cancellata oggi: " + tripId);
        }
        assertDriverOwnership(trip, driverId);

        long now = System.currentTimeMillis();
        trip.setStatus(TripStatus.ACTIVE);
        trip.setDelayMinutes(0);
        trip.setCancellationReason("");
        trip.setLiveCrowdingLevel(null);
        trip.setActiveDriverId(driverId);
        trip.setUpdatedAtMillis(now);
        tripRepository.save(trip);

        ScheduledTripDto tripDto = toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today);
        TripEventDto eventDto = new TripEventDto(
                TripEventType.STARTED,
                trip.getId(),
                trip.getLineId(),
                "Corsa avviata: pullman in viaggio",
                0,
                now);

        broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_UPDATED, tripDto);
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_EVENT, eventDto);
        return tripDto;
    }

    /**
     * Registra un nuovo fix GPS per una corsa in svolgimento (upsert su {@code vehicle_positions}).
     * <p>
     * Resilienza: se il primo pacchetto GPS arriva prima che il comando {@code /start} venga elaborato
     * e la corsa è ancora {@code SCHEDULED}, la promuove automaticamente ad {@code ACTIVE} assegnando
     * l'ownership a {@code driverId}. Rifiuta invece aggiornamenti su corse {@code COMPLETED} o cancellate oggi.
     */
    @Transactional
    public VehiclePositionDto updateVehiclePosition(String tripId, UpdatePositionRequest req, String driverId) {
        ScheduledTripEntity trip = requireTrip(tripId);
        LocalDate today = LocalDate.now();
        if (isCancelledToday(trip, today) || trip.getStatus() == TripStatus.COMPLETED) {
            throw new TripStateConflictException("La corsa non è attiva: " + tripId);
        }
        assertDriverOwnership(trip, driverId);

        long now = req.timestampMillis() != null && req.timestampMillis() > 0
                ? req.timestampMillis()
                : System.currentTimeMillis();
        // Normalizza sempre l'angolo di direzione nell'intervallo [0, 360)
        float bearing = Float.isNaN(req.bearing()) ? 0f : ((req.bearing() % 360f) + 360f) % 360f;

        boolean transitionedToActive = false;
        if (trip.getStatus() == TripStatus.SCHEDULED || trip.getStatus() == TripStatus.CANCELLED) {
            trip.setStatus(TripStatus.ACTIVE);
            trip.setCancellationReason("");
            trip.setActiveDriverId(driverId);
            trip.setUpdatedAtMillis(now);
            tripRepository.save(trip);
            transitionedToActive = true;
        }

        VehiclePositionEntity entity = vehicleRepository.findById(tripId)
                .orElseGet(() -> new VehiclePositionEntity(
                        trip.getId(), trip.getLineId(), req.latitude(), req.longitude(), bearing, now));
        entity.update(req.latitude(), req.longitude(), bearing, now);
        vehicleRepository.save(entity);

        VehiclePositionDto positionDto = toVehicleDto(entity);
        if (transitionedToActive) {
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_UPDATED,
                    toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today));
        }
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_VEHICLE_UPDATED, positionDto);
        return positionDto;
    }

    /**
     * Conclude regolarmente una corsa ({@code ACTIVE/DELAYED → COMPLETED}), rilascia l'ownership
     * dell'autista e rimuove il marker GPS da {@code vehicle_positions}.
     * <p>
     * Operazione idempotente: chiamate ripetute su una corsa già {@code COMPLETED} o cancellata oggi
     * restituiscono lo stato attuale senza sollevare errori (utile in caso di retry di rete).
     */
    @Transactional
    public ScheduledTripDto endTrip(String tripId, String driverId) {
        ScheduledTripEntity trip = requireTrip(tripId);
        LocalDate today = LocalDate.now();
        if (trip.getStatus() == TripStatus.COMPLETED) {
            alertRepository.deleteByTripId(tripId);
            return toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today);
        }
        if (isCancelledToday(trip, today)) {
            return toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today);
        }
        assertDriverOwnership(trip, driverId);

        trip.setStatus(TripStatus.COMPLETED);
        trip.setDelayMinutes(0);
        trip.setLiveCrowdingLevel(null);
        trip.setActiveDriverId(null);
        trip.setUpdatedAtMillis(System.currentTimeMillis());
        tripRepository.save(trip);

        // Rimuove tutti gli avvisi operativi della corsa conclusa (ritardi, traffico, deviazioni)
        alertRepository.deleteByTripId(tripId);

        boolean removedVehicle = vehicleRepository.existsById(tripId);
        if (removedVehicle) {
            vehicleRepository.deleteById(tripId);
        }

        ScheduledTripDto dto = toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today);
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_UPDATED, dto);
        if (removedVehicle) {
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_VEHICLE_REMOVED, Map.of("tripId", tripId));
        }
        return dto;
    }

    /**
     * Cancella una corsa per la specifica data di servizio indicata (default oggi) con motivazione obbligatoria.
     * <p>
     * Se la data è odierna aggiorna lo stato operativo live a {@code CANCELLED}, rimuove l'eventuale
     * posizione GPS e pubblica un {@link ServiceAlertEntity}; se la data è futura registra la
     * cancellazione su {@code trip_cancellations} lasciando invariata la corsa di oggi.
     */
    @Transactional
    public ScheduledTripDto cancelTrip(String tripId, CancelTripRequest req, String driverId) {
        ScheduledTripEntity trip = requireTrip(tripId);
        LocalDate today = LocalDate.now();
        LocalDate targetDate = parseServiceDate(req.serviceDate(), today);
        boolean isToday = targetDate.equals(today);
        if (isToday) {
            assertDriverOwnership(trip, driverId);
        }

        long now = System.currentTimeMillis();
        String reason = req.reason().trim();
        TripCancellationEntity cancellation = tripCancellationRepository
                .findById(new TripCancellationId(tripId, targetDate))
                .orElseGet(() -> new TripCancellationEntity(tripId, targetDate, reason, now));
        cancellation.setReason(reason);
        cancellation.setCreatedAtMillis(now);
        tripCancellationRepository.save(cancellation);

        boolean removedVehicle = false;
        ServiceAlertDto alertDto = null;
        if (isToday) {
            trip.setStatus(TripStatus.CANCELLED);
            trip.setDelayMinutes(0);
            trip.setCancellationReason(reason);
            trip.setLiveCrowdingLevel(null);
            trip.setActiveDriverId(null);
            trip.setUpdatedAtMillis(now);
            tripRepository.save(trip);

            removedVehicle = vehicleRepository.existsById(tripId);
            if (removedVehicle) {
                vehicleRepository.deleteById(tripId);
            }

            // La cancellazione sostituisce tutti gli avvisi precedenti sulla corsa (ritardi, traffico, deviazioni).
            alertRepository.deleteByTripId(tripId);

            String alertMessage = "Corsa " + formatMinute(trip.getDepartureMinute()) + " cancellata: " + reason;
            ServiceAlertEntity alert = new ServiceAlertEntity(
                    "cancel-" + tripId + "-" + UUID.randomUUID().toString().substring(0, 8),
                    trip.getLineId(),
                    tripId,
                    alertMessage,
                    0,
                    now,
                    now + ALERT_VALIDITY_MILLIS);
            alertRepository.save(alert);
            alertDto = toAlertDto(alert);
        } else {
            trip.setUpdatedAtMillis(now);
            tripRepository.save(trip);
        }

        ScheduledTripDto tripDto = toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today);
        String eventMessage = isToday
                ? reason
                : "Corsa del " + targetDate.format(SHORT_DATE_FORMAT) + " cancellata: " + reason;
        TripEventDto eventDto = new TripEventDto(
                TripEventType.CANCELLED, tripId, trip.getLineId(), eventMessage, 0, now);

        broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_UPDATED, tripDto);
        if (removedVehicle) {
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_VEHICLE_REMOVED, Map.of("tripId", tripId));
        }
        if (alertDto != null) {
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_ALERT_PUBLISHED, alertDto);
        }
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_EVENT, eventDto);
        return tripDto;
    }

    /**
     * Ripristina una corsa precedentemente cancellata nella data indicata (default oggi),
     * rimuove eventuali avvisi di cancellazione odierni ed emette {@link TripEventType#RESTORED}
     * verso i passeggeri che seguono la corsa.
     */
    @Transactional
    public ScheduledTripDto restoreTrip(String tripId, RestoreTripRequest req, String driverId) {
        ScheduledTripEntity trip = requireTrip(tripId);
        LocalDate today = LocalDate.now();
        LocalDate targetDate = parseServiceDate(req == null ? null : req.serviceDate(), today);
        boolean isToday = targetDate.equals(today);

        TripCancellationId cancelId = new TripCancellationId(tripId, targetDate);
        boolean existedInTable = tripCancellationRepository.existsById(cancelId);
        if (existedInTable) {
            tripCancellationRepository.deleteById(cancelId);
        }
        boolean wasCancelledToday = isToday && (existedInTable || trip.getStatus() == TripStatus.CANCELLED);

        long now = System.currentTimeMillis();
        if (isToday) {
            if (trip.getStatus() == TripStatus.CANCELLED) {
                trip.setStatus(TripStatus.SCHEDULED);
                trip.setCancellationReason("");
                trip.setDelayMinutes(0);
                trip.setLiveCrowdingLevel(null);
                trip.setUpdatedAtMillis(now);
                tripRepository.save(trip);
            }
            alertRepository.deleteByTripIdAndIdStartingWith(tripId, "cancel-");
        } else if (existedInTable) {
            trip.setUpdatedAtMillis(now);
            tripRepository.save(trip);
        }

        ScheduledTripDto tripDto = toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today);
        if (existedInTable || wasCancelledToday) {
            String restoredMessage = isToday
                    ? "Corsa delle " + formatMinute(trip.getDepartureMinute()) + " ripristinata e nuovamente attiva"
                    : "Corsa delle " + formatMinute(trip.getDepartureMinute())
                            + " ripristinata per il " + targetDate.format(SHORT_DATE_FORMAT);
            TripEventDto eventDto = new TripEventDto(
                    TripEventType.RESTORED, tripId, trip.getLineId(), restoredMessage, 0, now);
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_UPDATED, tripDto);
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_EVENT, eventDto);
        }
        return tripDto;
    }

    /**
     * Aggiorna il livello di affollamento in diretta segnalato dall'autista a bordo
     * (solo su corse non terminate né cancellate oggi) e notifica i passeggeri che seguono la corsa.
     */
    @Transactional
    public ScheduledTripDto updateLiveCrowding(String tripId, UpdateCrowdingRequest req, String driverId) {
        ScheduledTripEntity trip = requireTrip(tripId);
        LocalDate today = LocalDate.now();
        if (isCancelledToday(trip, today) || trip.getStatus() == TripStatus.COMPLETED) {
            throw new TripStateConflictException("Impossibile aggiornare affollamento su corsa non attiva: " + tripId);
        }
        assertDriverOwnership(trip, driverId);

        long now = System.currentTimeMillis();
        trip.setLiveCrowdingLevel(req.level());
        trip.setUpdatedAtMillis(now);
        tripRepository.save(trip);

        ScheduledTripDto tripDto = toTripDto(trip, loadCancelledDatesForTrip(tripId, today), today);
        TripEventDto eventDto = new TripEventDto(
                TripEventType.CROWDING_UPDATED,
                tripId,
                trip.getLineId(),
                liveCrowdingLabel(req.level()),
                trip.getDelayMinutes(),
                now);

        broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_UPDATED, tripDto);
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_EVENT, eventDto);
        return tripDto;
    }

    /**
     * Pubblica un avviso di servizio valido 60 minuti per una linea o per una singola corsa.
     * <p>
     * Se {@code delayMinutes > 0}, propaga automaticamente lo stato {@code DELAYED} alla corsa
     * indicata (o a tutte le corse attualmente {@code ACTIVE/DELAYED} della linea se {@code tripId}
     * è assente) ed emette i corrispondenti eventi SSE {@code TRIP_UPDATED} e {@code TRIP_EVENT(DELAYED)}.
     */
    @Transactional
    public ServiceAlertDto publishAlert(PublishAlertRequest req) {
        if (!lineRepository.existsById(req.lineId())) {
            throw new ResourceNotFoundException("Linea non trovata: " + req.lineId());
        }
        LocalDate today = LocalDate.now();
        String tripId = (req.tripId() == null || req.tripId().trim().isEmpty()) ? null : req.tripId().trim();
        ScheduledTripEntity specificTrip = null;
        if (tripId != null) {
            specificTrip = requireTrip(tripId);
            if (!specificTrip.getLineId().equals(req.lineId())) {
                throw new IllegalArgumentException("La corsa " + tripId + " non appartiene alla linea " + req.lineId());
            }
            if (isCancelledToday(specificTrip, today) || specificTrip.getStatus() == TripStatus.COMPLETED) {
                throw new TripStateConflictException("Impossibile inviare avvisi per una corsa conclusa o cancellata: " + tripId);
            }
        }

        long now = System.currentTimeMillis();
        String trimmedMessage = req.message().trim();
        if (tripId != null && req.delayMinutes() == 0) {
            Optional<ServiceAlertEntity> existing = alertRepository
                    .findFirstByTripIdAndDelayMinutesAndMessageIgnoreCaseAndExpiresAtMillisGreaterThanOrderByCreatedAtMillisDesc(
                            tripId, 0, trimmedMessage, now);
            if (existing.isPresent()) {
                return toAlertDto(existing.get());
            }
        }

        if (req.delayMinutes() > 0) {
            // Mantiene solo l'ultimo avviso di ritardo per la corsa (o per la linea se globale).
            if (tripId != null) {
                alertRepository.deleteByTripIdAndDelayMinutesGreaterThan(tripId, 0);
            } else {
                alertRepository.deleteByLineIdAndTripIdIsNullAndDelayMinutesGreaterThan(req.lineId(), 0);
            }
        }

        ServiceAlertEntity alert = new ServiceAlertEntity(
                "alert-" + UUID.randomUUID().toString().substring(0, 12),
                req.lineId(),
                tripId,
                trimmedMessage,
                req.delayMinutes(),
                now,
                now + ALERT_VALIDITY_MILLIS);
        alertRepository.save(alert);

        List<ScheduledTripDto> updatedTrips = new ArrayList<>();
        List<TripEventDto> emittedEvents = new ArrayList<>();
        // Avviso su corsa specifica oppure su tutte le corse in movimento della stessa linea
        List<ScheduledTripEntity> targets = specificTrip != null
                ? List.of(specificTrip)
                : tripRepository.findByLineIdOrderByDepartureMinuteAsc(req.lineId()).stream()
                .filter(t -> t.getStatus() == TripStatus.ACTIVE || t.getStatus() == TripStatus.DELAYED)
                .toList();

        if (req.delayMinutes() > 0) {
            for (ScheduledTripEntity target : targets) {
                if (isCancelledToday(target, today) || target.getStatus() == TripStatus.COMPLETED) {
                    continue;
                }
                target.setStatus(TripStatus.DELAYED);
                target.setDelayMinutes(req.delayMinutes());
                target.setUpdatedAtMillis(now);
                tripRepository.save(target);
                updatedTrips.add(toTripDto(target, loadCancelledDatesForTrip(target.getId(), today), today));
                emittedEvents.add(new TripEventDto(
                        TripEventType.DELAYED,
                        target.getId(),
                        target.getLineId(),
                        req.message().trim(),
                        req.delayMinutes(),
                        now));
            }
        } else {
            // Avviso di servizio senza ritardo (es. deviazione temporanea sul percorso):
            // emette TRIP_EVENT(SERVICE_ALERT) per chi segue la corsa senza cambiarne lo stato.
            for (ScheduledTripEntity target : targets) {
                if (isCancelledToday(target, today) || target.getStatus() == TripStatus.COMPLETED) {
                    continue;
                }
                emittedEvents.add(new TripEventDto(
                        TripEventType.SERVICE_ALERT,
                        target.getId(),
                        target.getLineId(),
                        req.message().trim(),
                        0,
                        now));
            }
        }

        ServiceAlertDto alertDto = toAlertDto(alert);
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_ALERT_PUBLISHED, alertDto);
        for (ScheduledTripDto updated : updatedTrips) {
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_UPDATED, updated);
        }
        for (TripEventDto event : emittedEvents) {
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_TRIP_EVENT, event);
        }
        return alertDto;
    }

    @Transactional
    public CrowdingReportDto submitCrowdingReport(CreateCrowdingReportRequest req) {
        if (!lineRepository.existsById(req.lineId())) {
            throw new ResourceNotFoundException("Linea non trovata: " + req.lineId());
        }
        long now = System.currentTimeMillis();
        CrowdingReportEntity entity = new CrowdingReportEntity(
                "report-" + UUID.randomUUID().toString().substring(0, 12),
                req.tripId().trim(),
                req.lineId().trim(),
                req.minuteOfDay(),
                req.level(),
                req.note() == null ? "" : req.note().trim(),
                now);
        crowdingReportRepository.save(entity);

        CrowdingReportDto dto = toCrowdingReportDto(entity);
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_CROWDING_REPORT_ADDED, dto);
        return dto;
    }

    @Transactional
    public BusLineDto updateLineRoadPath(String lineId, List<GeoPointDto> path) {
        BusLineEntity line = lineRepository.findById(lineId)
                .orElseThrow(() -> new ResourceNotFoundException("Linea non trovata: " + lineId));
        line.setRoadPathJson(serializePath(path));
        lineRepository.save(line);

        List<BusLineStopEntity> rels = lineStopRepository.findByIdLineIdOrderByIdStopOrderAsc(lineId);
        BusLineDto dto = toLineDto(line, rels);
        broadcastAfterCommit(TransitEventBroadcaster.EVENT_LINE_PATH_UPDATED, dto);
        return dto;
    }

    /**
     * Job periodico ogni 60 secondi che rimuove le posizioni GPS non aggiornate oltre
     * la soglia configurata (es. dispositivo autista spento o senza copertura) per evitare
     * pullman "fantasma" sulla mappa dei passeggeri.
     */
    @Scheduled(fixedRate = 60_000L)
    @Transactional
    public void cleanupStaleVehicles() {
        long cutoff = System.currentTimeMillis() - properties.getTracking().getStaleVehicleTimeoutMillis();
        List<VehiclePositionEntity> stale = vehicleRepository.findByTimestampMillisBefore(cutoff);
        if (stale.isEmpty()) {
            return;
        }
        for (VehiclePositionEntity pos : stale) {
            vehicleRepository.delete(pos);
            tripRepository.findById(pos.getTripId()).ifPresent(trip -> {
                if (trip.getStatus() == TripStatus.ACTIVE || trip.getStatus() == TripStatus.DELAYED) {
                    trip.setActiveDriverId(null);
                    trip.setUpdatedAtMillis(System.currentTimeMillis());
                    tripRepository.save(trip);
                }
            });
            log.info("Rimossa posizione GPS inattiva per la corsa {}", pos.getTripId());
            broadcastAfterCommit(TransitEventBroadcaster.EVENT_VEHICLE_REMOVED, Map.of("tripId", pos.getTripId()));
        }
    }

    // --- Helper interni ---------------------------------------------------------------------

    private ScheduledTripEntity requireTrip(String tripId) {
        return tripRepository.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Corsa non trovata: " + tripId));
    }

    /**
     * Impedisce che un secondo autista sovrascriva o prenda in carico una corsa attualmente
     * guidata da un collega ({@code activeDriverId != driverId} su corsa {@code ACTIVE/DELAYED}).
     */
    private void assertDriverOwnership(ScheduledTripEntity trip, String driverId) {
        if ((trip.getStatus() == TripStatus.ACTIVE || trip.getStatus() == TripStatus.DELAYED)
                && trip.getActiveDriverId() != null
                && !trip.getActiveDriverId().equals(driverId)) {
            throw new TripStateConflictException("Corsa già presa in carico da un altro autista");
        }
    }

    /**
     * Differisce il broadcast SSE al callback {@code afterCommit()} della transazione JPA corrente:
     * garantisce consistenza tra stato persistito su MySQL/H2 ed eventi visti dai passeggeri.
     */
    private void broadcastAfterCommit(String eventName, Object payload) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    broadcaster.broadcast(eventName, payload);
                }
            });
        } else {
            broadcaster.broadcast(eventName, payload);
        }
    }

    private BusStopDto toStopDto(BusStopEntity entity) {
        return new BusStopDto(entity.getId(), entity.getName(), entity.getLatitude(), entity.getLongitude());
    }

    private BusLineDto toLineDto(BusLineEntity entity, List<BusLineStopEntity> rels) {
        List<String> stopIds = new ArrayList<>(rels.size());
        List<Integer> offsets = new ArrayList<>(rels.size());
        for (BusLineStopEntity rel : rels) {
            stopIds.add(rel.getStopId());
            offsets.add(rel.getOffsetMinutes());
        }
        return new BusLineDto(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getColorHex(),
                entity.getAverageSpeedKmh(),
                stopIds,
                offsets,
                deserializePath(entity.getRoadPathJson()));
    }

    private Map<String, Map<String, String>> loadAllCancelledDates(LocalDate fromDate) {
        Map<String, Map<String, String>> result = new LinkedHashMap<>();
        for (TripCancellationEntity row : tripCancellationRepository.findByIdServiceDateGreaterThanEqual(fromDate)) {
            result.computeIfAbsent(row.getTripId(), k -> new LinkedHashMap<>())
                    .put(row.getServiceDate().toString(), row.getReason());
        }
        return result;
    }

    private Map<String, String> loadCancelledDatesForTrip(String tripId, LocalDate fromDate) {
        Map<String, String> result = new LinkedHashMap<>();
        for (TripCancellationEntity row :
                tripCancellationRepository.findByIdTripIdAndIdServiceDateGreaterThanEqual(tripId, fromDate)) {
            result.put(row.getServiceDate().toString(), row.getReason());
        }
        return result;
    }

    private boolean isCancelledToday(ScheduledTripEntity trip, LocalDate today) {
        return tripCancellationRepository.existsById(new TripCancellationId(trip.getId(), today));
    }

    private static LocalDate parseServiceDate(String rawDate, LocalDate today) {
        if (rawDate == null || rawDate.trim().isEmpty()) {
            return today;
        }
        LocalDate parsed;
        try {
            parsed = LocalDate.parse(rawDate.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Data di servizio non valida (atteso YYYY-MM-DD): " + rawDate);
        }
        if (parsed.isBefore(today)) {
            throw new IllegalArgumentException("Impossibile operare su una data passata: " + parsed);
        }
        return parsed;
    }

    private ScheduledTripDto toTripDto(ScheduledTripEntity entity,
                                       Map<String, String> cancelledDates,
                                       LocalDate today) {
        Map<String, String> safeDates = (cancelledDates == null || cancelledDates.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(cancelledDates));
        String todayIso = today.toString();
        TripStatus effectiveStatus = entity.getStatus();
        String effectiveReason = entity.getCancellationReason();
        if (safeDates.containsKey(todayIso)) {
            effectiveStatus = TripStatus.CANCELLED;
            effectiveReason = safeDates.get(todayIso);
        } else if (effectiveStatus == TripStatus.CANCELLED) {
            // Cambio giorno rispetto a una cancellazione precedente: oggi torna programmata
            effectiveStatus = TripStatus.SCHEDULED;
            effectiveReason = "";
        }
        return new ScheduledTripDto(
                entity.getId(),
                entity.getLineId(),
                entity.getDepartureMinute(),
                entity.getServiceDays(),
                effectiveStatus,
                entity.getDelayMinutes(),
                effectiveReason,
                entity.getLiveCrowdingLevel(),
                safeDates);
    }

    private VehiclePositionDto toVehicleDto(VehiclePositionEntity entity) {
        return new VehiclePositionDto(
                entity.getTripId(),
                entity.getLineId(),
                entity.getLatitude(),
                entity.getLongitude(),
                (float) entity.getBearing(),
                entity.getTimestampMillis());
    }

    private List<ServiceAlertDto> filterActiveAlerts(
            List<ServiceAlertEntity> rawAlerts,
            Map<String, TripStatus> todayStatusByTrip) {
        Set<String> seenDelayScopes = new HashSet<>();
        Set<String> seenCancelledScopes = new HashSet<>();
        Set<String> seenNonDelayKeys = new HashSet<>();
        List<ServiceAlertDto> result = new ArrayList<>(rawAlerts.size());

        for (ServiceAlertEntity alert : rawAlerts) {
            String tripId = alert.getTripId();
            boolean cancellation = alert.getId() != null && alert.getId().startsWith("cancel-");
            if (tripId != null) {
                TripStatus status = todayStatusByTrip.get(tripId);
                if (status != null) {
                    if (cancellation) {
                        if (status != TripStatus.CANCELLED) {
                            continue;
                        }
                    } else if (status != TripStatus.ACTIVE && status != TripStatus.DELAYED) {
                        continue;
                    }
                }
            }

            if (cancellation) {
                String scope = tripId != null ? "trip:" + tripId : "line:" + alert.getLineId();
                if (!seenCancelledScopes.add(scope)) {
                    continue;
                }
                result.add(toAlertDto(alert));
                continue;
            }

            if (alert.getDelayMinutes() > 0) {
                String delayScope = tripId != null ? "trip:" + tripId : "line:" + alert.getLineId();
                if (!seenDelayScopes.add(delayScope)) {
                    continue;
                }
                result.add(toAlertDto(alert));
                continue;
            }

            String nonDelayKey = (tripId != null ? "trip:" + tripId : "line:" + alert.getLineId())
                    + "|" + alert.getMessage().toLowerCase();
            if (!seenNonDelayKeys.add(nonDelayKey)) {
                continue;
            }
            result.add(toAlertDto(alert));
        }
        return result;
    }

    private ServiceAlertDto toAlertDto(ServiceAlertEntity entity) {
        return new ServiceAlertDto(
                entity.getId(),
                entity.getLineId(),
                entity.getTripId(),
                entity.getMessage(),
                entity.getDelayMinutes(),
                entity.getCreatedAtMillis());
    }

    private CrowdingReportDto toCrowdingReportDto(CrowdingReportEntity entity) {
        return new CrowdingReportDto(
                entity.getId(),
                entity.getTripId(),
                entity.getLineId(),
                entity.getMinuteOfDay(),
                entity.getLevel(),
                entity.getNote());
    }

    private String serializePath(List<GeoPointDto> path) {
        try {
            return objectMapper.writeValueAsString(path);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Errore serializzazione tracciato stradale", e);
        }
    }

    private List<GeoPointDto> deserializePath(String json) {
        try {
            return objectMapper.readValue(json, GEO_PATH_TYPE);
        } catch (JsonProcessingException e) {
            log.warn("Impossibile deserializzare roadPathJson: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private static String liveCrowdingLabel(CrowdingLevel level) {
        return switch (level) {
            case LOW -> "Poco affollato";
            case MEDIUM -> "Mediamente affollato";
            case HIGH -> "Molto affollato";
        };
    }

    private static String formatMinute(int minuteOfDay) {
        return String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }
}
