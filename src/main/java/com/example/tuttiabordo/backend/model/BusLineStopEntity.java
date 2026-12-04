package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Associazione ordinata tra linea, fermata e offset programmato in minuti dal capolinea.
 */
@Entity
@Table(name = "bus_line_stops")
public class BusLineStopEntity {

    @EmbeddedId
    private BusLineStopId id;

    @Column(name = "stop_id", length = 32, nullable = false)
    private String stopId;

    @Column(name = "offset_minutes", nullable = false)
    private int offsetMinutes;

    protected BusLineStopEntity() {
    }

    public BusLineStopEntity(String lineId, int stopOrder, String stopId, int offsetMinutes) {
        this.id = new BusLineStopId(lineId, stopOrder);
        this.stopId = stopId;
        this.offsetMinutes = offsetMinutes;
    }

    public BusLineStopId getId() {
        return id;
    }

    public String getLineId() {
        return id.getLineId();
    }

    public int getStopOrder() {
        return id.getStopOrder();
    }

    public String getStopId() {
        return stopId;
    }

    public int getOffsetMinutes() {
        return offsetMinutes;
    }
}
