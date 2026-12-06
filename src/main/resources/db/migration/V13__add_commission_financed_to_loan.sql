-- Prowizja kredytu doliczona do kredytu (splacana w ratach) albo zaplacona osobno.
-- W ratach: odsetki = suma rat - kwota - prowizja; osobno: odsetki = suma rat - kwota.
ALTER TABLE finance_loan ADD COLUMN commission_financed BIT(1) NOT NULL DEFAULT 0;

-- Dotychczasowe kredyty: prowizja 0 (ustalone z uzytkownikiem), oprocz Inbanku - tam prowizja w ratach.
UPDATE finance_loan
SET loan_cost = 0
WHERE id_bank NOT IN (SELECT id FROM finance_bank WHERE LOWER(name) LIKE 'inbank%');

UPDATE finance_loan
SET commission_financed = 1
WHERE id_bank IN (SELECT id FROM finance_bank WHERE LOWER(name) LIKE 'inbank%');

-- Umowa 89023283922 (Inbank): prowizja jednorazowa 1200 zl doliczona do kredytu.
UPDATE finance_loan
SET loan_cost = 1200
WHERE loan_number = '89023283922';
