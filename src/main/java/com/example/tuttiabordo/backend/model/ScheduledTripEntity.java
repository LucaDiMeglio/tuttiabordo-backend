package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Corsa programmata di una linea con stato operativo live, ritardo, affollamento in diretta
 * e riferimento all'eventuale autista che la sta attualmente guidando.
 */
@Entity
@Table(name = "scheduled_trips")
public class ScheduledTripEntity {

    @Id
    @Column(name = "id", length = 64, nullable = false)
    private String id;

    @Column(name = "line_id", length = 32, nullable = false)
    private String lineId;

    @Column(name = "departure_minute", nullable = false)
    private int departureMinute;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_days", length = 32, nullable = false)
    private ServiceDays serviceDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private TripStatus status;

    @Column(name = "delay_minutes", nullable = false)
    private int delayMinutes;

    @Column(name = "cancellation_reason", length = 255, nullable = false)
    private String cancellationReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "live_crowding_level", length = 16)
    private CrowdingLevel liveCrowdingLevel;

    @Column(name = "active_driver_id", length = 64)
    private String activeDriverId;

    @Column(name = "updated_at_millis", nullable = false)
    private long updatedAtMillis;

    protected ScheduledTripEntity() {
    }

    public ScheduledTripEntity(String id, String lineId, int departureMinute, ServiceDays serviceDays,
                               TripStatus status, int delayMinutes, String cancellationReason,
                               CrowdingLevel liveCrowdingLevel, String activeDriverId, long updatedAtMillis) {
        this.id = id;
        this.lineId = lineId;
        this.departureMinute = departureMinute;
        this.serviceDays = serviceDays;
        this.status = status;
        this.delayMinutes = delayMinutes;
        this.cancellationReason = cancellationReason == null ? "" : cancellationReason;
        this.liveCrowdingLevel = liveCrowdingLevel;
        this.activeDriverId = activeDriverId;
        this.updatedAtMillis = updatedAtMillis;
    }

    public String getId() {
        return id;
    }

    public String getLineId() {
        return lineId;
    }

    public int getDepartureMinute() {
        return departureMinute;
    }

    public ServiceDays getServiceDays() {
        return serviceDays;
    }

    public TripStatus getStatus() {
        return status;
    }

    public void setStatus(TripStatus status) {
        this.status = status;
    }

    public int getDelayMinutes() {
        return delayMinutes;
    }

    public void setDelayMinutes(int delayMinutes) {
        this.delayMinutes = delayMinutes;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason == null ? "" : cancellationReason;
    }

    public CrowdingLevel getLiveCrowdingLevel() {
        return liveCrowdingLevel;
    }

    public void setLiveCrowdingLevel(CrowdingLevel liveCrowdingLevel) {
        this.liveCrowdingLevel = liveCrowdingLevel;
    }

    public String getActiveDriverId() {
        return activeDriverId;
    }

    public void setActiveDriverId(String activeDriverId) {
        this.activeDriverId = activeDriverId;
    }

    public long getUpdatedAtMillis() {
        return updatedAtMillis;
    }

    public void setUpdatedAtMillis(long updatedAtMillis) {
        this.updatedAtMillis = updatedAtMillis;
    }
}
