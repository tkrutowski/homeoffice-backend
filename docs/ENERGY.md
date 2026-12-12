# Energia — zużycie prądu w mieszkaniu (Shelly, rachunki)

Moduł `energy`. Liczy zużycie i koszt prądu na podstawie pomiarów z urządzeń Shelly w mieszkaniu i rachunków
za energię (Enea, taryfa G11). Makieta wszystkich widoków:
<https://claude.ai/artifact/4W4H9Cssc8DArTTY9yQxWs>.

## Plan etapów

| # | Zakres | Stan |
|---|---|---|
| 1 | Urządzenia pomiarowe i pokoje: skan sieci, dodawanie, pokoje | **gotowy (backend)** |
| 2 | Kolektor: odczyt liczników co kilka minut, historia godzinowa, wyszukiwanie IP po ID, import eksportów z chmury | **gotowy (backend)** |
| 3 | Na żywo: moc co 2 s, cykle (pralka, zmywarka), zdarzenia | **gotowy (backend)** |
| 4 | Rachunki i cennik: import PDF przez Claude, kontrola rachunku, porównanie z pomiarami | **gotowy (backend)** |
| 5 | Odczyty licznika i „niezmierzone” (płyta 3-fazowa nie jest mierzona) + Pulpit | **gotowy (backend)** |
| 6 | Analizy: mapa cieplna, symulacja G12/G12w, zużycie bazowe, cykle, zmiany zużycia | **gotowy (backend)** |
| 7 | (opcjonalnie) Dane na żywo na EC2 z Shelly Cloud | — |

## Gdzie to działa

- Urządzenia Shelly są widoczne **tylko w sieci domowej**. Skan i odczyty działają z instancji na **Synology**
  (domyślny backend frontendu). Z EC2 żaden adres nie odpowiada: skan zwraca pustą listę, a dodanie urządzenia kończy
  się 400 „Pod adresem … nie odpowiada urządzenie Shelly”.
- Kontener w zwykłej sieci Dockera (bridge) może łączyć się z adresami w LAN. mDNS nie jest potrzebny, bo skan to zwykłe
  zapytania HTTP pod każdy adres zakresu.
- Kolektor jest włączany flagą `ENERGY_COLLECTOR=true` tylko na Synology (`deploy-to-synology.yml`), bo przy wspólnej
  bazie dwa kolektory liczyłyby energię podwójnie.

## Model danych (V18)

- `energy_room`: pokój (nazwa, kolor `#rrggbb` albo `null`, kolejność).
- `energy_power_meter`: **fizyczne urządzenie Shelly**, rozpoznawane po `shelly_id` (np. `shellyplugmg3-90706955a404`,
  zbudowane z MAC, unikalne). `ip` to tylko **ostatni znany adres**. Stały adres IP (rezerwacja DHCP) nie jest
  potrzebny: każdy skan i każde sprawdzenie adresu aktualizuje `ip` urządzenia znalezionego po ID.
- `energy_meter_channel`: **kanał pomiarowy**, czyli to, co użytkownik widzi jako „urządzenie” (Zmywarka, Lodówka).
  Większość urządzeń ma jeden kanał, 2PM Gen3 ma dwa (`switch:0`, `switch:1`). Kanał ma nazwę, pokój (`id_room`,
  `ON DELETE SET NULL`), opcjonalne powiązanie z modułem Urządzenia (`id_device`, bez FK — tabela `devices` jest sprzed
  Flywaya), `active` i próg „pracuje” w W (domyślnie 15).
- Rola `ROLE_ENERGY` (wstawiana przez migrację). Uprawnienia `ENERGY_READ` / `ENERGY_WRITE` / `ENERGY_DELETE`
  nadaje administrator; `ROLE_ADMIN` ma dostęp zawsze. Dane są wspólne dla domu, nie per użytkownik.

## API (etap 1)

Błędy mają standardowy kształt `HttpResponse` (`message` po polsku): 400 walidacja, 404 brak, 409 duplikat.

### Pokoje — `/api/v1/energy/room`

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET | `/room` | lista posortowana wg `sortOrder`, potem nazwy; każdy z `channelCount` |
| GET | `/room/{id}` | jeden pokój (`channelCount` = `null`) |
| POST | `/room` | `{name, color?, sortOrder?}` → 201; brak `sortOrder` = na koniec |
| PUT | `/room/{id}` | jak POST; brak `sortOrder` = bez zmian |
| DELETE | `/room/{id}` | 204; kanały pokoju zostają „bez pokoju” |

Nazwa jest wymagana (do 100 znaków) i unikalna bez względu na wielkość liter, polskie znaki i spacje
(„Łazienka” == „lazienka” → 409 „Taki pokój już jest: Łazienka”). Zmiana wielkości liter własnej nazwy jest dozwolona.

### Urządzenia pomiarowe — `/api/v1/energy/channel`

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET | `/channel` | wszystkie kanały (z `powerMeter`), alfabetycznie |
| GET | `/channel/{id}` | jeden kanał |
| POST | `/channel` | dodaje kanały **kilku urządzeń naraz** → 201, lista utworzonych |
| PUT | `/channel/{id}` | `name`, `idRoom`, `idDevice`, `active` (`null` = bez zmian), `workingThresholdW` (`null` = 15) |
| DELETE | `/channel/{id}` | 204; usuwa historię kanału; ostatni kanał usuwa też `energy_power_meter` |

`POST /channel`:

```json
[
  { "ip": "192.168.1.176",
    "channels": [ { "component": "switch:0", "name": "Komputer", "idRoom": 1,
                    "idDevice": null, "active": true, "workingThresholdW": 15 } ] }
]
```

Backend odpytuje każde urządzenie pod `ip` (model, ID i firmware bierze z urządzenia, nie od klienta). Najpierw
sprawdza **całą listę**, a dopiero potem zapisuje, więc błąd w jednym urządzeniu nie zostawia połowy listy w bazie.
Pusta `name` daje nazwę z urządzenia, a gdy jej nie ma — model. Uwaga: nazwy nadane w aplikacji Shelly są tylko
w chmurze, w urządzeniach jest `null`, więc nazwy w praktyce wpisuje użytkownik. Kanał już dodany → 409.
Urządzenie z hasłem, Gen1, bez pomiaru albo nieznany `component` → 400 z opisem.

### Wyszukiwanie — `/api/v1/energy/discovery`

| Metoda | Ścieżka | Body | Opis |
|---|---|---|---|
| POST | `/discovery/scan` | `{"cidr": "192.168.1.0/24"}` albo puste | skan zakresu (domyślnie `energy.shelly.scan-cidr`) |
| POST | `/discovery/probe` | `{"ip": "192.168.1.176"}` | jedno urządzenie; brak Shelly → 400 |

To POST, bo przy okazji aktualizują adres i `lastSeenAt` urządzeń już dodanych. Odpowiedź (`DiscoveredMeter`):

```json
{ "shellyId": "shelly2pmg3-80b54e2e775c", "ip": "192.168.1.204", "mac": "80B54E2E775C",
  "model": "S3SW-002P16EU", "app": "S2PMG3", "gen": 3, "firmware": "1.4.0", "name": null,
  "support": "SUPPORTED", "idPowerMeter": 7,
  "channels": [ { "component": "switch:0", "name": null, "powerW": 6.0, "energyTotalWh": 10.0, "idMeterChannel": null },
                { "component": "switch:1", "name": null, "powerW": 0.0, "energyTotalWh": 5.0, "idMeterChannel": 31 } ] }
```

`support`: `SUPPORTED`, `AUTH_REQUIRED` (włączone hasło lokalne), `UNSUPPORTED_GEN1`, `NEEDS_CALIBRATION` (ma pomiar,
ale komponenty mają flagę `uncalibrated` i brak `apower`, np. Plus RGBW PM przed kalibracją), `NO_METERING` (Presence, kamera). `idMeterChannel != null` = kanał już dodany. `powerW` pomaga rozpoznać
urządzenie, np. gniazdko pobierające 300 W to komputer.

Dozwolone są tylko sieci prywatne (10/8, 172.16/12, 192.168/16) i najwyżej `/22`. Backend nie może posłużyć do
odpytywania hostów w internecie. Skan `/24` trwa ok. 6 s (zmierzone w sieci domowej: 18 urządzeń Shelly, 15 z
pomiarem, 16 kanałów).

## Etap 2 — historia zużycia

### Kolektor (`EnergyCollectorService`)

- Co 5 minut (`energy.collector.interval-ms`) odczytuje `Shelly.GetStatus` każdego urządzenia z aktywnymi kanałami
  (jedno zapytanie na urządzenie). Różnicę narastającego licznika `aenergy.total` od poprzedniego odczytu rozkłada na
  godziny proporcjonalnie do czasu (`energy_hourly`, sumowanie przez `ON DUPLICATE KEY UPDATE`).
- **Przerwy nie gubią energii.** Synology jest wyłączone 23–6, ale licznik w urządzeniu liczy dalej, więc pierwsza
  różnica rano obejmuje całą noc. Jest rozkładana równo na godziny przerwy i oznaczana `estimated`. Dokładne są sumy
  dzienne, miesięczne i koszty. Szacunkiem jest tylko rozkład w nocy, który i tak jest płaski (z eksportu: 87–162 Wh
  na godzinę). Symulacja G12 jest dokładna, bo 23–6 leży w całości w tańszej strefie.
- **Zerowanie licznika** (spadek wartości): liczymy od zera i oznaczamy `estimated`. Dokumentacja tego nie opisuje,
  ale w praktyce licznik przetrwał restart: urządzenia działały 76 dni, a licznik komputera miał więcej, niż dało
  się zużyć przez ten czas.
- **Różnica niemożliwa fizycznie** (> 4,5 kW średnio przez cały odcinek, np. po podmianie urządzenia): nowy punkt
  odniesienia, energia nie jest liczona.
- **Inne urządzenie pod adresem** (inny MAC) albo brak odpowiedzi: najwyżej co 30 minut skan sieci i wyszukanie
  urządzenia po ID (`energy.collector.rescan-interval-minutes`).
- Punkt odniesienia (`last_energy_total_wh`, `last_reading_epoch` w `energy_meter_channel`) ustawia dodanie kanału,
  potem tylko kolektor (JDBC). W JPA kolumny mają `updatable = false`, żeby zapis kanału z API nie nadpisał
  świeższego odczytu, bo inaczej ta sama energia zostałaby policzona dwa razy.
- Czas w `energy_hourly` to epoch UTC (pełne godziny). Grupowanie po dniach i miesiącach w czasie polskim robi Java,
  bo MySQL 5.7 na serwerze może nie mieć tabel stref.
- Heartbeat: `homeoffice_job_last_run_timestamp_seconds{job="energy_collector"}`.

### Import eksportów z Shelly Cloud (`EnergyHistoryImportService`)

- Panel control.shelly.cloud → Energia → Historia → „⋯” → Pobierz daje CSV z kilkoma sekcjami. Czytamy tylko
  „Pokoje na przestrzeni czasu”. **Per urządzenie eksport ma tylko sumę całego okresu**, więc historia z chmury
  jest tylko na poziomie pokoi.
- Rozdzielczość zależy od okresu wybranego w panelu: 24 h → godziny, do ~30 dni → dni, dłużej → miesiące. Plik
  miesięczny jest odrzucany z podpowiedzią. Godziny sumujemy do dni.
- Pokoje dopasowujemy po nazwie (bez wielkości liter i polskich znaków). Nieznane trafiają do `unknownRooms`.
- `energy_room_daily_import`: przy ponownym wgraniu dnia zostaje **większa** wartość, bo skrajne dni eksportu bywają
  niepełne (np. 11.11 = 5,4 kWh przy typowych ~10), a ostatnie godziny mają `N/A`.

### API

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET | `/consumption?from=&to=&granularity=HOUR\|DAY\|MONTH[&idMeterChannel=]` | per kanał: `[{idMeterChannel, periodStart, energyWh, estimated}]`; zakres najwyżej 31 / 400 / 3660 dni; `idMeterChannel` zawęża do jednego kanału (zapytanie w bazie, szczegóły urządzenia), nieznany kanał = `[]`; okresy bez danych są pomijane |
| GET | `/consumption/rooms?from=&to=` | dziennie per pokój: `[{idRoom, day, energyWh, source, estimated}]`; dni przed pierwszym pełnym dniem kolektora z importu (`CLOUD_IMPORT`), potem z pomiarów (`COLLECTOR`, wg **obecnego** pokoju kanału); `idRoom: null` = bez pokoju |
| POST | `/history/import` (multipart `file`) | `{from, to, days, rooms, unknownRooms}` |

Usunięcie kanału usuwa jego historię (`ON DELETE CASCADE`). Bezpieczniej wyłączyć pomiar (`active: false`).

## Etap 3 — na żywo i cykle

### Odczyt (`LivePowerService`)

- Własny wątek `energy-live` odczytuje równolegle wszystkie urządzenia z aktywnymi kanałami (`readStatuses`): co **2 s**,
  gdy w ostatniej minucie ktoś odpytał `/live`, a co **10 s** w tle (to wystarcza do cykli i zdarzeń). W sieci domowej
  jeden odczyt 15 urządzeń trwa 150–300 ms. Przeglądarka nigdy nie pyta urządzeń bezpośrednio, więc niezależnie od
  liczby otwartych kart jest jeden odczyt.
- W pamięci są próbki z ostatnich 60 min (najwyżej 2000) i 200 ostatnich zdarzeń. Po restarcie bufor jest pusty,
  a klient dostaje `gap=true`.
- Stan kanału: `WORKING` (moc ≥ próg „pracuje”), `STANDBY` (> 0,5 W), `OFF`, `OFFLINE` (urządzenie nie odpowiedziało
  3 razy pod rząd albo pod adresem jest inne urządzenie — inny MAC).
- „Dziś” = godziny dzisiejsze z `energy_hourly` + przyrost licznika od ostatniego odczytu kolektora. Pamięć podręczna
  (kanały i dzisiejsze godziny) jest odświeżana co minutę. Najpierw czytane są godziny, potem kanały, więc przy wyścigu
  z kolektorem wynik jest najwyżej chwilowo zaniżony, nigdy zawyżony. Koszt liczony jest wg
  `energy.price.marginal-gross-per-kwh` (0,9743 zł brutto z rachunku), dopóki etap 4 nie doda cennika.
- Włączony przez `energy.live.enabled` (domyślnie tak jak kolektor, czyli tylko Synology). Na EC2 `/live` zwraca **503**
  z komunikatem (`EnergyLiveUnavailableException`, bez stack trace'u w logach).

### Cykle (`CycleDetector`, tabela `energy_cycle`, V21)

- Tylko kanały z `trackCycles = true` (`PUT /channel/{id}`, domyślnie wyłączone). Ruter, Synology czy lodówka
  dawałyby bezsensowne cykle.
- Start: moc ≥ próg. Zdarzenie `CYCLE_START` pojawia się dopiero po 1 min, żeby krótkie skoki nie były cyklami.
  Koniec: 5 min poniżej progu (przerwy pralki i zmywarki), a cykl kończy się w chwili spadku. Ponad 12 h = urządzenie
  pracujące stale, cykl porzucony. Energia cyklu = różnica licznika (dokładna niezależnie od odstępu odczytów).
- Minimalna energia cyklu (`energy.live.min-cycle-energy-wh`, domyślnie 5 Wh): `CYCLE_START` dopiero, gdy od startu
  minęła minuta **i** zużyto co najmniej tyle energii, a cykl, który zużył mniej, nie ma zdarzeń i nie jest zapisywany.
  Bez tego krótkie doładowania stacji odkurzacza (30 W przez minutę = 0,5 Wh) dawały cykle „0,00 kWh · 0,00 zł”.
- Opis `CYCLE_END`: energia poniżej 1 kWh w Wh („0,5 Wh”, „72 Wh”), wyżej w kWh; koszt poniżej grosza jako „< 0,01 zł”.
- Zakończony cykl jest zapisywany w bazie (`GET /cycle`). Trwający jest widoczny w `/live` (`cycle` przy kanale).
  Cykl trwający w chwili restartu albo wyłączenia Synology przepada.
- Zdarzenia: `CYCLE_START`, `CYCLE_END` (czas, kWh, zł), `HIGH_POWER` (≥ 2 kW, z histerezą), `OFFLINE`, `ONLINE`.

### API

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET | `/live[?after=<cursor>]` | `{source, generatedAt, cursor, gap, intervalMs, house:{powerW, todayWh, todayCostPln}, rooms:[{idRoom, powerW}], channels:[{id, name, idRoom, state, powerW, voltage, current, todayWh, lastSeenAt, cycle:{startedAt, energyWh, costPln}}], samples:[{seq, at, powerW:{idKanału: W}}], events:[{seq, at, type, idMeterChannel, message}]}`; czasy w ms epoch |
| GET | `/cycle?from=&to=[&idMeterChannel=]` | `[{id, idMeterChannel, startedAtEpoch, endedAtEpoch, energyWh, peakPowerW}]` (czasy w s epoch) |

Pierwsze zapytanie bez `after` zwraca całe okno próbek i 20 ostatnich zdarzeń. Kolejne, z `after=cursor`, zwracają
tylko nowe. Gdy `gap=true`, klient zaczyna od nowa.

## Etap 4 — cennik i rachunki

**Rachunki są tylko do analizy.** Płatność rachunku obsługuje moduł Finanse (Opłaty), więc nie ma tu statusu
zapłaty ani powiązania z transakcjami. Enea wystawia tylko rozliczenia co 2 miesiące, bez faktur prognozowych.

### Cennik (`energy_tariff`, `energy_tariff_component`, V22)

- Wersja cennika = taryfa (`G11`) + data obowiązywania. Obowiązuje do dnia przed następną wersją tej samej taryfy
  (`validTo` jest wyliczane). Zmiana ceny to nowa wersja, więc stare rachunki są sprawdzane po starych cenach.
- Składnik: nazwa, `category` SALE/DISTRIBUTION, `billing` PER_KWH/PER_MONTH, `zone` ALL/DAY/NIGHT, cena netto
  (4 miejsca po przecinku), VAT. Wyliczane: `marginal(Net|Gross)PerKwh` (suma za kWh, strefa całodobowa) i
  `fixed(Net|Gross)PerMonth`. Dla rachunku 11.11.2026: 0,7921 / **0,9743** zł za kWh oraz 34,46 / 42,39 zł miesięcznie.
- `POST /tariff/from-bill/{idBill}[?validFrom=]` tworzy wersję z cen ostatniego podokresu rachunku. Domyślnie
  obowiązuje od dnia po przedostatniej dacie podokresu: pozycje 30.09 i 11.11 dają cennik od 01.10.
- Widok na żywo bierze cenę kWh z cennika `energy.tariff.name` (G11) obowiązującego dziś. Stała
  `energy.price.marginal-gross-per-kwh` jest używana tylko wtedy, gdy cennika nie ma.

### Rachunki (`energy_bill`, `energy_bill_reading`, `energy_bill_line`, V22)

- **Odczyt PDF / zdjęcia przez Claude** (`POST /bill/parse`, multipart `file`, do 20 MB). Nic nie zapisuje, zwraca
  podgląd z kontrolą i uwagami modelu (`notes`). `BillClaudeExtractorAdapter` działa jak przy harmonogramie kredytu:
  surowy HttpClient, `json_schema`, `fallbacks: default`, model `energy.bill.model` (`claude-opus-5-5`). W prompcie
  jest pułapka formatu Enea: **wskazania licznika mają kropkę jako separator tysięcy** („12.521” = 12 521), a ceny
  przecinek dziesiętny („0,5030”). Pomijane są wiersze z ilością i należnością 0. Pozycje każdego podokresu
  zostają osobno.
- Oryginał PDF frontend wgrywa istniejącym `POST /api/v1/file/ENERGY_BILLS` (nowy `Module.ENERGY_BILLS`) i podaje
  adres w `fileUrl`. Usunięcie rachunku albo zmiana pliku usuwa stary plik z S3.
- Unikalny okres (`period_from`, `period_to`), duplikat = 409. Okres nachodzący na inny rachunek daje ostrzeżenie.
- **Kontrola (`BillValidator`, niczego nie blokuje)**: ilość × cena = należność (±0,01 zł); wskazanie bieżące −
  poprzednie (× mnożna) = ilość; suma odczytów = zużycie; każda opłata za kWh obejmuje całe zużycie; suma pozycji =
  razem netto (±0,02); VAT i brutto, jeśli są; **cena każdej pozycji vs cennik obowiązujący w dniu pozycji**
  (dopasowanie po nazwie bez wielkości liter i polskich znaków, jednostce i strefie); informacja r/r z „analogicznego
  okresu”. Wynik: `checks: [{level: OK|WARNING|INFO, message}]`.
- **Porównanie z pomiarami** (`comparison`): suma `GET /consumption/rooms` (kolektor + import z chmury) w dniach
  rachunku. Gdy wszystkie dni mają dane, liczone są też `unmeasuredKwh` (płyta i obwody bez pomiaru) oraz
  `coveragePercent`.

### API

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET / POST | `/tariff` | lista (najnowsze wersje pierwsze, z cenami wyliczonymi) / nowa wersja |
| GET / PUT / DELETE | `/tariff/{id}` | składniki zastępowane w całości przy `PUT` |
| POST | `/tariff/from-bill/{idBill}[?validFrom=]` | wersja z cen rachunku |
| GET / POST | `/bill` | lista (najnowsze pierwsze) / zapis → `BillAnalysisDto` |
| GET / PUT / DELETE | `/bill/{id}` | `GET` i `PUT` zwracają `{bill, checks, comparison, notes}` |
| POST | `/bill/parse` (multipart `file`) | odczyt przez Claude → podgląd, nic nie zapisuje; 503 przy błędzie Claude |
| POST | `/bill/check` | kontrola rachunku z formularza (po poprawkach w podglądzie), nic nie zapisuje |

## Etap 5 — odczyty licznika i Pulpit

### Odczyty (`energy_meter_reading`, V23, `MeterReadingService`)

- Ręczne odczyty głównego licznika: data, opcjonalna godzina (bez godziny = koniec dnia, jak odczyty z rachunków),
  wskazanie, notatka. **Odczyty z rachunków nie są kopiowane**: lista łączy tabelę ręcznych odczytów
  z `energy_bill_reading`, dodaje punkt startowy każdego rachunku (wskazanie poprzednie z dniem przed początkiem
  okresu) i usuwa duplikaty po dacie i wskazaniu. Odczyty z rachunku są tylko do odczytu.
- Kontrola przy zapisie: wskazanie nie może być mniejsze niż we wcześniejszym odczycie ani większe niż
  w późniejszym (400 z datą tego odczytu), a data nie może być w przyszłości.
- Przedziały między kolejnymi odczytami: zużycie, dni, kWh na dzień i suma pomiarów
  (`FindConsumptionUseCase.measuredBetween`). Pełne dni pochodzą z danych dziennych (import z chmury albo
  kolektor), niepełne dni na końcach z godzin kolektora. Gdy pomiary obejmują cały przedział, dochodzą
  `unmeasuredKwh` i `coveragePercent`. Ujemne zużycie (wymiana licznika albo błąd) jest pokazywane bez porównania.

### Pulpit (`GET /dashboard`, `EnergyDashboardService`)

- **Okres:** dzień po końcu ostatniego rachunku, o tej samej długości (61 dni). Gdy rachunku za kolejny okres
  jeszcze nie ma, okres przesuwa się tak, żeby obejmował dziś. Bez rachunków jest to bieżący miesiąc.
- **Zużycie do teraz:** licznik (ostatni odczyt minus wskazanie z końca rachunku) + pomiary Shelly po odczycie
  podzielone przez pokrycie (pomiary ÷ licznik do odczytu). Bez odczytu: pomiary ÷ pokrycie z ostatniego
  rachunku. Bez żadnych podstaw: same pomiary.
- **Prognoza:** średnia dzienna × długość okresu. Koszt = kWh × cena krańcowa brutto + opłaty stałe brutto
  proporcjonalnie do dni (cennik `energy.tariff.name` obowiązujący dziś). Do tego koszt do dziś.
- **Rok wcześniej:** rachunki pokrywające ten sam okres rok temu (≥ 80% dni), przeskalowane do długości okresu.
- **Pokoje** (`findRoomDaily` od początku okresu), **niezmierzone** (szacunek − pomiary), **6 największych
  odbiorców** (kolektor), **zużycie bazowe** (mediana z 7 nocy średniej mocy wszystkich kanałów w godzinach 1–5,
  z kosztem rocznym).
- **Opłata mocowa:** próg na dany rok wynika ze zużycia z **poprzedniego roku kalendarzowego** (rachunek:
  „Energia zużyta w roku 2025: 3996 kWh”). Pulpit zwraca tę podstawę, progi (`energy.capacity-fee.thresholds-kwh`,
  domyślnie 500 / 1200 / 2800) i prognozę bieżącego roku (rachunki z tego roku proporcjonalnie do dni + średnia
  dzienna bieżącego okresu, przeskalowane na cały rok), która ustali próg na kolejny rok.

### API

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET | `/reading[?from=&to=]` | `[{id, readingDate, readingTime, valueKwh, source: MANUAL\|BILL, idBill, note}]` |
| GET | `/reading/intervals[?from=&to=]` | `[{from, to, days, usageKwh, kwhPerDay, measuredKwh, unmeasuredKwh, coveragePercent, complete}]` |
| POST / PUT / DELETE | `/reading`, `/reading/{id}` | tylko odczyty ręczne: `{readingDate, readingTime, valueKwh, note}` |
| GET | `/dashboard` | `{today, period, consumption, forecast, lastYearKwh, rooms, unmeasuredKwh, topChannels, baseLoad, capacityFee, price}` |

Kwoty Pulpitu (`forecast.costPln`, `topChannels[].costPln` …) i widoku na żywo są liczbami z dwoma miejscami po
przecinku (model do odczytu), a nie `Money`.

## Etap 6 — analizy

- **Cenniki z migracji V24:** G11, G12 i G12w od 1.10.2026 ze stawkami z tabeli niżej (nazwy składników jak na
  rachunku Enea, strefy DAY = dzienna / szczytowa, NIGHT = nocna / pozaszczytowa). Cennika G11 nie trzeba już tworzyć
  z rachunku (wersja z tą samą datą dałaby 409). `TariffSummary` / `TariffDto` mają `nightNetPerKwh` /
  `nightGrossPerKwh`, a w taryfie strefowej `marginal*` to strefa dzienna (wcześniej liczyło tylko składniki
  całodobowe).
- **Symulacja taryf** (`GET /analytics/tariffs?from=&to=`): każda godzina z danych kolektora (wszystkie kanały)
  wyceniona strefą danej taryfy (`TariffZoneSchedule`: G12w z polskimi świętami, `PolishHolidays` z Wielkanocą,
  Bożym Ciałem i Wigilią od 2025; G12 wg `energy.analytics.g12-night-hours`, domyślnie 13–15 i 22–6, bo dokładne
  godziny ustala operator). Zmierzone kWh są przeskalowane do całego mieszkania przez pokrycie pomiarem (pełne
  przedziały odczytów ±90 dni, inaczej ostatni rachunek). Niezmierzona część ma przy tym taki sam rozkład w czasie,
  co jest zapisane w `assumptions`. Opłaty stałe liczone są proporcjonalnie do dni, ceny z cenników obowiązujących
  w dniu `to`. Wynik od najtańszej taryfy, z `differencePln` względem `energy.tariff.name`. Noce bez Synology
  (rozłożone równo) leżą w całości w tańszej strefie obu taryf, więc nie zmieniają wyniku.
- **Mapa cieplna** (`/analytics/heatmap?from=&to=[&idRoom=|&idMeterChannel=]`): 168 komórek (dzień tygodnia 1–7 ×
  godzina), średnia moc = średnia Wh w tej godzinie, `estimatedShare` = udział szacunku (noce bez Synology).
- **Trend zużycia bazowego** (`/analytics/base-load?months=12`): miesięczna mediana średniej mocy w nocy (1–5,
  tylko pełne noce).
- **Statystyki cykli** (`/analytics/cycles?from=&to=`): liczba, średnie kWh, minuty i koszt cyklu, trend średniej
  energii względem poprzedniego okresu tej samej długości.
- **Zmiany zużycia** (`/analytics/changes?days=30`): urządzenia, których średnie dzienne zużycie z ostatnich `days`
  dni różni się o ≥ 10% od `2 × days` dni wcześniej (≥ 0,2 kWh/dzień, dane z ≥ 70% dni w obu oknach), np. lodówka +25%.
- **Opłata mocowa na Pulpicie:** `capacityFee` ma też `currentTier` / `nextYearTier` (granice i opłatę brutto
  miesięcznie), `lowerThresholdKwh`, `kwhToLowerTier` i `yearlySavingsPln`. Stawki progów pochodzą z
  `energy.capacity-fee.monthly-net` (netto, × 1,23). Przy progu > 2800 kWh zejście niżej daje **101,40 zł rocznie**.
  Prognoza roku jest skalowana przez dni pokryte danymi, a nie przez dzień roku, bo rachunki z początku roku mogą
  nie być wpisane.

## Ceny Enea G11 / G12 / G12w (do symulacji w etapie 6)

Zebrane 2026-12-12 z oficjalnych dokumentów. Sprzedaż: „Taryfa dla energii elektrycznej” Enea S.A. dla grup G,
obowiązuje od 1.01.2026, zatwierdzona przez URE 17.12.2025 (ceny bez VAT i bez akcyzy). Dystrybucja: wyciąg z taryfy
Enea Operator na 1.10–31.12.2026. Ceny netto na rachunku zawierają akcyzę 0,005 zł/kWh: sprzedaż G11 0,4980 + 0,005 =
**0,5030**, tak jak na rachunku za 12.09–11.11.2026. Wszystkie stawki G11 zgadzają się z tym rachunkiem.

| zł/kWh netto (z akcyzą) | G11 całodobowa | G12 dzienna | G12 nocna | G12w szczytowa | G12w pozaszczytowa |
|---|---|---|---|---|---|
| Energia (sprzedaż) | 0,5030 | 0,5829 | 0,3419 | 0,6568 | 0,3515 |
| Opłata zmienna sieciowa | 0,2456 | 0,2779 | 0,0913 | 0,2702 | 0,0813 |
| Jakościowa + OZE + kogeneracyjna | 0,0332 + 0,0073 + 0,0030 | j.w. | j.w. | j.w. | j.w. |
| **Razem netto** | **0,7921** | **0,9043** | **0,4767** | **0,9705** | **0,4763** |
| **Razem brutto (VAT 23%)** | **0,9743** | **1,1123** | **0,5863** | **1,1937** | **0,5858** |

| zł/mies. netto, układ 3-fazowy | G11 | G12 | G12w |
|---|---|---|---|
| Opłata stała sieciowa | 10,41 | 14,56 | 26,23 |
| Opłata mocowa (> 2800 kWh/rok) | 24,05 | 24,05 | 24,05 |
| Opłata abonamentowa | 0 (od 1.10.2026) | 0 | 0 |
| **Razem brutto** | **42,39** | **47,49** | **61,84** |

- **Opłata abonamentowa nie jest naliczana od 1.10.2026** (rozporządzenie Ministra Energii z 3.09.2026). Stąd
  0,0000 zł na rachunku. To prawidłowa stawka, a nie błąd (wcześniej 1,92 zł/mies. przy okresie 2-miesięcznym).
- **Progi opłaty mocowej** (netto zł/mies., wg zużycia rocznego): < 500 kWh: 4,29; 500–1200: 10,31; 1200–2800: 17,18;
  > 2800: 24,05. Zejście poniżej 2800 kWh oszczędza 6,87 zł netto (8,45 zł brutto) miesięcznie, czyli ok. 101 zł/rok.
- **Strefy (taryfa Enea Operator):**
  - G12w: szczyt w dni robocze pon.–pt. 6:00–21:00; poza szczytem pon.–pt. 21:00–6:00 oraz całe soboty, niedziele
    i święta;
  - G12: strefa nocna to 10 godzin: 8 kolejnych godzin spośród 22:00–7:00 i 2 kolejne godziny spośród 13:00–17:00.
    **Dokładne godziny zegarowe ustala Operator**. Najczęściej podawane 13:00–15:00 i 22:00–6:00 nie są potwierdzone
    w dokumencie Enea, więc w symulacji muszą być konfigurowalne.
- **Kiedy G12/G12w się opłaca** (przy ~336 kWh/mies., razem z wyższymi opłatami stałymi): G12, gdy w tańszej strefie
  jest ≥ ok. 29% zużycia; G12w, gdy ≥ ok. 46%.
- **Taryfa na 2027:** na 12.12.2026 jeszcze niezatwierdzona (URE zwykle publikuje ok. 17.12). Nieoficjalnie: bez
  podwyżek u sprzedawców państwowych. Po publikacji trzeba dodać nowe wersje cenników od 1.01.2027.

## Shelly — co odczytujemy (Gen2+/Gen3, lokalnie, bez hasła)

- `GET /shelly`: `id`, `mac`, `model`, `gen`, `ver`, `app`, `auth_en`. Gen1 odpowiada innym formatem (`type`, bez `gen`).
- `GET /rpc/Shelly.GetStatus`: kanałem pomiarowym jest każdy komponent `nazwa:N` z polem `apower` (`switch:N`,
  `pm1:N` — PM Mini, bez `output`; `light:N`…). `aenergy.total` jest w **Wh**, `aenergy.by_minute` w **mWh**.
- `GET /rpc/Shelly.GetConfig`: `sys.device.name` i `<komponent>.name` — zwykle `null`.
- Dokumentacja nie mówi, czy `aenergy.total` zeruje się przy restarcie albo aktualizacji. Kolektor (etap 2) musi
  traktować spadek licznika jak zerowanie, a nie jak ujemne zużycie.
- Shelly Cloud Control API **nie ma** listy urządzeń konta ani pokoi (tylko status po podanych ID, maks. 10 w zapytaniu,
  1 zapytanie/s), więc import nazw i pokoi z chmury nie jest możliwy przez udokumentowane API.

## Konfiguracja

| Właściwość | Domyślnie | Opis |
|---|---|---|
| `energy.shelly.scan-cidr` | `${ENERGY_SCAN_CIDR:192.168.1.0/24}` | domyślny zakres skanu |
| `energy.shelly.timeout-ms` | `1500` | limit jednego zapytania do urządzenia |
| `energy.shelly.scan-parallelism` | `64` | równoległe zapytania przy skanie (wirtualne wątki) |
| `energy.collector.enabled` | `${ENERGY_COLLECTOR:false}` | kolektor; `true` tylko na Synology |
| `energy.collector.interval-ms` | `300000` | odstęp między odczytami |
| `energy.collector.rescan-interval-minutes` | `30` | najczęstszy skan sieci w poszukiwaniu niedostępnego urządzenia |
| `energy.live.enabled` | `${ENERGY_LIVE:${ENERGY_COLLECTOR:false}}` | widok na żywo i cykle |
| `energy.live.fast-interval-ms` / `slow-interval-ms` | `2000` / `10000` | odczyt przy oglądaniu / w tle |
| `energy.live.high-power-w` | `2000` | próg zdarzenia „duża moc” |
| `energy.live.min-cycle-energy-wh` | `5` | cykl, który zużył mniej, nie jest cyklem |
| `energy.tariff.name` | `G11` | taryfa, której cennik liczy koszty na żywo |
| `energy.price.marginal-gross-per-kwh` | `0.9743` | cena krańcowa brutto, gdy nie ma cennika |
| `energy.bill.model` | `claude-opus-5-5` | model do odczytu rachunków z PDF |
| `energy.capacity-fee.thresholds-kwh` | `500,1200,2800` | progi opłaty mocowej (zużycie roczne) |
| `energy.capacity-fee.monthly-net` | `4.29,10.31,17.18,24.05` | stawki netto zł/mies. kolejnych progów |
| `energy.analytics.g12-night-hours` | `13,14,22,23,0,1,2,3,4,5` | godziny strefy nocnej G12 (sprawdź w eBOK Enea) |
| `energy.analytics.compare-tariffs` | `G11,G12,G12w` | taryfy w symulacji |

## Lista kontrolna testów przed commitem

Ścieżki względem `/api/v1/energy`. Testy na PC w sieci domowej (192.168.1.x), backend lokalnie, frontend z Vite.

### 0. Przygotowanie
- [ ] Pamiętaj: dev i prod mają **wspólną bazę**, więc pierwszy start wykona migracje V18–V24 na produkcji
      (tylko dodają tabele, rolę i cenniki; cofnięcie wymaga ręcznego SQL).
- [ ] Start backendu (`-Dspring-boot.run.profiles=dev`) bez błędów, w logu: Flyway `V18`…`V24` zastosowane,
      `Energy collector ENABLED|disabled`, `Energy live view ENABLED|disabled`. Szczególnie sprawdź brak
      `MultipleBagFetchException` (encje rachunków).
- [ ] Do testów kolektora i widoku na żywo: `ENERGY_COLLECTOR=true`, ale **tylko dopóki Synology działa na starej
      wersji** (dwa kolektory = podwójna historia). Do odczytu PDF: `CLAUDE_API_KEY`.
- [ ] Użytkownik testowy ma `ROLE_ENERGY` z `ENERGY_READ/WRITE/DELETE` (albo jest adminem). Użytkownik bez roli
      dostaje 403.

### 1. Pokoje i urządzenia (etap 1)
- [ ] `POST /room` ×5 (Salon, Kuchnia, Stasiu, Łazienka, Korytarz) → 201; `POST /room` „salon” → 409 „Taki pokój
      już jest”.
- [ ] `POST /discovery/scan` (puste body) w ~6 s zwraca ok. 18 urządzeń; Camera i Presence jako `NO_METERING`,
      Plus RGBW PM jako `SUPPORTED` z `light:2` i `light:3` (po kalibracji); 2PM z dwoma kanałami; `powerW` > 0 przy
      pracujących urządzeniach.
- [ ] `POST /discovery/scan {"cidr":"8.8.8.0/24"}` → 400 (tylko sieci prywatne); `{"cidr":"192.168.0.0/21"}` → 400.
- [ ] `POST /discovery/probe {"ip":"192.168.1.176"}` zwraca jedno urządzenie; nieistniejący adres → 400.
- [ ] `POST /channel` z kilkoma urządzeniami (nazwy, pokoje, dla lamp LED próg 1–10 W) → 201; ponowne dodanie
      tego samego kanału → 409; jedno złe IP na liście → 400 i nic nie zapisane.
- [ ] `GET /room` pokazuje `channelCount`; `PUT /channel/{id}` (zmiana pokoju, nazwy, `trackCycles: true` dla
      pralki, zmywarki, piekarnika); `DELETE /room/{id}` zostawia jego urządzenia „bez pokoju”.
- [ ] Ponowny skan: dodane kanały mają `idMeterChannel`, a `lastSeenAt` urządzeń się odświeża.

### 2. Historia (etap 2)
- [ ] Po ≥ 10 min z włączonym kolektorem: w logu brak błędów `Energy collector`; `GET /consumption?from=dziś&to=dziś&granularity=HOUR`
      zwraca wpisy dla dodanych kanałów.
- [ ] Prometheus: `homeoffice_job_last_run_timestamp_seconds{job="energy_collector"}` rośnie.
- [ ] `POST /history/import` z eksportem 30-dniowym → `days` ≈ 150, `rooms` = 5, `unknownRooms` puste. Eksport
      3-miesięczny → 400 z podpowiedzią. Eksport 24 h → zsumowany do dni.
- [ ] `GET /consumption/rooms?from=2026-11-11&to=dziś`: dni sprzed startu kolektora mają `source: CLOUD_IMPORT`,
      a od pierwszego pełnego dnia kolektora `COLLECTOR`.
- [ ] Następnego dnia rano (po nocy z wyłączonym Synology): godziny 23–6 są obecne z `estimated: true`, a suma
      dnia jest zbliżona do panelu Shelly.

### 3. Na żywo i cykle (etap 3)
- [ ] `GET /live` (bez `after`): moc kanałów, `house.powerW` zbliżone do panelu Shelly, `intervalMs` = 2000;
      kolejne `GET /live?after=<cursor>` zwracają tylko nowe próbki.
- [ ] Po minucie bez odpytywania odczyty zwalniają do 10 s (`intervalMs` w odpowiedzi po powrocie = 2000).
- [ ] Wyłącz z gniazdka urządzenie (np. lampę): po ~6 s stan `OFFLINE` i zdarzenie `OFFLINE`, po włączeniu `ONLINE`.
- [ ] Cykl pralki albo zmywarki (z `trackCycles`): `CYCLE_START` po minucie, w trakcie `cycle.energyWh` rośnie,
      po 5 min przerwy `CYCLE_END`; `GET /cycle?from=dziś&to=dziś` zwraca cykl z energią zgodną z panelem Shelly.
- [ ] Czajnik albo piekarnik ≥ 2 kW → zdarzenie `HIGH_POWER`.

### 4. Rachunki i cennik (etap 4)
- [ ] `GET /tariff` zwraca G11, G12, G12w od 2026-10-01 (z V24): G11 `marginalGrossPerKwh` 0,9743,
      `fixedGrossPerMonth` 42,39; G12 1,1123 / noc 0,5863 / 47,49; G12w 1,1937 / 0,5858 / 61,84.
- [ ] `POST /bill/parse` z PDF rachunku za 12.09–11.11.2026: okres, 672 kWh, 601,22 zł netto, dwa odczyty
      (12 305 → 12 521 → 12 977, a nie 12,521!), 13 pozycji; `checks` bez ostrzeżeń, w tym „Ceny zgodne z cennikiem”
      dla pozycji z 11.11 (pozycje z 30.09 sprawdzane są cennikiem sprzed 1.10, którego nie ma, więc „Pozycji nie ma
      w cenniku” albo informacja o braku cennika jest OK).
- [ ] Wgranie PDF `POST /api/v1/file/ENERGY_BILLS` → `url`; `POST /bill` z `fileUrl` → 201 i `comparison`
      (po imporcie eksportów); drugi zapis tego samego okresu → 409.
- [ ] `PUT /bill/{id}` z poprawioną pozycją → przeliczone `checks`; `DELETE /bill/{id}` usuwa też plik z S3.

### 5. Odczyty i Pulpit (etap 5)
- [ ] `GET /reading` po zapisaniu rachunku: 12 305 (11.09), 12 521 (30.09), 12 977 (11.11) jako `BILL`.
- [ ] `POST /reading` z dzisiejszym odczytem licznika (z godziną) → 201; wskazanie mniejsze niż 12 977 → 400
      z datą 2026-11-11.
- [ ] `GET /reading/intervals`: zużycie 216 / 456 / … kWh, a przy pełnych pomiarach `unmeasuredKwh` (płyta) ok. 15%.
- [ ] `GET /dashboard`: okres 2026-11-12 – 2027-01-11, `consumption.meterKwh` z odczytu, `estimatedKwh`,
      `forecast.kwh` / `costPln`, `rooms` + `unmeasuredKwh`, `topChannels`, `baseLoad` (po kilku nocach),
      `capacityFee.basisKwh` 3996 (rok 2025), `currentTier.monthlyPln` 29,58, `yearlySavingsPln` 101,40.

### 6. Analizy (etap 6)
- [ ] `GET /analytics/tariffs?from=…&to=…` (okres z danymi kolektora): wyniki dla G11, G12 i G12w, `assumptions`
      z pokryciem pomiarem. Sprawdź godziny strefy nocnej G12 w eBOK i ewentualnie popraw
      `energy.analytics.g12-night-hours`.
- [ ] `GET /analytics/heatmap?from=…&to=…`: 168 komórek, wieczory najwyższe; filtr `idRoom` zawęża dane.
- [ ] `GET /analytics/base-load`, `/analytics/cycles?from=&to=` i `/analytics/changes?days=30` zwracają dane albo
      pustą listę (zmiany pojawią się dopiero po ~90 dniach historii kolektora).

### 7. EC2 / instancja bez sieci domowej
- [ ] Bez `ENERGY_COLLECTOR`: `GET /live` → 503 „Widok na żywo działa tylko na serwerze w sieci domowej”,
      a skan zwraca pustą listę. Rachunki, Pulpit i analizy działają normalnie.

### Po testach
- [ ] Commit: zmienione pliki (`application.properties`, `CLAUDE.md`, `ExceptionHandling.java`, `Module.java`,
      `deploy-to-synology.yml`) + nowe (`energy/**` main i test, `V18`–`V24`, `docs/ENERGY.md`)
      + podniesienie wersji MINOR w `pom.xml`.
- [ ] Po wdrożeniu na Synology: wyłącz kolektor lokalny i sprawdź heartbeat `energy_collector` z instancji `synology`.
