-- Tomy cyklu znalezione w zrodle (lubimyczytac / legimi / upolujebooka), ktorych nie ma jeszcze w katalogu.
-- Cykl ma znacznik "nowe" (library_series.has_new_books), dopoki jest tu choc jeden nieukryty wpis.
-- Wpis znika, gdy ksiazka o tym tytule trafi do katalogu albo gdy kolejne sprawdzenie zrodla go nie zwroci;
-- "ukryty" (dismissed) zostaje, zeby kolejne sprawdzenie nie dodalo go z powrotem.
-- Bez klucza obcego do library_series: tabela powstala przed Flywayem i typ jej id nie jest pewny
-- (niezgodny typ = odrzucony FK); wpisy cyklu usuwa kod przy usuwaniu cyklu.
CREATE TABLE library_series_new_volumes (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    id_series         INT NOT NULL,
    source            VARCHAR(100) NOT NULL,
    url               VARCHAR(500) NOT NULL,
    title             VARCHAR(500) NOT NULL,
    book_in_series_no VARCHAR(20) NULL,
    cover             VARCHAR(1000) NULL,
    authors           VARCHAR(500) NULL,
    found_at          DATETIME NOT NULL,
    dismissed         BIT(1) NOT NULL DEFAULT 0,
    KEY idx_library_series_new_volumes_series (id_series)
);
