-- US12 (decided with Pedro, «proposta»): a resident who does not return the scooter. From 48 h late the
-- franchisee declares it lost: the use ends (uses.lost_at) and a loss fine is charged (payments.kind
-- LOSS). Returned intact within 7 days, the franchisee may waive it (payments.status REFUNDED).
-- V18 because V17 is the live map and alerts (US12).
ALTER TABLE uses ADD COLUMN lost_at TIMESTAMPTZ;
ALTER TABLE uses ADD CONSTRAINT uses_lost_ends_the_use CHECK (lost_at IS NULL OR (ended_at IS NOT NULL AND lost_at = ended_at));

ALTER TABLE payments DROP CONSTRAINT payments_kind_check;
ALTER TABLE payments ADD CONSTRAINT payments_kind_check CHECK (kind IN ('USE', 'FINE', 'LOSS'));
ALTER TABLE payments DROP CONSTRAINT payments_status_check;
ALTER TABLE payments ADD CONSTRAINT payments_status_check CHECK (status IN ('PAID', 'DECLINED', 'REFUNDED'));
