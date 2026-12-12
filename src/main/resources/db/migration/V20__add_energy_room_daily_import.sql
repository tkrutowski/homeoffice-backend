-- Modul Energia: historia sprzed uruchomienia kolektora, wgrana z eksportu CSV panelu Shelly Cloud
-- (Energia -> Historia -> Pobierz). Eksport ma zuzycie per pokoj (per urzadzenie tylko sume calego okresu),
-- dziennie dla okresu do ok. 30 dni albo godzinowo dla 24 h - zapisujemy sumy dzienne.
-- Przy ponownym wgraniu tego samego dnia zostaje WIEKSZA wartosc: skrajne dni eksportu bywaja niepelne,
-- a energia tylko przybywa, wiec niepelny dzien z jednego pliku nie nadpisze pelnego z innego.
CREATE TABLE energy_room_daily_import (
    id_room     INT            NOT NULL,
    day         DATE           NOT NULL,
    energy_wh   DECIMAL(14, 3) NOT NULL,
    imported_at DATETIME       NOT NULL,
    PRIMARY KEY (id_room, day),
    CONSTRAINT fk_energy_room_daily_import_room FOREIGN KEY (id_room) REFERENCES energy_room (id) ON DELETE CASCADE
) ENGINE = InnoDB;
