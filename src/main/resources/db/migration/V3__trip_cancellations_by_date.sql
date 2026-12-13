-- Cancellazioni per singola data di servizio: una corsa cancellata oggi resta attiva nei giorni successivi
-- e può essere cancellata preventivamente per date future o ripristinata senza perdere lo storico.

CREATE TABLE IF NOT EXISTS trip_cancellations (
    trip_id VARCHAR(64) NOT NULL,
    service_date DATE NOT NULL,
    reason VARCHAR(255) NOT NULL,
    created_at_millis BIGINT NOT NULL,
    PRIMARY KEY (trip_id, service_date),
    CONSTRAINT fk_trip_cancel_trip FOREIGN KEY (trip_id) REFERENCES scheduled_trips (id)
);

CREATE INDEX idx_trip_cancellations_date ON trip_cancellations (service_date);
