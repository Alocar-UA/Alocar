-- US15 (UC7): pick-ups refused because the chosen scooter was no longer available (in use or in
-- maintenance), counted per subfleet as "pedidos recusados por falta de trotinetes". Only the hub and
-- the time are kept: the indicator does not need to know who asked.
CREATE TABLE pick_up_refusals (
    id         BIGSERIAL PRIMARY KEY,
    hub_id     BIGINT      NOT NULL REFERENCES hubs (id),
    refused_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX pick_up_refusals_hub_refused_at ON pick_up_refusals (hub_id, refused_at);
