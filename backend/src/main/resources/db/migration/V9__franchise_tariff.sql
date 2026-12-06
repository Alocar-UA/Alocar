-- US14: rate per minute (BR4) and fine per late minute (BR8) of each franchise, in euro cents.
-- NULL on both: the franchise uses the network tariff (alocar.pricing.*).
ALTER TABLE franchises ADD COLUMN rate_per_minute_cents BIGINT;
ALTER TABLE franchises ADD COLUMN fine_per_late_minute_cents BIGINT;
ALTER TABLE franchises ADD CONSTRAINT franchises_rates_check CHECK (
    (rate_per_minute_cents IS NULL AND fine_per_late_minute_cents IS NULL)
    OR (rate_per_minute_cents IS NOT NULL AND rate_per_minute_cents BETWEEN 0 AND 10000
        AND fine_per_late_minute_cents IS NOT NULL AND fine_per_late_minute_cents BETWEEN 0 AND 10000)
);

-- The fine rate a use started with. NULL on uses from before this migration (network tariff).
ALTER TABLE uses ADD COLUMN fine_per_late_minute_cents BIGINT CHECK (fine_per_late_minute_cents >= 0);
