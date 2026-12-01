-- Rata kredytu zaplacona karta kredytowa: zamiast wydatku LOAN_PAYMENT w dniu zaplaty raty powstaje
-- zakup (finance_purchase) na tej karcie powiazany z rata. Wydatek (transakcja bankowa) powstaje dopiero
-- przy splacie tego zakupu - dzieki temu ta sama rata nie jest liczona dwa razy (raz jako rata, raz jako
-- splata karty).
-- ON DELETE SET NULL: usuniecie raty nie cofa obciazenia karty, zakup zostaje jako zwykly zakup.
ALTER TABLE finance_purchase ADD COLUMN id_loan_installment INT NULL;

ALTER TABLE finance_purchase
    ADD CONSTRAINT fk_purchase_loan_installment FOREIGN KEY (id_loan_installment)
        REFERENCES finance_loan_installment (id) ON DELETE SET NULL;
