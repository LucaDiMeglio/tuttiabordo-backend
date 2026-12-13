package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * Cancellazione puntuale di una corsa in una specifica data di servizio ({@link LocalDate}).
 */
@Entity
@Table(name = "trip_cancellations")
public class TripCancellationEntity {

    @EmbeddedId
    private TripCancellationId id;

    @Column(name = "reason", length = 255, nullable = false)
    private String reason;

    @Column(name = "created_at_millis", nullable = false)
    private long createdAtMillis;

    protected TripCancellationEntity() {
    }

    public TripCancellationEntity(String tripId, LocalDate serviceDate, String reason, long createdAtMillis) {
        this.id = new TripCancellationId(tripId, serviceDate);
        this.reason = reason == null ? "" : reason;
        this.createdAtMillis = createdAtMillis;
    }

    public TripCancellationId getId() {
        return id;
    }

    public String getTripId() {
        return id.getTripId();
    }

    public LocalDate getServiceDate() {
        return id.getServiceDate();
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason == null ? "" : reason;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public void setCreatedAtMillis(long createdAtMillis) {
        this.createdAtMillis = createdAtMillis;
    }
}
