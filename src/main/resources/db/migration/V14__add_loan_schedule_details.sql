-- Harmonogram kredytu z banku: rozbicie raty na kapital / odsetki i saldo po racie
-- oraz dodatkowe dane kredytu. Wszystkie nowe pola opcjonalne - stare kredyty bez zmian.
ALTER TABLE finance_loan_installment
    ADD COLUMN principal_amount DECIMAL(12, 2) NULL,
    ADD COLUMN interest_amount  DECIMAL(12, 2) NULL,
    ADD COLUMN balance_after    DECIMAL(12, 2) NULL;

ALTER TABLE finance_loan
    ADD COLUMN interest_rate      DECIMAL(6, 3)  NULL,
    ADD COLUMN interest_rate_type VARCHAR(10)    NULL,
    ADD COLUMN rrso               DECIMAL(6, 3)  NULL,
    ADD COLUMN disbursement_date  DATE           NULL,
    ADD COLUMN insurance_cost     DECIMAL(12, 2) NULL,
    ADD COLUMN schedule_source    VARCHAR(10)    NOT NULL DEFAULT 'CALCULATED';
