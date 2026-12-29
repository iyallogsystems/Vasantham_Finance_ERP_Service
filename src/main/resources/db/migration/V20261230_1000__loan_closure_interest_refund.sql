-- Interest given back when a loan is closed (interest is collected in advance).
ALTER TABLE loan_closure
    ADD COLUMN interest_refund   numeric(15,2) NOT NULL DEFAULT 0 CHECK (interest_refund >= 0),
    ADD COLUMN refund_voucher_id bigint UNIQUE REFERENCES voucher (id),
    ADD CONSTRAINT ck_loan_closure_refund_voucher CHECK (interest_refund > 0 OR refund_voucher_id IS NULL);
