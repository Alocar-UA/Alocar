-- SCRUM-362 (BR9): telemetry sent by the scooters through the MQTT broker, one reading every 5 s.
-- telemetry_readings keeps the history (the route of a scooter, US12) for a limited time
-- (alocar.telemetry.retention); scooter_positions keeps only the last position of each scooter, so the
-- map does not search the history, and it is separate from scooters so that a reading never touches
-- the scooter's optimistic lock (pick-ups and returns).
-- V16 because V12 is US15, V13 and V14 are the login (SCRUM-361) and V15 is US13.
CREATE TABLE telemetry_readings (
    id          BIGSERIAL PRIMARY KEY,
    scooter_id  BIGINT           NOT NULL REFERENCES scooters (id),
    recorded_at TIMESTAMPTZ      NOT NULL,
    latitude    DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude   DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    speed_kmh   DOUBLE PRECISION CHECK (speed_kmh >= 0),
    received_at TIMESTAMPTZ      NOT NULL
);

CREATE INDEX telemetry_readings_scooter_recorded_at ON telemetry_readings (scooter_id, recorded_at);
CREATE INDEX telemetry_readings_recorded_at ON telemetry_readings (recorded_at);

CREATE TABLE scooter_positions (
    scooter_id  BIGINT PRIMARY KEY REFERENCES scooters (id),
    latitude    DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude   DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    speed_kmh   DOUBLE PRECISION CHECK (speed_kmh >= 0),
    recorded_at TIMESTAMPTZ      NOT NULL
);
