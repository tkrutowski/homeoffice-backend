-- Modul Energia, etap 2: historia zuzycia z licznikow Shelly.
-- Kolektor (tylko na instancji w sieci domowej - Synology) co kilka minut czyta narastajacy licznik
-- aenergy.total kazdego kanalu; roznica od poprzedniego odczytu trafia do godzin, ktore obejmuje.
-- Przerwa (Synology wylaczone w nocy, awaria) nie gubi energii: po powrocie roznica licznika obejmuje
-- caly czas przerwy i jest rozkladana rowno na jej godziny z estimated = 1.

-- Ostatni odczyt licznika kanalu (punkt odniesienia dla kolejnej roznicy).
-- Czas jako epoch UTC w sekundach - bez niejednoznacznosci przy zmianie czasu i bez konwersji stref w JDBC.
ALTER TABLE energy_meter_channel
    ADD COLUMN last_energy_total_wh DECIMAL(14, 3) NULL,
    ADD COLUMN last_reading_epoch   BIGINT         NULL;

-- Zuzycie kanalu w godzinie zaczynajacej sie o hour_start_epoch (UTC, pelna godzina).
-- Grupowanie po dniach/miesiacach (czas polski) robi kod - MySQL 5.7 na serwerze moze nie miec tabel stref.
-- Usuniecie kanalu usuwa jego historie.
CREATE TABLE energy_hourly (
    id_meter_channel INT            NOT NULL,
    hour_start_epoch BIGINT         NOT NULL,
    energy_wh        DECIMAL(14, 3) NOT NULL,
    estimated        BIT(1)         NOT NULL DEFAULT 0,
    PRIMARY KEY (id_meter_channel, hour_start_epoch),
    KEY idx_energy_hourly_hour (hour_start_epoch),
    CONSTRAINT fk_energy_hourly_channel FOREIGN KEY (id_meter_channel) REFERENCES energy_meter_channel (id) ON DELETE CASCADE
) ENGINE = InnoDB;
