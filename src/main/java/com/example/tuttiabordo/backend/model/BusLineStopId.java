package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

/**
 * Chiave primaria composta della relazione ordinata linea → fermata.
 */
@Embeddable
public class BusLineStopId implements Serializable {

    @Column(name = "line_id", length = 32, nullable = false)
    private String lineId;

    @Column(name = "stop_order", nullable = false)
    private int stopOrder;

    protected BusLineStopId() {
    }

    public BusLineStopId(String lineId, int stopOrder) {
        this.lineId = lineId;
        this.stopOrder = stopOrder;
    }

    public String getLineId() {
        return lineId;
    }

    public int getStopOrder() {
        return stopOrder;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BusLineStopId that)) {
            return false;
        }
        return stopOrder == that.stopOrder && Objects.equals(lineId, that.lineId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(lineId, stopOrder);
    }
}
