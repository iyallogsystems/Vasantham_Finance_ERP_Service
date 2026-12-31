-- Interest given back when part of the principal is repaid (interest is collected in advance).
ALTER TABLE loan_receipt
    ADD COLUMN interest_refund   numeric(15,2) NOT NULL DEFAULT 0 CHECK (interest_refund >= 0),
    ADD COLUMN refund_voucher_id bigint UNIQUE REFERENCES voucher (id),
    ADD CONSTRAINT ck_loan_receipt_refund_voucher CHECK ((interest_refund > 0) = (refund_voucher_id IS NOT NULL));
