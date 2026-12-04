package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Avviso di servizio (ritardo, traffico, cancellazione) su una linea o corsa specifica.
 */
@Entity
@Table(name = "service_alerts")
public class ServiceAlertEntity {

    @Id
    @Column(name = "id", length = 64, nullable = false)
    private String id;

    @Column(name = "line_id", length = 32, nullable = false)
    private String lineId;

    @Column(name = "trip_id", length = 64)
    private String tripId;

    @Column(name = "message", length = 255, nullable = false)
    private String message;

    @Column(name = "delay_minutes", nullable = false)
    private int delayMinutes;

    @Column(name = "created_at_millis", nullable = false)
    private long createdAtMillis;

    @Column(name = "expires_at_millis", nullable = false)
    private long expiresAtMillis;

    protected ServiceAlertEntity() {
    }

    public ServiceAlertEntity(String id, String lineId, String tripId, String message,
                              int delayMinutes, long createdAtMillis, long expiresAtMillis) {
        this.id = id;
        this.lineId = lineId;
        this.tripId = tripId;
        this.message = message;
        this.delayMinutes = delayMinutes;
        this.createdAtMillis = createdAtMillis;
        this.expiresAtMillis = expiresAtMillis;
    }

    public String getId() {
        return id;
    }

    public String getLineId() {
        return lineId;
    }

    public String getTripId() {
        return tripId;
    }

    public String getMessage() {
        return message;
    }

    public int getDelayMinutes() {
        return delayMinutes;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public long getExpiresAtMillis() {
        return expiresAtMillis;
    }
}
