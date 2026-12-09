-- US12 (BR10, revised): live map and alerts. A hub may have a position on the map (both coordinates or
-- neither); the scooters of a hub with a position raise a theft alert when they are available and seen
-- more than alocar.telemetry.hub-radius-meters away from it. A reading above
-- alocar.telemetry.speeding-threshold-kmh raises a speeding alert. scooters.status is VARCHAR(20)
-- without a CHECK, so the new states POSSIBLE_THEFT and RETIRED need no change there.
-- V17 because V15 is US13 and V16 is the telemetry (SCRUM-362).
ALTER TABLE hubs ADD COLUMN latitude DOUBLE PRECISION CHECK (latitude BETWEEN -90 AND 90);
ALTER TABLE hubs ADD COLUMN longitude DOUBLE PRECISION CHECK (longitude BETWEEN -180 AND 180);
ALTER TABLE hubs ADD CONSTRAINT hubs_location_both_or_neither CHECK ((latitude IS NULL) = (longitude IS NULL));

CREATE TABLE scooter_alerts (
    id         BIGSERIAL PRIMARY KEY,
    scooter_id BIGINT           NOT NULL REFERENCES scooters (id),
    kind       VARCHAR(20)      NOT NULL CHECK (kind IN ('SPEEDING', 'THEFT')),
    status     VARCHAR(20)      NOT NULL
        CHECK (status IN ('OPEN', 'DISMISSED', 'TICKET_OPENED', 'RECOVERED', 'LOST')),
    opened_at  TIMESTAMPTZ      NOT NULL,
    latitude   DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude  DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    speed_kmh  DOUBLE PRECISION CHECK (speed_kmh >= 0),
    closed_at  TIMESTAMPTZ,
    ticket_id  BIGINT REFERENCES maintenance_tickets (id),
    version    BIGINT           NOT NULL DEFAULT 0,
    CHECK ((status = 'OPEN') = (closed_at IS NULL)),
    CHECK (closed_at IS NULL OR closed_at >= opened_at),
    CHECK ((status = 'TICKET_OPENED') = (ticket_id IS NOT NULL))
);

-- At most one open alert of each kind per scooter: a scooter that keeps speeding or stays away does
-- not fill the franchisee's list with repeated alerts.
CREATE UNIQUE INDEX scooter_alerts_one_open_per_kind
    ON scooter_alerts (scooter_id, kind) WHERE status = 'OPEN';
CREATE INDEX scooter_alerts_status ON scooter_alerts (status, opened_at);

-- Representative data: the hubs of «Residencial Quinta das Acácias» at the positions the fleet
-- simulator uses for them (simulator/src/main/resources/scenarios/alocar.yml; fictional, Aveiro).
UPDATE hubs SET latitude = 40.6310, longitude = -8.6590
WHERE name = 'Hub Bloco A' AND subfleet_id = (SELECT min(id) FROM subfleets WHERE name = 'Residencial Quinta das Acácias');
UPDATE hubs SET latitude = 40.6318, longitude = -8.6578
WHERE name = 'Hub Bloco B' AND subfleet_id = (SELECT min(id) FROM subfleets WHERE name = 'Residencial Quinta das Acácias');
UPDATE hubs SET latitude = 40.6304, longitude = -8.6576
WHERE name = 'Hub Garagem Central' AND subfleet_id = (SELECT min(id) FROM subfleets WHERE name = 'Residencial Quinta das Acácias');
