-- US13 (UC9): the maintenance ticket opened by a fault report (US07, UC5). It has a deadline and is
-- open until the technician closes it; while open, its scooter stays in maintenance (BR11).
-- Before US13 the tickets of US07 were kept in memory only, so there is nothing to move here.
-- V15 because V12 is US15 (subfleet indicators) and V13 and V14 are the login (SCRUM-361, BR12).
CREATE TABLE maintenance_tickets (
    id          BIGSERIAL PRIMARY KEY,
    scooter_id  BIGINT       NOT NULL REFERENCES scooters (id),
    description VARCHAR(500) NOT NULL,
    opened_at   TIMESTAMPTZ  NOT NULL,
    deadline    TIMESTAMPTZ  NOT NULL,
    closed_at   TIMESTAMPTZ,
    CHECK (deadline > opened_at),
    CHECK (closed_at IS NULL OR closed_at >= opened_at)
);

-- At most one open ticket per scooter: a second report finds the scooter already in maintenance.
CREATE UNIQUE INDEX maintenance_tickets_one_open_per_scooter
    ON maintenance_tickets (scooter_id) WHERE closed_at IS NULL;

-- Representative data: the seeded scooters already in maintenance (TR-003) get their ticket, so the
-- technician can close it. The deadline follows alocar.maintenance.ticket-deadline (48 h).
INSERT INTO maintenance_tickets (scooter_id, description, opened_at, deadline)
SELECT id, 'Avaria registada antes dos tickets de manutenção', now(), now() + INTERVAL '48 hours'
FROM scooters
WHERE status = 'MAINTENANCE';
