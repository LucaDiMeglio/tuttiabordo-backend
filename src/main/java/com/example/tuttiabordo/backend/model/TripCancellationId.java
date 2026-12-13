package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Chiave primaria composta {@code (trip_id, service_date)} per le cancellazioni puntuali per data.
 */
@Embeddable
public class TripCancellationId implements Serializable {

    @Column(name = "trip_id", length = 64, nullable = false)
    private String tripId;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    protected TripCancellationId() {
    }

    public TripCancellationId(String tripId, LocalDate serviceDate) {
        this.tripId = tripId;
        this.serviceDate = serviceDate;
    }

    public String getTripId() {
        return tripId;
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TripCancellationId that)) {
            return false;
        }
        return Objects.equals(tripId, that.tripId)
                && Objects.equals(serviceDate, that.serviceDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tripId, serviceDate);
    }
}
