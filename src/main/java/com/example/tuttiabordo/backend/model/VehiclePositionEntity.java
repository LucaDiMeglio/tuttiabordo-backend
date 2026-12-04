package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Ultima posizione GPS live trasmessa per una corsa attiva (1 riga per corsa in movimento).
 */
@Entity
@Table(name = "vehicle_positions")
public class VehiclePositionEntity {

    @Id
    @Column(name = "trip_id", length = 64, nullable = false)
    private String tripId;

    @Column(name = "line_id", length = 32, nullable = false)
    private String lineId;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    @Column(name = "bearing", nullable = false)
    private double bearing;

    @Column(name = "timestamp_millis", nullable = false)
    private long timestampMillis;

    protected VehiclePositionEntity() {
    }

    public VehiclePositionEntity(String tripId, String lineId, double latitude, double longitude,
                                 double bearing, long timestampMillis) {
        this.tripId = tripId;
        this.lineId = lineId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.bearing = bearing;
        this.timestampMillis = timestampMillis;
    }

    public String getTripId() {
        return tripId;
    }

    public String getLineId() {
        return lineId;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public double getBearing() {
        return bearing;
    }

    public long getTimestampMillis() {
        return timestampMillis;
    }

    public void update(double latitude, double longitude, double bearing, long timestampMillis) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.bearing = bearing;
        this.timestampMillis = timestampMillis;
    }
}
