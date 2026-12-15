CREATE UNIQUE INDEX uq_refunds_payment_id_active
    ON refunds (payment_id)
    WHERE status IN ('PENDING', 'APPROVED', 'SUCCEEDED');
