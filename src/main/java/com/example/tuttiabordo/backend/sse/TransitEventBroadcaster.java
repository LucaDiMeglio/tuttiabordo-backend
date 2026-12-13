package com.example.tuttiabordo.backend.sse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registro thread-safe dei client Passeggero connessi via Server-Sent Events (SSE).
 * <p>
 * Concorrenza: utilizza {@link CopyOnWriteArrayList} perché le letture (iterazioni di broadcast
 * ad ogni aggiornamento GPS/corsa) sono molto più frequenti di aggiunte e rimozioni di client,
 * evitando {@code ConcurrentModificationException} anche se un client si disconnette durante un invio.
 * <p>
 * Resilienza cloud: un heartbeat periodico ogni 15 secondi impedisce al load balancer di Azure
 * (idle timeout ~230s) e ai NAT degli operatori mobili di chiudere silenziosamente lo stream TCP.
 */
@Component
public class TransitEventBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(TransitEventBroadcaster.class);

    public static final String EVENT_CONNECTED = "CONNECTED";
    public static final String EVENT_HEARTBEAT = "HEARTBEAT";
    public static final String EVENT_VEHICLE_UPDATED = "VEHICLE_UPDATED";
    public static final String EVENT_VEHICLE_REMOVED = "VEHICLE_REMOVED";
    public static final String EVENT_TRIP_UPDATED = "TRIP_UPDATED";
    public static final String EVENT_ALERT_PUBLISHED = "ALERT_PUBLISHED";
    public static final String EVENT_CROWDING_REPORT_ADDED = "CROWDING_REPORT_ADDED";
    public static final String EVENT_LINE_PATH_UPDATED = "LINE_PATH_UPDATED";
    public static final String EVENT_TRIP_EVENT = "TRIP_EVENT";

    private final CopyOnWriteArrayList<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    /**
     * Registra un nuovo client SSE con timeout illimitato lato server ({@code 0L}),
     * delegando il rilevamento delle disconnessioni ai callback di Tomcat e all'heartbeat.
     */
    public SseEmitter register() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);

        // Garantisce la rimozione dell'emitter dal registro in qualsiasi scenario di chiusura
        Runnable cleanup = () -> emitters.remove(emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            // Evento immediato: forza il flush degli header HTTP attraverso il reverse proxy
            // e conferma al client Android che lo stream è operativo
            emitter.send(SseEmitter.event()
                    .name(EVENT_CONNECTED)
                    .data(Map.of("serverTimeMillis", System.currentTimeMillis()), MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    /**
     * Invia un evento JSON tipizzato a tutti i passeggeri attualmente connessi.
     * Eventuali emitter con socket chiuso vengono rimossi al volo senza interrompere l'invio agli altri.
     */
    public void broadcast(String eventName, Object payload) {
        if (emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                // Client disconnesso o emitter già completato: rimozione sicura grazie a CopyOnWriteArrayList
                log.debug("Rimozione client SSE disconnesso durante evento {}: {}", eventName, e.getMessage());
                emitters.remove(emitter);
            }
        }
    }

    /**
     * Heartbeat periodico ogni 15 secondi: mantiene vive le connessioni dietro proxy/NAT mobili
     * e funge da pulizia attiva dei client disconnessi in modo anomalo.
     */
    @Scheduled(fixedRate = 15_000L)
    public void sendHeartbeat() {
        if (emitters.isEmpty()) {
            return;
        }
        broadcast(EVENT_HEARTBEAT, Map.of("timestampMillis", System.currentTimeMillis()));
    }

    public int getActiveClientCount() {
        return emitters.size();
    }
}
