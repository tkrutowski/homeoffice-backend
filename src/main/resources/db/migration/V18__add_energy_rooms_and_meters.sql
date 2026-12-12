-- Modul Energia, etap 1: pokoje i urzadzenia pomiarowe Shelly (Gen2+/Gen3) w sieci lokalnej.
-- Fizyczne urzadzenie (energy_power_meter) rozpoznajemy po ID Shelly (stale, z adresu MAC);
-- ip to tylko ostatni znany adres - po zmianie adresu (DHCP) skan znajduje urzadzenie po ID.
-- Jedno urzadzenie moze miec kilka kanalow pomiarowych (np. 2PM Gen3: switch:0 i switch:1),
-- dlatego to kanal (energy_meter_channel) ma nazwe, pokoj i powiazanie z modulem Urzadzenia.

-- Rola modulu (uprawnienia ENERGY_READ / ENERGY_WRITE / ENERGY_DELETE nadaje administrator).
INSERT INTO roles (name)
SELECT 'ROLE_ENERGY' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ROLE_ENERGY');

CREATE TABLE energy_room (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    color       VARCHAR(20)  NULL,
    sort_order  INT          NOT NULL DEFAULT 0,
    created_by  VARCHAR(100) NULL,
    modified_by VARCHAR(100) NULL,
    created_at  DATETIME     NULL,
    modified_at DATETIME     NULL
) ENGINE = InnoDB;

CREATE TABLE energy_power_meter (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    shelly_id    VARCHAR(100) NOT NULL,
    model        VARCHAR(50)  NOT NULL,
    app          VARCHAR(50)  NULL,
    gen          INT          NOT NULL,
    mac          VARCHAR(20)  NULL,
    ip           VARCHAR(45)  NOT NULL,
    firmware     VARCHAR(100) NULL,
    last_seen_at DATETIME     NULL,
    created_by   VARCHAR(100) NULL,
    modified_by  VARCHAR(100) NULL,
    created_at   DATETIME     NULL,
    modified_at  DATETIME     NULL,
    UNIQUE KEY uk_energy_power_meter_shelly_id (shelly_id)
) ENGINE = InnoDB;

-- id_device = opcjonalne powiazanie z tabela devices (modul Urzadzenia); bez klucza obcego,
-- bo devices powstala przed Flywayem - istnienie sprawdza kod przy zapisie.
-- Usuniecie pokoju zostawia kanaly "bez pokoju" (ON DELETE SET NULL).
CREATE TABLE energy_meter_channel (
    id                  INT AUTO_INCREMENT PRIMARY KEY,
    id_power_meter      INT          NOT NULL,
    component           VARCHAR(30)  NOT NULL,
    name                VARCHAR(100) NOT NULL,
    id_room             INT          NULL,
    id_device           INT          NULL,
    active              BIT(1)       NOT NULL DEFAULT 1,
    working_threshold_w INT          NOT NULL DEFAULT 15,
    created_by          VARCHAR(100) NULL,
    modified_by         VARCHAR(100) NULL,
    created_at          DATETIME     NULL,
    modified_at         DATETIME     NULL,
    UNIQUE KEY uk_energy_meter_channel_component (id_power_meter, component),
    KEY idx_energy_meter_channel_room (id_room),
    CONSTRAINT fk_energy_meter_channel_meter FOREIGN KEY (id_power_meter) REFERENCES energy_power_meter (id),
    CONSTRAINT fk_energy_meter_channel_room FOREIGN KEY (id_room) REFERENCES energy_room (id) ON DELETE SET NULL
) ENGINE = InnoDB;
