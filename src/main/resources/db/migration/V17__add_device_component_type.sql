-- Podzespol (podtyp) urzadzenia: rodzaj zostaje "Komputer - desktop", a to pole mowi, czym jest czesc.
-- [slot]  = urzadzenie jest wpisane w ten slot komputera
-- [nazwa] = rozpoznane po nazwie
ALTER TABLE devices ADD COLUMN component_type VARCHAR(30) NULL;

-- Procesor
UPDATE devices SET component_type = 'PROCESSOR'
WHERE id_type = 1 AND id IN (
    13,   -- [nazwa] Intel CORE I7-4770K 3.5GHz
    75,   -- [slot]  Intel Core i7-7700K 4.5 GHz
    129); -- [slot]  Procesor Intel Core i7-14700KF

-- Płyta główna
UPDATE devices SET component_type = 'MOTHERBOARD'
WHERE id_type = 1 AND id IN (
    11,   -- [nazwa] MSI Z87 MPOWER
    74,   -- [nazwa] MSI Z270 GAMING M5
    81,   -- [nazwa] Asus H81M-Plus
    131,  -- [slot]  MSI MAG Z790 Tomahawk WiFi
    155); -- [slot]  ASUS Z170-P

-- Pamięć RAM
UPDATE devices SET component_type = 'RAM'
WHERE id_type = 1 AND id IN (
    12,   -- [nazwa] Kingston HyperX Predator 2x8GB DDR3
    72,   -- [slot]  Hyper Fury DDR4 2x8GB
    130); -- [slot]  Kingston FURY Beast RGB DDR5

-- Dysk
UPDATE devices SET component_type = 'DISK'
WHERE id_type = 1 AND id IN (
    5,    -- [nazwa] SSD 64GB Crucial
    14,   -- [slot]  HDD Seagate 1TB
    76,   -- [slot]  Samsung 960 EVO M.2
    109,  -- [slot]  Samsung 970 Evo M2 500GB
    116,  -- [nazwa] Kingston SSD A400 480GB
    133); -- [slot]  Samsung 990 PRO 2TB

-- Karta graficzna
UPDATE devices SET component_type = 'GRAPHICS_CARD'
WHERE id_type = 1 AND id IN (
    25,   -- [nazwa] Radeon 6950 OC 1GB
    39,   -- [nazwa] Asus R9 290 DC2OC 4GB
    79,   -- [slot]  MSI GeForce GTX 1050Ti
    103,  -- [nazwa] Asus Radeon RX 5700 XT
    149); -- [slot]  Gigabyte GeForce RTX 5070 Ti

-- Zasilacz
UPDATE devices SET component_type = 'POWER'
WHERE id_type = 1 AND id IN (
    9,    -- [slot]  StraightPower E9 CM 680W
    77,   -- [nazwa] be quiet! Pure Power 10 400W
    137); -- [slot]  be quiet! Dark Power 13 1000W

-- Chłodzenie
UPDATE devices SET component_type = 'COOLER'
WHERE id_type = 1 AND id IN (
    10,   -- [nazwa] Noctua NH-U14S
    73,   -- [nazwa] Noctua NH-D15
    132); -- [slot]  be quiet! Silent Loop 2 360mm

-- Obudowa
UPDATE devices SET component_type = 'COMPUTER_CASE'
WHERE id_type = 1 AND id IN (
    71,   -- [nazwa] Corsair SPEC-ALPHA
    105,  -- [slot]  be quiet! Dark Base 900 Pro
    135); -- [slot]  be quiet! Pure Base 500DX

-- Monitor
UPDATE devices SET component_type = 'DISPLAY'
WHERE id_type = 1 AND id IN (
    26,   -- [nazwa] Belinea 26
    38,   -- [nazwa] iiyama ProLite XB2776QS
    70,   -- [nazwa] Asus VC239H-W
    97,   -- [nazwa] BenQ EW3270U
    120,  -- [nazwa] Xiaomi Mi Curved 34
    134,  -- [slot]  Samsung Odyssey G6
    150); -- [slot]  Samsung Odyssey OLED G9

-- Klawiatura
UPDATE devices SET component_type = 'KEYBOARD'
WHERE id_type = 1 AND id IN (
    1,    -- [nazwa] Logitech G19
    27,   -- [nazwa] Logitech G15
    51,   -- [nazwa] California Access CA-1403
    55,   -- [nazwa] Logitech G910
    80,   -- [nazwa] CA StrikeBack Raptor CA-1405
    114,  -- [nazwa] Logitech G815
    147); -- [slot]  Logitech Mechanical MX

-- Mysz
UPDATE devices SET component_type = 'MOUSE'
WHERE id_type = 1 AND id IN (
    28,   -- [nazwa] Logitech MX620
    45,   -- [nazwa] Logitech G602
    82,   -- [nazwa] Fury Warrior
    148); -- [slot]  Logitech MX Master 3S

-- Karta dźwiękowa
UPDATE devices SET component_type = 'SOUND_CARD'
WHERE id_type = 1 AND id IN (
    21);  -- [nazwa] Creative Sound Blaster Z

-- USB
UPDATE devices SET component_type = 'USB'
WHERE id_type = 1 AND id IN (
    84);  -- [slot]  Pad XBOX
