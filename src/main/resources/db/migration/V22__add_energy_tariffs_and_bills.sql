-- Modul Energia, etap 4: cennik (wersje z data obowiazywania) i rachunki za prad (rozliczenia Enea co 2 mies.).
-- Rachunki sa tylko do analizy (kontrola rachunku, porownanie z pomiarami Shelly) - platnosc obsluguje modul
-- Finanse (Oplaty), wiec nie ma tu statusu zaplaty ani powiazania z transakcjami.
-- Kwoty: DECIMAL(12,2), ceny jednostkowe DECIMAL(12,4) (Enea podaje 4 miejsca, np. 0,5030 zl/kWh).

CREATE TABLE energy_tariff (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(20)  NOT NULL,
    valid_from  DATE         NOT NULL,
    note        VARCHAR(500) NULL,
    created_by  VARCHAR(100) NULL,
    modified_by VARCHAR(100) NULL,
    created_at  DATETIME     NULL,
    modified_at DATETIME     NULL,
    UNIQUE KEY uk_energy_tariff_name_valid_from (name, valid_from)
) ENGINE = InnoDB;

-- category: SALE (sprzedaz energii) / DISTRIBUTION; billing: PER_KWH / PER_MONTH; zone: ALL (calodobowa) / DAY / NIGHT.
CREATE TABLE energy_tariff_component (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    id_tariff  INT            NOT NULL,
    name       VARCHAR(100)   NOT NULL,
    category   VARCHAR(20)    NOT NULL,
    billing    VARCHAR(20)    NOT NULL,
    zone       VARCHAR(10)    NOT NULL DEFAULT 'ALL',
    net_price  DECIMAL(12, 4) NOT NULL,
    vat_rate   DECIMAL(5, 2)  NOT NULL,
    note       VARCHAR(300)   NULL,
    sort_order INT            NOT NULL DEFAULT 0,
    CONSTRAINT fk_energy_tariff_component_tariff FOREIGN KEY (id_tariff) REFERENCES energy_tariff (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- annual_kwh = "Energia zuzyta w roku poprzednim", prior_period_kwh = "w analogicznym okresie poprzedniego roku".
CREATE TABLE energy_bill (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    number           VARCHAR(60)    NULL,
    period_from      DATE           NOT NULL,
    period_to        DATE           NOT NULL,
    tariff_name      VARCHAR(20)    NULL,
    ppe              VARCHAR(40)    NULL,
    consumption_kwh  DECIMAL(12, 3) NOT NULL,
    net_total        DECIMAL(12, 2) NOT NULL,
    vat_total        DECIMAL(12, 2) NULL,
    gross_total      DECIMAL(12, 2) NULL,
    excise_amount    DECIMAL(12, 2) NULL,
    annual_kwh       DECIMAL(12, 3) NULL,
    prior_period_kwh DECIMAL(12, 3) NULL,
    file_url         VARCHAR(1000)  NULL,
    note             VARCHAR(1000)  NULL,
    created_by       VARCHAR(100)   NULL,
    modified_by      VARCHAR(100)   NULL,
    created_at       DATETIME       NULL,
    modified_at      DATETIME       NULL,
    UNIQUE KEY uk_energy_bill_period (period_from, period_to)
) ENGINE = InnoDB;

CREATE TABLE energy_bill_reading (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    id_bill       INT            NOT NULL,
    meter_number  VARCHAR(40)    NULL,
    zone          VARCHAR(10)    NOT NULL DEFAULT 'ALL',
    reading_date  DATE           NOT NULL,
    previous_kwh  DECIMAL(12, 3) NOT NULL,
    current_kwh   DECIMAL(12, 3) NOT NULL,
    multiplier    DECIMAL(8, 3)  NOT NULL DEFAULT 1,
    quantity_kwh  DECIMAL(12, 3) NOT NULL,
    losses_kwh    DECIMAL(12, 3) NOT NULL DEFAULT 0,
    method        VARCHAR(30)    NULL,
    CONSTRAINT fk_energy_bill_reading_bill FOREIGN KEY (id_bill) REFERENCES energy_bill (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- unit: PER_KWH / PER_MONTH (jak billing w cenniku). line_date = data podokresu z rachunku (Enea dzieli okres przy zmianie cen / odczycie).
CREATE TABLE energy_bill_line (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    id_bill        INT            NOT NULL,
    category       VARCHAR(20)    NOT NULL,
    name           VARCHAR(100)   NOT NULL,
    zone           VARCHAR(10)    NOT NULL DEFAULT 'ALL',
    line_date      DATE           NULL,
    unit           VARCHAR(10)    NOT NULL,
    quantity       DECIMAL(12, 3) NOT NULL,
    unit_price_net DECIMAL(12, 4) NOT NULL,
    net_amount     DECIMAL(12, 2) NOT NULL,
    vat_rate       DECIMAL(5, 2)  NOT NULL,
    sort_order     INT            NOT NULL DEFAULT 0,
    CONSTRAINT fk_energy_bill_line_bill FOREIGN KEY (id_bill) REFERENCES energy_bill (id) ON DELETE CASCADE
) ENGINE = InnoDB;
