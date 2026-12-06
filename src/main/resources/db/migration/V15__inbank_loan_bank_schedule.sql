-- Inbank, umowa 89023283922 (BMW C400GT): harmonogram z banku (60 rat, oprocentowanie zmienne).
-- Kwoty do zaplaty wg banku + rozbicie raty i saldo po racie. Wplaty (amount_paid, payment_date,
-- payment_status) bez zmian. Suma rat kapitalowych = 21 200 zl (20 000 zl + prowizja 1 200 zl w ratach).
-- Wiersz 0 harmonogramu (19.04.2024) to wyplata kredytu -> disbursement_date.
UPDATE finance_loan
SET disbursement_date  = '2024-04-19',
    interest_rate_type = 'VARIABLE',
    schedule_source    = 'BANK',
    installment_amount = 452.16
WHERE loan_number = '89023283922';

UPDATE finance_loan_installment SET payment_deadline = '2024-06-15', amount_to_pay = 467.69, principal_amount = 94.43, interest_amount = 373.26, balance_after = 21105.57
WHERE installment_number = 1 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2024-07-15', amount_to_pay = 467.69, principal_amount = 272.11, interest_amount = 195.58, balance_after = 20833.46
WHERE installment_number = 2 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2024-08-15', amount_to_pay = 467.69, principal_amount = 268.20, interest_amount = 199.49, balance_after = 20565.26
WHERE installment_number = 3 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2024-09-15', amount_to_pay = 467.69, principal_amount = 270.77, interest_amount = 196.92, balance_after = 20294.49
WHERE installment_number = 4 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2024-10-15', amount_to_pay = 467.69, principal_amount = 279.63, interest_amount = 188.06, balance_after = 20014.86
WHERE installment_number = 5 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2024-11-15', amount_to_pay = 467.69, principal_amount = 276.04, interest_amount = 191.65, balance_after = 19738.82
WHERE installment_number = 6 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2024-12-15', amount_to_pay = 467.20, principal_amount = 285.11, interest_amount = 182.09, balance_after = 19453.71
WHERE installment_number = 7 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-01-15', amount_to_pay = 467.20, principal_amount = 281.76, interest_amount = 185.44, balance_after = 19171.95
WHERE installment_number = 8 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-02-15', amount_to_pay = 467.20, principal_amount = 284.44, interest_amount = 182.76, balance_after = 18887.51
WHERE installment_number = 9 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-03-15', amount_to_pay = 467.20, principal_amount = 304.58, interest_amount = 162.62, balance_after = 18582.93
WHERE installment_number = 10 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-04-15', amount_to_pay = 467.20, principal_amount = 290.06, interest_amount = 177.14, balance_after = 18292.87
WHERE installment_number = 11 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-05-15', amount_to_pay = 467.20, principal_amount = 298.45, interest_amount = 168.75, balance_after = 17994.42
WHERE installment_number = 12 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-06-15', amount_to_pay = 460.11, principal_amount = 300.97, interest_amount = 159.14, balance_after = 17693.45
WHERE installment_number = 13 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-07-15', amount_to_pay = 460.11, principal_amount = 308.68, interest_amount = 151.43, balance_after = 17384.77
WHERE installment_number = 14 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-08-15', amount_to_pay = 460.11, principal_amount = 306.37, interest_amount = 153.74, balance_after = 17078.40
WHERE installment_number = 15 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-09-15', amount_to_pay = 460.11, principal_amount = 309.08, interest_amount = 151.03, balance_after = 16769.32
WHERE installment_number = 16 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-10-15', amount_to_pay = 460.11, principal_amount = 316.59, interest_amount = 143.52, balance_after = 16452.73
WHERE installment_number = 17 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-11-15', amount_to_pay = 460.11, principal_amount = 314.61, interest_amount = 145.50, balance_after = 16138.12
WHERE installment_number = 18 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2025-12-15', amount_to_pay = 453.59, principal_amount = 326.77, interest_amount = 126.82, balance_after = 15811.35
WHERE installment_number = 19 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-01-15', amount_to_pay = 453.59, principal_amount = 325.20, interest_amount = 128.39, balance_after = 15486.15
WHERE installment_number = 20 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-02-15', amount_to_pay = 453.59, principal_amount = 327.84, interest_amount = 125.75, balance_after = 15158.31
WHERE installment_number = 21 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-03-15', amount_to_pay = 453.59, principal_amount = 342.41, interest_amount = 111.18, balance_after = 14815.90
WHERE installment_number = 22 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-04-15', amount_to_pay = 453.59, principal_amount = 333.28, interest_amount = 120.31, balance_after = 14482.62
WHERE installment_number = 23 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-05-15', amount_to_pay = 453.59, principal_amount = 339.78, interest_amount = 113.81, balance_after = 14142.84
WHERE installment_number = 24 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-06-15', amount_to_pay = 451.71, principal_amount = 340.28, interest_amount = 111.43, balance_after = 13802.56
WHERE installment_number = 25 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-07-15', amount_to_pay = 451.71, principal_amount = 346.47, interest_amount = 105.24, balance_after = 13456.09
WHERE installment_number = 26 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-08-15', amount_to_pay = 451.71, principal_amount = 345.69, interest_amount = 106.02, balance_after = 13110.40
WHERE installment_number = 27 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-09-15', amount_to_pay = 451.71, principal_amount = 348.41, interest_amount = 103.30, balance_after = 12761.99
WHERE installment_number = 28 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-10-15', amount_to_pay = 451.71, principal_amount = 354.40, interest_amount = 97.31, balance_after = 12407.59
WHERE installment_number = 29 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-11-15', amount_to_pay = 451.71, principal_amount = 353.95, interest_amount = 97.76, balance_after = 12053.64
WHERE installment_number = 30 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2026-12-15', amount_to_pay = 452.16, principal_amount = 359.45, interest_amount = 92.71, balance_after = 11694.19
WHERE installment_number = 31 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-01-15', amount_to_pay = 452.16, principal_amount = 359.21, interest_amount = 92.95, balance_after = 11334.98
WHERE installment_number = 32 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-02-15', amount_to_pay = 452.16, principal_amount = 362.07, interest_amount = 90.09, balance_after = 10972.91
WHERE installment_number = 33 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-03-15', amount_to_pay = 452.16, principal_amount = 373.39, interest_amount = 78.77, balance_after = 10599.52
WHERE installment_number = 34 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-04-15', amount_to_pay = 452.16, principal_amount = 367.91, interest_amount = 84.25, balance_after = 10231.61
WHERE installment_number = 35 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-05-15', amount_to_pay = 452.16, principal_amount = 373.46, interest_amount = 78.70, balance_after = 9858.15
WHERE installment_number = 36 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-06-15', amount_to_pay = 452.16, principal_amount = 373.81, interest_amount = 78.35, balance_after = 9484.34
WHERE installment_number = 37 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-07-15', amount_to_pay = 452.16, principal_amount = 379.21, interest_amount = 72.95, balance_after = 9105.13
WHERE installment_number = 38 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-08-15', amount_to_pay = 452.16, principal_amount = 379.79, interest_amount = 72.37, balance_after = 8725.34
WHERE installment_number = 39 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-09-15', amount_to_pay = 452.16, principal_amount = 382.81, interest_amount = 69.35, balance_after = 8342.53
WHERE installment_number = 40 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-10-15', amount_to_pay = 452.16, principal_amount = 387.99, interest_amount = 64.17, balance_after = 7954.54
WHERE installment_number = 41 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-11-15', amount_to_pay = 452.16, principal_amount = 388.94, interest_amount = 63.22, balance_after = 7565.60
WHERE installment_number = 42 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2027-12-15', amount_to_pay = 452.16, principal_amount = 393.97, interest_amount = 58.19, balance_after = 7171.63
WHERE installment_number = 43 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-01-15', amount_to_pay = 452.16, principal_amount = 395.16, interest_amount = 57.00, balance_after = 6776.47
WHERE installment_number = 44 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-02-15', amount_to_pay = 452.16, principal_amount = 398.30, interest_amount = 53.86, balance_after = 6378.17
WHERE installment_number = 45 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-03-15', amount_to_pay = 452.16, principal_amount = 404.74, interest_amount = 47.42, balance_after = 5973.43
WHERE installment_number = 46 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-04-15', amount_to_pay = 452.16, principal_amount = 404.68, interest_amount = 47.48, balance_after = 5568.75
WHERE installment_number = 47 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-05-15', amount_to_pay = 452.16, principal_amount = 409.33, interest_amount = 42.83, balance_after = 5159.42
WHERE installment_number = 48 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-06-15', amount_to_pay = 452.16, principal_amount = 411.15, interest_amount = 41.01, balance_after = 4748.27
WHERE installment_number = 49 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-07-15', amount_to_pay = 452.16, principal_amount = 415.64, interest_amount = 36.52, balance_after = 4332.63
WHERE installment_number = 50 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-08-15', amount_to_pay = 452.16, principal_amount = 417.72, interest_amount = 34.44, balance_after = 3914.91
WHERE installment_number = 51 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-09-15', amount_to_pay = 452.16, principal_amount = 421.04, interest_amount = 31.12, balance_after = 3493.87
WHERE installment_number = 52 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-10-15', amount_to_pay = 452.16, principal_amount = 425.29, interest_amount = 26.87, balance_after = 3068.58
WHERE installment_number = 53 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-11-15', amount_to_pay = 452.16, principal_amount = 427.77, interest_amount = 24.39, balance_after = 2640.81
WHERE installment_number = 54 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2028-12-15', amount_to_pay = 452.16, principal_amount = 431.85, interest_amount = 20.31, balance_after = 2208.96
WHERE installment_number = 55 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2029-01-15', amount_to_pay = 452.16, principal_amount = 434.60, interest_amount = 17.56, balance_after = 1774.36
WHERE installment_number = 56 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2029-02-15', amount_to_pay = 452.16, principal_amount = 438.06, interest_amount = 14.10, balance_after = 1336.30
WHERE installment_number = 57 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2029-03-15', amount_to_pay = 452.16, principal_amount = 442.57, interest_amount = 9.59, balance_after = 893.73
WHERE installment_number = 58 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2029-04-15', amount_to_pay = 452.16, principal_amount = 445.06, interest_amount = 7.10, balance_after = 448.67
WHERE installment_number = 59 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
UPDATE finance_loan_installment SET payment_deadline = '2029-05-15', amount_to_pay = 452.12, principal_amount = 448.67, interest_amount = 3.45, balance_after = 0.00
WHERE installment_number = 60 AND id_loan = (SELECT id FROM finance_loan WHERE loan_number = '89023283922');
