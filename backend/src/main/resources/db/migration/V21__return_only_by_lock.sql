-- US04 (SCRUM-92, BR7), «proposta»: only the scooter's lock ends a use, and losing its signal does too.
-- The hub where the scooter last said it was locked, by the id the fleet's telemetry gives to it. A use keeps
-- the one it started at and ends when the scooter is locked there again: no position, and no id to configure.
ALTER TABLE scooters ADD COLUMN docked_at VARCHAR(64);
-- The hub it was locked at when it was transferred: a late reading may still name it.
ALTER TABLE scooters ADD COLUMN moved_from_dock VARCHAR(64);
ALTER TABLE uses ADD COLUMN pick_up_dock VARCHAR(64);
-- The scooter was unlocked since the pick-up.
ALTER TABLE uses ADD COLUMN left_hub BOOLEAN NOT NULL DEFAULT FALSE;
-- The last time the server got a reading of the scooter; the pick-up while there was none.
ALTER TABLE uses ADD COLUMN last_signal_at TIMESTAMPTZ;
-- The use ended because the scooter stopped sending its signal.
ALTER TABLE uses ADD COLUMN signal_lost BOOLEAN NOT NULL DEFAULT FALSE;

-- The hubs are learned again from the next readings, because the fleet may give them other ids now. A use in
-- progress keeps whether the scooter left, and counts its signal from now, so the update ends none.
UPDATE uses SET left_hub = last_away_at IS NOT NULL, last_signal_at = now() WHERE ended_at IS NULL;

-- uses.last_away_at and hubs.fleet_hub_id (V20) are not used any more. They stay for now, so the version before
-- this one still starts on this database if the VM has to go back to it; a later migration can drop them.

-- Only the uses in progress are looked up by their last signal.
CREATE INDEX uses_active_last_signal ON uses (last_signal_at) WHERE ended_at IS NULL;
