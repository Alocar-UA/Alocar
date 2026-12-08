-- US16: one franchise per city, whatever the case ("Vale da Ria" and "vale da ria" are the same city).
-- The expression index replaces the case-sensitive constraint of V8, which it makes redundant.
CREATE UNIQUE INDEX franchises_city_lower_key ON franchises (lower(city));
ALTER TABLE franchises DROP CONSTRAINT franchises_city_key;
