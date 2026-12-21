-- US04 (SCRUM-92, BR7): locking the scooter at its pick-up hub ends the use.
-- The last time the server got a reading of the scooter away from that hub, during the use. Null while it
-- has not left the hub, or if it sends no signal.
ALTER TABLE uses ADD COLUMN last_away_at TIMESTAMPTZ;

-- The id the fleet's telemetry gives to the hub, learned from a scooter parked there. It confirms at which
-- hub a scooter is locked even when its position is wrong (a garage). Null until a scooter reports it.
ALTER TABLE hubs ADD COLUMN fleet_hub_id VARCHAR(64);
