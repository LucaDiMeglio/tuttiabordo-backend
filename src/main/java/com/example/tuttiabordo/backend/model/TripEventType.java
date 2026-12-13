package com.example.tuttiabordo.backend.model;

/**
 * Tipologia di evento discreto notificato via SSE ai passeggeri.
 */
public enum TripEventType {
    STARTED,
    DELAYED,
    SERVICE_ALERT,
    CANCELLED,
    RESTORED,
    CROWDING_UPDATED
}
