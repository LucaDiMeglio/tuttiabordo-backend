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
 * Trasmette in tempo reale gli eventi operativi (posizioni GPS, cambio stato corse,
 * avvisi di servizio, affollamento) e invia un heartbeat periodico ogni 15 secondi per
 * mantenere vive le connessioni dietro proxy e reti mobili.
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
     * Registra un nuovo client SSE con timeout illimitato lato server (gestito da heartbeat).
     */
    public SseEmitter register() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);

        Runnable cleanup = () -> emitters.remove(emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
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
                log.debug("Rimozione client SSE disconnesso durante evento {}: {}", eventName, e.getMessage());
                emitters.remove(emitter);
            }
        }
    }

    /**
     * Heartbeat periodico ogni 15 secondi per prevenire chiusure silenti da NAT/proxy mobili.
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
