-- US04 (SCRUM-92, BR7), «proposta»: only the scooter's lock ends a use, and losing its signal does too.
-- The hub where the scooter last said it was locked, by the id the fleet's telemetry gives to it. A use keeps
-- the one it started at and ends when the scooter is locked there again: no position, and no id to configure.
ALTER TABLE scooters ADD COLUMN docked_at VARCHAR(64);
ALTER TABLE uses ADD COLUMN pick_up_dock VARCHAR(64);
-- The scooter was unlocked since the pick-up.
ALTER TABLE uses ADD COLUMN left_hub BOOLEAN NOT NULL DEFAULT FALSE;
-- The last time the server got a reading of the scooter; the pick-up while there was none.
ALTER TABLE uses ADD COLUMN last_signal_at TIMESTAMPTZ;
-- The use ended because the scooter stopped sending its signal.
ALTER TABLE uses ADD COLUMN signal_lost BOOLEAN NOT NULL DEFAULT FALSE;

-- What V20 already knew. The uses in progress count their signal from now, so none ends because of the update.
UPDATE scooters s SET docked_at = h.fleet_hub_id FROM hubs h WHERE h.id = s.hub_id;
UPDATE uses u SET pick_up_dock = h.fleet_hub_id, left_hub = u.last_away_at IS NOT NULL, last_signal_at = now()
FROM hubs h WHERE h.id = u.hub_id AND u.ended_at IS NULL;

-- A use has its own hub now, and a reading is no longer compared with the hub's position.
ALTER TABLE uses DROP COLUMN last_away_at;
ALTER TABLE hubs DROP COLUMN fleet_hub_id;

-- Only the uses in progress are looked up by their last signal.
CREATE INDEX uses_active_last_signal ON uses (last_signal_at) WHERE ended_at IS NULL;
