-- Schema relazionale TuttiABordo (compatibile MySQL 8+ e H2 MODE=MySQL)

CREATE TABLE drivers (
    id VARCHAR(64) NOT NULL,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at_millis BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_drivers_username UNIQUE (username)
);

CREATE TABLE bus_stops (
    id VARCHAR(32) NOT NULL,
    name VARCHAR(160) NOT NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE bus_lines (
    id VARCHAR(32) NOT NULL,
    code VARCHAR(16) NOT NULL,
    name VARCHAR(160) NOT NULL,
    color_hex VARCHAR(16) NOT NULL,
    average_speed_kmh DOUBLE NOT NULL,
    road_path_json TEXT NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE bus_line_stops (
    line_id VARCHAR(32) NOT NULL,
    stop_order INT NOT NULL,
    stop_id VARCHAR(32) NOT NULL,
    offset_minutes INT NOT NULL,
    PRIMARY KEY (line_id, stop_order),
    CONSTRAINT fk_line_stops_line FOREIGN KEY (line_id) REFERENCES bus_lines (id),
    CONSTRAINT fk_line_stops_stop FOREIGN KEY (stop_id) REFERENCES bus_stops (id)
);

CREATE INDEX idx_line_stops_stop ON bus_line_stops (stop_id);

CREATE TABLE scheduled_trips (
    id VARCHAR(64) NOT NULL,
    line_id VARCHAR(32) NOT NULL,
    departure_minute INT NOT NULL,
    service_days VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL,
    delay_minutes INT NOT NULL DEFAULT 0,
    cancellation_reason VARCHAR(255) NOT NULL DEFAULT '',
    live_crowding_level VARCHAR(16),
    active_driver_id VARCHAR(64),
    updated_at_millis BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_trips_line FOREIGN KEY (line_id) REFERENCES bus_lines (id),
    CONSTRAINT fk_trips_driver FOREIGN KEY (active_driver_id) REFERENCES drivers (id)
);

CREATE INDEX idx_trips_line_departure ON scheduled_trips (line_id, departure_minute);

CREATE TABLE vehicle_positions (
    trip_id VARCHAR(64) NOT NULL,
    line_id VARCHAR(32) NOT NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    bearing DOUBLE NOT NULL DEFAULT 0,
    timestamp_millis BIGINT NOT NULL,
    PRIMARY KEY (trip_id),
    CONSTRAINT fk_vehicle_trip FOREIGN KEY (trip_id) REFERENCES scheduled_trips (id),
    CONSTRAINT fk_vehicle_line FOREIGN KEY (line_id) REFERENCES bus_lines (id)
);

CREATE INDEX idx_vehicle_timestamp ON vehicle_positions (timestamp_millis);

CREATE TABLE service_alerts (
    id VARCHAR(64) NOT NULL,
    line_id VARCHAR(32) NOT NULL,
    trip_id VARCHAR(64),
    message VARCHAR(255) NOT NULL,
    delay_minutes INT NOT NULL DEFAULT 0,
    created_at_millis BIGINT NOT NULL,
    expires_at_millis BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_alerts_line FOREIGN KEY (line_id) REFERENCES bus_lines (id),
    CONSTRAINT fk_alerts_trip FOREIGN KEY (trip_id) REFERENCES scheduled_trips (id)
);

CREATE INDEX idx_alerts_expires ON service_alerts (expires_at_millis);

CREATE TABLE crowding_reports (
    id VARCHAR(64) NOT NULL,
    trip_id VARCHAR(64) NOT NULL,
    line_id VARCHAR(32) NOT NULL,
    minute_of_day INT NOT NULL,
    crowding_level VARCHAR(16) NOT NULL,
    note VARCHAR(255) NOT NULL DEFAULT '',
    created_at_millis BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_crowding_line FOREIGN KEY (line_id) REFERENCES bus_lines (id)
);

CREATE INDEX idx_crowding_line_minute ON crowding_reports (line_id, minute_of_day);
