-- US09 (UC6): the days of the week a hub opens, as a 7-bit mask (Monday = 1 ... Sunday = 64, all = 127).
ALTER TABLE hubs ADD COLUMN open_days SMALLINT NOT NULL DEFAULT 127 CHECK (open_days BETWEEN 1 AND 127);

-- UC6: a use in progress is warned when the hub's new hours close it before the expected end.
ALTER TABLE uses ADD COLUMN hub_closes_before_expected_end BOOLEAN NOT NULL DEFAULT FALSE;
