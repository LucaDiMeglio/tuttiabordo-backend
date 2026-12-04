package com.example.tuttiabordo.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Linea autobus orientata (es. "17A", "17R") con tracciato stradale serializzato in JSON.
 */
@Entity
@Table(name = "bus_lines")
public class BusLineEntity {

    @Id
    @Column(name = "id", length = 32, nullable = false)
    private String id;

    @Column(name = "code", length = 16, nullable = false)
    private String code;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Column(name = "color_hex", length = 16, nullable = false)
    private String colorHex;

    @Column(name = "average_speed_kmh", nullable = false)
    private double averageSpeedKmh;

    @Column(name = "road_path_json", columnDefinition = "TEXT", nullable = false)
    private String roadPathJson;

    protected BusLineEntity() {
    }

    public BusLineEntity(String id, String code, String name, String colorHex,
                         double averageSpeedKmh, String roadPathJson) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.colorHex = colorHex;
        this.averageSpeedKmh = averageSpeedKmh;
        this.roadPathJson = roadPathJson;
    }

    public String getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getColorHex() {
        return colorHex;
    }

    public double getAverageSpeedKmh() {
        return averageSpeedKmh;
    }

    public String getRoadPathJson() {
        return roadPathJson;
    }

    public void setRoadPathJson(String roadPathJson) {
        this.roadPathJson = roadPathJson;
    }
}
