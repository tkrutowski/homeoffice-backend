-- Modul Energia, etap 3: cykle pracy urzadzen (pralka, zmywarka, piekarnik...) wykrywane z mocy na zywo.
-- Cykl = moc >= prog "pracuje" kanalu, koniec po kilku minutach ponizej progu (pralka ma przerwy na namaczanie).
-- Sledzenie wlacza sie per kanal: urzadzenia pracujace stale (ruter, Synology) albo cyklicznie (lodowka)
-- dawalyby bezsensowne cykle.
ALTER TABLE energy_meter_channel
    ADD COLUMN track_cycles BIT(1) NOT NULL DEFAULT 0;

CREATE TABLE energy_cycle (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    id_meter_channel INT            NOT NULL,
    started_at_epoch BIGINT         NOT NULL,
    ended_at_epoch   BIGINT         NOT NULL,
    energy_wh        DECIMAL(12, 3) NOT NULL,
    peak_power_w     DECIMAL(10, 1) NOT NULL,
    KEY idx_energy_cycle_channel_start (id_meter_channel, started_at_epoch),
    KEY idx_energy_cycle_start (started_at_epoch),
    CONSTRAINT fk_energy_cycle_channel FOREIGN KEY (id_meter_channel) REFERENCES energy_meter_channel (id) ON DELETE CASCADE
) ENGINE = InnoDB;
