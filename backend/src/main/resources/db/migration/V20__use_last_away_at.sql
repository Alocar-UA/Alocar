-- US04 (SCRUM-92, BR7): the last time during the use that the scooter reported it was not locked at its
-- pick-up hub. Null while it has not left the hub, or if it sends no signal. Once it is set, a reading of
-- the scooter locked at that hub ends the use.
ALTER TABLE uses ADD COLUMN last_away_at TIMESTAMPTZ;
