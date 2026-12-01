-- Rata oplaty zaplacona karta kredytowa - analogicznie do V10 (rata kredytu): zamiast wydatku w dniu zaplaty
-- raty powstaje zakup na tej karcie powiazany z rata, a wydatek dopiero przy splacie tego zakupu.
-- ON DELETE SET NULL: usuniecie raty nie cofa obciazenia karty, zakup zostaje jako zwykly zakup.
ALTER TABLE finance_purchase ADD COLUMN id_fee_installment INT NULL;

ALTER TABLE finance_purchase
    ADD CONSTRAINT fk_purchase_fee_installment FOREIGN KEY (id_fee_installment)
        REFERENCES finance_fee_installment (id) ON DELETE SET NULL;
