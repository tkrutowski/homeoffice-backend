-- Modul Energia, etap 5: reczne odczyty glownego licznika (np. raz w miesiacu, ze zdjecia licznika).
-- Odczyty z rachunkow NIE sa tu kopiowane - lista odczytow laczy te tabele z energy_bill_reading, wiec poprawka
-- rachunku nie rozjezdza sie z kopia. Miedzy kolejnymi odczytami liczymy zuzycie i "niezmierzone"
-- (licznik - suma pomiarow Shelly: plyta indukcyjna 3-fazowa i obwody bez pomiaru) czesciej niz co 2 miesiace.
-- reading_time NULL = nieznana godzina, traktowana jak koniec dnia (tak jak odczyty z rachunkow).
CREATE TABLE energy_meter_reading (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    reading_date DATE           NOT NULL,
    reading_time TIME           NULL,
    value_kwh    DECIMAL(12, 3) NOT NULL,
    note         VARCHAR(300)   NULL,
    created_by   VARCHAR(100)   NULL,
    modified_by  VARCHAR(100)   NULL,
    created_at   DATETIME       NULL,
    modified_at  DATETIME       NULL,
    KEY idx_energy_meter_reading_date (reading_date)
) ENGINE = InnoDB;
