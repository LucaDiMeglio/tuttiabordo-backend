package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Report storico di affollamento registrato dall'autista a fine corsa.
 */
@Entity
@Table(name = "crowding_reports")
public class CrowdingReportEntity {

    @Id
    @Column(name = "id", length = 64, nullable = false)
    private String id;

    @Column(name = "trip_id", length = 64, nullable = false)
    private String tripId;

    @Column(name = "line_id", length = 32, nullable = false)
    private String lineId;

    @Column(name = "minute_of_day", nullable = false)
    private int minuteOfDay;

    @Enumerated(EnumType.STRING)
    @Column(name = "crowding_level", length = 16, nullable = false)
    private CrowdingLevel level;

    @Column(name = "note", length = 255, nullable = false)
    private String note;

    @Column(name = "created_at_millis", nullable = false)
    private long createdAtMillis;

    protected CrowdingReportEntity() {
    }

    public CrowdingReportEntity(String id, String tripId, String lineId, int minuteOfDay,
                                CrowdingLevel level, String note, long createdAtMillis) {
        this.id = id;
        this.tripId = tripId;
        this.lineId = lineId;
        this.minuteOfDay = minuteOfDay;
        this.level = level;
        this.note = note == null ? "" : note;
        this.createdAtMillis = createdAtMillis;
    }

    public String getId() {
        return id;
    }

    public String getTripId() {
        return tripId;
    }

    public String getLineId() {
        return lineId;
    }

    public int getMinuteOfDay() {
        return minuteOfDay;
    }

    public CrowdingLevel getLevel() {
        return level;
    }

    public String getNote() {
        return note;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }
}
