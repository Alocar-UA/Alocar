-- US10: a franchise is one city of the network; each subfleet belongs to one franchise.
CREATE TABLE franchises (
    id   BIGSERIAL PRIMARY KEY,
    city VARCHAR(100) NOT NULL UNIQUE
);

-- Representative data: the existing residence belongs to a fictional city.
INSERT INTO franchises (city) VALUES ('Vale da Ria');

ALTER TABLE subfleets ADD COLUMN franchise_id BIGINT REFERENCES franchises (id);
UPDATE subfleets SET franchise_id = (SELECT id FROM franchises WHERE city = 'Vale da Ria');
ALTER TABLE subfleets ALTER COLUMN franchise_id SET NOT NULL;

-- A subfleet name is unique within its franchise, not across the whole network.
ALTER TABLE subfleets DROP CONSTRAINT subfleets_name_key;
ALTER TABLE subfleets ADD CONSTRAINT subfleets_franchise_name_key UNIQUE (franchise_id, name);
