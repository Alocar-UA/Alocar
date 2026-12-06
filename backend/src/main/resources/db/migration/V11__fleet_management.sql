-- US11 (UC8): a hub name is unique within its franchise (checked when the hub is registered), not
-- across the whole network.
ALTER TABLE hubs DROP CONSTRAINT hubs_name_key;

-- US11: every transfer of a scooter between hubs of the same franchise (BR1) is kept.
CREATE TABLE scooter_transfers (
    id             BIGSERIAL PRIMARY KEY,
    scooter_id     BIGINT      NOT NULL REFERENCES scooters (id),
    from_hub_id    BIGINT      NOT NULL REFERENCES hubs (id),
    to_hub_id      BIGINT      NOT NULL REFERENCES hubs (id),
    transferred_at TIMESTAMPTZ NOT NULL,
    CHECK (from_hub_id <> to_hub_id)
);

CREATE INDEX scooter_transfers_scooter_transferred_at ON scooter_transfers (scooter_id, transferred_at DESC);

-- US11: codes of the scooters the franchisee registers (TR-007, TR-008, ...); the seed has TR-001 to TR-006.
CREATE SEQUENCE scooter_code_seq START 7;

-- Representative synthetic data (fictional places): a second residence in Vale da Ria and a second
-- city with one residence, so BR1 can be tried. They have no hubs yet: the franchisee registers them.
INSERT INTO subfleets (franchise_id, name, join_token)
SELECT id, 'Condomínio Jardim do Rio', gen_random_uuid()::text FROM franchises WHERE city = 'Vale da Ria';

INSERT INTO franchises (city) VALUES ('Porto Sereno');

INSERT INTO subfleets (franchise_id, name, join_token)
SELECT id, 'Residência Farol Azul', gen_random_uuid()::text FROM franchises WHERE city = 'Porto Sereno';
