-- Modul Energia, etap 6: cenniki Enea od 1.10.2026 - G11 (obecna taryfa) oraz G12 i G12w do symulacji zmiany taryfy.
-- Zrodla (sprawdzone 2026-12-12, opis w docs/ENERGY.md "Ceny Enea G11 / G12 / G12w"):
--  - sprzedaz: "Taryfa dla energii elektrycznej" Enea S.A. dla grup G od 1.01.2026 (URE 17.12.2025), ceny bez VAT
--    i akcyzy; tu z akcyza 0,005 zl/kWh, tak jak na rachunkach (G11: 0,4980 + 0,005 = 0,5030);
--  - dystrybucja: wyciag z taryfy Enea Operator 1.10-31.12.2026, uklad 3-fazowy, oplata mocowa > 2800 kWh/rok,
--    oplata abonamentowa od 1.10.2026 nienaliczana (rozporzadzenie ME z 3.09.2026).
-- Nazwy skladnikow jak na rachunku Enea - kontrola rachunku dopasowuje ceny po nazwie.
-- Strefy: DAY = dzienna (G12) / szczytowa (G12w), NIGHT = nocna / pozaszczytowa.
-- INSERT IGNORE + NOT EXISTS: gdyby taka wersja juz istniala (unikalny name + valid_from), nic nie dublujemy.

INSERT IGNORE INTO energy_tariff (name, valid_from, note, created_by, created_at)
VALUES ('G11', '2026-10-01', 'Enea S.A. taryfa G od 1.01.2026 + Enea Operator 1.10-31.12.2026 (3-fazowy)', 'flyway', NOW()),
       ('G12', '2026-10-01', 'Enea S.A. taryfa G od 1.01.2026 + Enea Operator 1.10-31.12.2026 (3-fazowy) - do porownan', 'flyway', NOW()),
       ('G12w', '2026-10-01', 'Enea S.A. taryfa G od 1.01.2026 + Enea Operator 1.10-31.12.2026 (3-fazowy) - do porownan', 'flyway', NOW());

SET @g11 = (SELECT id FROM energy_tariff WHERE name = 'G11' AND valid_from = '2026-10-01');
SET @g12 = (SELECT id FROM energy_tariff WHERE name = 'G12' AND valid_from = '2026-10-01');
SET @g12w = (SELECT id FROM energy_tariff WHERE name = 'G12w' AND valid_from = '2026-10-01');

INSERT INTO energy_tariff_component (id_tariff, name, category, billing, zone, net_price, vat_rate, note, sort_order)
SELECT * FROM (
    SELECT @g11 AS id_tariff, 'Energia elektryczna czynna' AS name, 'SALE' AS category, 'PER_KWH' AS billing, 'ALL' AS zone, 0.5030 AS net_price, 23.00 AS vat_rate, 'w tym akcyza 0,005 zl/kWh' AS note, 0 AS sort_order
    UNION ALL SELECT @g11, 'Opłata zmienna sieciowa', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.2456, 23.00, NULL, 1
    UNION ALL SELECT @g11, 'Opłata jakościowa', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0332, 23.00, NULL, 2
    UNION ALL SELECT @g11, 'Opłata OZE', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0073, 23.00, NULL, 3
    UNION ALL SELECT @g11, 'Opłata kogeneracyjna', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0030, 23.00, NULL, 4
    UNION ALL SELECT @g11, 'Opłata stała sieciowa - układ 3-fazowy', 'DISTRIBUTION', 'PER_MONTH', 'ALL', 10.4100, 23.00, NULL, 5
    UNION ALL SELECT @g11, 'Opłata mocowa > 2800 kWh', 'DISTRIBUTION', 'PER_MONTH', 'ALL', 24.0500, 23.00, 'prog wg zuzycia z poprzedniego roku', 6
    UNION ALL SELECT @g11, 'Opłata abonamentowa', 'DISTRIBUTION', 'PER_MONTH', 'ALL', 0.0000, 23.00, 'nienaliczana od 1.10.2026', 7
) AS c
WHERE @g11 IS NOT NULL AND NOT EXISTS (SELECT 1 FROM energy_tariff_component WHERE id_tariff = @g11);

INSERT INTO energy_tariff_component (id_tariff, name, category, billing, zone, net_price, vat_rate, note, sort_order)
SELECT * FROM (
    SELECT @g12 AS id_tariff, 'Energia elektryczna czynna' AS name, 'SALE' AS category, 'PER_KWH' AS billing, 'DAY' AS zone, 0.5829 AS net_price, 23.00 AS vat_rate, 'strefa dzienna, w tym akcyza' AS note, 0 AS sort_order
    UNION ALL SELECT @g12, 'Energia elektryczna czynna', 'SALE', 'PER_KWH', 'NIGHT', 0.3419, 23.00, 'strefa nocna, w tym akcyza', 1
    UNION ALL SELECT @g12, 'Opłata zmienna sieciowa', 'DISTRIBUTION', 'PER_KWH', 'DAY', 0.2779, 23.00, NULL, 2
    UNION ALL SELECT @g12, 'Opłata zmienna sieciowa', 'DISTRIBUTION', 'PER_KWH', 'NIGHT', 0.0913, 23.00, NULL, 3
    UNION ALL SELECT @g12, 'Opłata jakościowa', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0332, 23.00, NULL, 4
    UNION ALL SELECT @g12, 'Opłata OZE', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0073, 23.00, NULL, 5
    UNION ALL SELECT @g12, 'Opłata kogeneracyjna', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0030, 23.00, NULL, 6
    UNION ALL SELECT @g12, 'Opłata stała sieciowa - układ 3-fazowy', 'DISTRIBUTION', 'PER_MONTH', 'ALL', 14.5600, 23.00, NULL, 7
    UNION ALL SELECT @g12, 'Opłata mocowa > 2800 kWh', 'DISTRIBUTION', 'PER_MONTH', 'ALL', 24.0500, 23.00, NULL, 8
) AS c
WHERE @g12 IS NOT NULL AND NOT EXISTS (SELECT 1 FROM energy_tariff_component WHERE id_tariff = @g12);

INSERT INTO energy_tariff_component (id_tariff, name, category, billing, zone, net_price, vat_rate, note, sort_order)
SELECT * FROM (
    SELECT @g12w AS id_tariff, 'Energia elektryczna czynna' AS name, 'SALE' AS category, 'PER_KWH' AS billing, 'DAY' AS zone, 0.6568 AS net_price, 23.00 AS vat_rate, 'strefa szczytowa, w tym akcyza' AS note, 0 AS sort_order
    UNION ALL SELECT @g12w, 'Energia elektryczna czynna', 'SALE', 'PER_KWH', 'NIGHT', 0.3515, 23.00, 'strefa pozaszczytowa, w tym akcyza', 1
    UNION ALL SELECT @g12w, 'Opłata zmienna sieciowa', 'DISTRIBUTION', 'PER_KWH', 'DAY', 0.2702, 23.00, NULL, 2
    UNION ALL SELECT @g12w, 'Opłata zmienna sieciowa', 'DISTRIBUTION', 'PER_KWH', 'NIGHT', 0.0813, 23.00, NULL, 3
    UNION ALL SELECT @g12w, 'Opłata jakościowa', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0332, 23.00, NULL, 4
    UNION ALL SELECT @g12w, 'Opłata OZE', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0073, 23.00, NULL, 5
    UNION ALL SELECT @g12w, 'Opłata kogeneracyjna', 'DISTRIBUTION', 'PER_KWH', 'ALL', 0.0030, 23.00, NULL, 6
    UNION ALL SELECT @g12w, 'Opłata stała sieciowa - układ 3-fazowy', 'DISTRIBUTION', 'PER_MONTH', 'ALL', 26.2300, 23.00, NULL, 7
    UNION ALL SELECT @g12w, 'Opłata mocowa > 2800 kWh', 'DISTRIBUTION', 'PER_MONTH', 'ALL', 24.0500, 23.00, NULL, 8
) AS c
WHERE @g12w IS NOT NULL AND NOT EXISTS (SELECT 1 FROM energy_tariff_component WHERE id_tariff = @g12w);
