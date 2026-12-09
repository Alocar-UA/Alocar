-- US12 (decided with Pedro, «proposta»): a loss fine the resident could not pay stays owed (DECLINED).
-- If the scooter comes back intact within 7 days, the franchisee cancels that debt (payments.status
-- WAIVED); a paid loss fine is refunded (REFUNDED, V18).
ALTER TABLE payments DROP CONSTRAINT payments_status_check;
ALTER TABLE payments ADD CONSTRAINT payments_status_check CHECK (status IN ('PAID', 'DECLINED', 'REFUNDED', 'WAIVED'));
