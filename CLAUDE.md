# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Stack

- Java 25, Spring Boot 4.1.1 (all starters pinned via `springframework-boot.version`); Spring AI 2.0.0 (`spring-ai-starter-model-anthropic`) for LLM integration
- MySQL via Spring Data JPA; Flyway for schema (`spring.jpa.hibernate.ddl-auto=none`)
- Real MySQL server (dev and prod — same DB on webio.pl) is 5.7.38, below the minimum Hibernate 7's default `MySQLDialect` supports (8.0.0) — uses `hibernate-community-dialects` with `MySQLLegacyDialect` instead
- A few modules were renamed/split in Boot 4: `spring-boot-restclient` (RestTemplateBuilder split out of autoconfigure), `spring-boot-starter-aspectj` (replaces `spring-boot-starter-aop`, same content — spring-aspects + aspectjweaver, used by `@Aspect`/`AuditAspect`)
- Lombok annotation processor path is declared explicitly in `maven-compiler-plugin` — classpath auto-detection fails under JDK 25 in this project
- Maven (wrapper: `./mvnw` on Unix, `mvnw.cmd` on Windows)
- AWS SDK v2 (S3, Textract); `ksef-client` SDK from GitHub Packages (`maven.pkg.github.com/CIRFMF/ksef-client-java`)
- Lombok, ModelMapper, Moneta (JavaMoney), jjwt, iText, pdfbox (PDF text extraction), jsoup, vavr
- Login extras: `spring-security-webauthn` (passkeys), `google-api-client` (Google Sign-In ID-token verification)

## Commands

```bash
./mvnw clean verify              # full build + tests
./mvnw spring-boot:run           # run locally
./mvnw clean package             # build JAR (target/homeoffice-<version>.jar)
./mvnw test -Dtest=StringHelperTest          # single test class
./mvnw test -Dtest=ClassName#methodName      # single test method
```

`spring.profiles.active` is set to `prod` in `application.properties`; override with `-Dspring-boot.run.profiles=dev` or `SPRING_PROFILES_ACTIVE=dev` for local runs. Profile-specific files: `application-dev.properties`, `application-prod.properties`.

Required env vars (all profiles): `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET_KEY`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `KSEF_TOKEN`. Optional: `CLAUDE_API_KEY` (Anthropic key for Spring AI, `spring.ai.anthropic.api-key`, default empty — used by every Claude feature: invoice/loan extraction, book lookup by URL, text book search), `APP_INSTANCE` (name of this deployment in S3 log keys, e.g. `ec2`/`synology`/`local`, default `unknown` — see `logservice/` below), `AWS_REGION` (default `eu-central-1`), `BUCKET_NAME` (default `focik-home`), `HOME_URL`, `DEBUG`, `SCHEDULER_CRON`, `GOOGLE_OAUTH_CLIENT_IDS` (Google Sign-In audience allowlist, has a baked-in default — see `docs/GOOGLE_LOGIN.md`), `WEBAUTHN_RP_ID`/`WEBAUTHN_RP_NAME`/`WEBAUTHN_ALLOWED_ORIGINS` (passkeys — see `docs/PASSKEYS_LOGIN.md`; dev profile overrides `rp-id`/`allowed-origins` to `localhost`/`http://localhost:5173`), `PASSWORD_RESET_FRONTEND_URL` (frontend page the reset-password link points to, default `https://focikhome.netlify.app/reset-password` — separate from `HOME_URL`, which is the S3 bucket base URL, not a frontend page).

Server runs on port **8077**. Timezone is **Europe/Warsaw** (set in Dockerfile and `hibernate.jdbc.time_zone`) — date logic depends on this.

## Architecture

Hexagonal (ports & adapters). Every business module under `src/main/java/net/focik/homeoffice/<module>/` follows:

```
api/             REST controllers, request/response DTOs, mappers
domain/          entities, *UseCase port interfaces, domain services, domain exceptions
infrastructure/  JPA *DbDto entities, Spring Data repos, UseCase adapters (@Repository)
```

Layout inside `infrastructure/` (same in every module):
- `dto/` — JPA `*DbDto` entities (the name stays `dto`, not `entity`).
- `jpa/` — Spring Data repos named `<Entity>DtoRepository` (no `I` prefix) **and** the `<Entity>RepositoryAdapter` classes that implement the `port/secondary` interfaces, annotated `@Repository`.
- `mapper/` — `Jpa*Mapper` classes (domain ↔ `*DbDto`).
- `<technology>/` — one folder per external integration, named after the technology (`s3/`, `claude/`, `csvimport/`, `storage/` …); never `adapter/` and no in-memory/test-profile adapters.

Modules: `goahead` (invoicing/KSef, costs, suppliers/customers), `finance` (purchases, fees, payments, cards, banks, loans, firms), `userservice` (auth, users, roles — also has `application/` layer), `devices`, `library`, `addresses`, `fileService` (S3), `logservice`, `async`, `utils`.

Controllers depend on `*UseCase` interfaces from `domain/`, never on infrastructure adapters directly. Domain services/facades are Spring beans (`@Service`/`@Component`, 100+ classes in `domain/` use `org.springframework`), so domain is **not** Spring-free — but keep Spring out of the *port interfaces* (`port/primary`, `port/secondary`: no `@Component` on interfaces, the bean annotation belongs on the implementing adapter/service) and out of `model/`. Exceptions are custom `*Exception` classes in `domain/`.

### Key cross-cutting pieces

- **`config/Config.java`**: ModelMapper bean with `STRICT` matching strategy and registered `Money`/`BigDecimal` converters; Spring Security setup; ObjectMapper; password encoder. New `Money` fields require new converters here or mapping will fail silently/partially.
- **`config/AwsConfig.java` + `AwsProperties`**: S3 and Textract clients, presigned URL expiry, bucket config.
- **`async/`**: `AsyncTask` JPA entity tracks long-running jobs (status: `QUEUED`/`RUNNING`/`SUCCEEDED`/`FAILED`/`PARTIAL`). Workers like `KsefAsyncWorker`, `PdfAsyncWorker` use `@Async`. Pattern: controller starts job → returns `jobId` immediately → client polls `/status/{jobId}`.
- **`logservice/` (reading logs)** — full docs in `docs/LOGGING.md` (frontend prompt: `docs/LOGGING_FRONTEND_PROMPT.md`): `logback-spring.xml` writes logs in the pattern `%d [%thread] %-5level %logger{36} - %msg%n` to a local rolling file (7 days, **not persisted** — no volume for `/app/logs`) and, outside `dev`, to S3 as `logs/homeoffice-YYYY-MM-DD-<epochMillis>-<instance>.log` (one object per `S3LogAppender` flush, every 100 events / 300 s; `<instance>` comes from env `APP_INSTANCE` — `ec2`/`synology` set in the deploy workflows, `local` default in `docker-compose.yml`, `unknown` if unset; older objects have no suffix and are read as `unknown`). `S3LogAppender` never does network I/O on the logging thread (only its own scheduler thread uploads), and a batch that fails to upload is re-queued at the head of the buffer (capped at ~5M chars, oldest dropped) and retried on the next scheduled flush; its problems are reported via logback's status system, not `System.out`. All instances (EC2, Synology, local Docker) share one bucket/prefix, so the API can filter with `?instance=`, which is resolved from the key without downloading other instances' objects, and every returned entry carries `instance`. `GET /api/v1/logs[/date]` reads through `LogsRepository`: `S3LogsRepositoryAdapter` (`!dev`, history — entries newer than the last flush are not there yet) or `FileLogsRepositoryAdapter` (`dev` only). `LogParser` must match the logback pattern (it once expected Spring Boot's `PID ---` format and silently returned empty lists) and glues stack-trace/continuation lines onto the previous entry. The response is `{entries, truncated}`; `limit` defaults to 1000 (max 5000) and the date range is capped at 7 days. `GET /api/v1/logs/live?after=<cursor>&levels=&limit=` is a "live tail" of **only the instance that serves the request**: `LogbackLiveLogAdapter` is a logback appender attached to the root logger at startup (all profiles) that keeps the last `logs.live.buffer-size` (default 2000) events in an in-memory ring buffer with a growing sequence number (empty after a restart; `LogsController`'s own logs are excluded so polling doesn't feed itself). The client polls every 1-2 s: first call without `after` returns the tail + `cursor`, next calls pass `after=<cursor>`; `gap=true` means entries were evicted or the app restarted since the cursor. Other instances' history comes from S3 (`/date?instance=`), not from live. `GET/PUT /api/v1/logs/levels` and `DELETE /api/v1/logs/levels/{logger}` (`ROLE_ADMIN` only) temporarily change a logger's level on the serving instance, e.g. to DEBUG: `LogLevelsService` remembers the level configured before the first change, reverts to it after the TTL (default 15 min, max 24 h, `logs.levels.default-ttl-minutes`/`max-ttl-minutes`) and logs who changed what. Only loggers under `logs.levels.allowed-prefixes` (default `net.focik.homeoffice`, `org.springframework.security`, `org.hibernate.SQL`, `software.amazon.awssdk`; exposed to the frontend by `GET`) can be changed — never ROOT, because DEBUG floods the live buffer and S3, and can leak sensitive payloads into logs kept 90 days. State is in memory only (a restart = defaults); implemented through Spring's `LoggingSystem` (`SpringLogLevelControl`). Needs `s3:ListBucket` + `s3:GetObject` on `logs/*`; retention of S3 logs is an S3 lifecycle rule (90 days), not app code.
- **Monitoring (Prometheus/Grafana)**: `micrometer-registry-prometheus` exposes metrics at `GET /actuator/prometheus` on the **main port 8077** (no separate management port — nginx publishes `/actuator/**` to the internet and a second port would need `docker run -p` and healthcheck changes). The endpoint is **not public**: `SecurityConfig` requires `ROLE_INTERNAL`, granted by `InternalTokenAuthenticationFilter` from the `X-Internal-Token` header (same `INTERNAL_API_TOKEN` as n8n; a `Authorization: Bearer` header would not work — `JwtAuthenticationFilter` tries to parse it as a JWT). Every metric carries tags `application` and `instance` (= env `APP_INSTANCE`). Custom metrics: `homeoffice.async.tasks{job_type,status}` + `homeoffice.async.tasks.duration` (`AsyncTaskMetrics`, called from `AsyncTaskService.updateTask`, counts each finished job once); `homeoffice_build_info{version}` = 1 (`BuildInfoMetrics`, version from `BuildProperties` via the `build-info` goal of `spring-boot-maven-plugin` — `unknown` when started from the IDE without a Maven build; the version is deliberately a tag of this one gauge, not of every metric). `homeoffice.ksef.operations{operation,outcome}` timer (`KsefMetrics`, wrapped around `KsefService.loginWithToken`/`findInvoices`/`sendInvoices`; `login` is counted only on a real login, not when the cached session token is used) with outcomes `success`, `unauthorized` (HTTP 401 — typically an expired `KSEF_TOKEN`), `auth_rejected` (auth process status >= 400, carried by `KsefResponseException.getAuthStatusCode()`), `error`; a failed login also counts in the operation that triggered it. `homeoffice.ksef.invoices{result=accepted|rejected}` counts invoices per sending session from the session status (`KsefService.doSendInvoices`) — `send_invoices` can succeed while KSeF still rejects some invoices. GoAhead panels live in a separate dashboard (`monitoring/dashboards/goahead.json`). Claude calls made through Spring AI's `ChatModel` (`ClaudeInvoiceExtractorAdapter`, `ClaudeBookScraperAdapter`) publish `gen_ai_client_operation_seconds_*` and `gen_ai_client_token_usage_total{gen_ai_token_type}` on their own (Spring AI's `ChatModelMeterObservationHandler`; confirmed on a live instance — book lookup by URL via Claude showed up in the AI dashboard, no extra `ObservationRegistry` bean needed), while `LoanClaudeExtractorAdapter` and `ClaudeAiMatcher` use a raw `HttpClient` and have no metrics. `homeoffice.email.sent{type=simple|html,result=success|failure}` counts e-mails per message after all retries (`EmailServiceAdapter`; series are registered from startup, also at zero) — sending is `@Async`, so the "processing finished" logs of the reminder/report services only mean e-mails were queued, not delivered; a `535 Authentication failed` shows up as `result=failure` (once `MAIL_PASSWORD` was missing from the deploy workflows, Spring sent the literal `${MAIL_PASSWORD}` as the password). `homeoffice.job.last.run.timestamp{job}` (`config/JobHeartbeat`, Prometheus `homeoffice_job_last_run_timestamp_seconds`) is a heartbeat of the finance cron jobs (`payment_reminder`, `purchase_report_weekly|monthly`, `transaction_report_weekly|monthly`): set to epoch seconds by the `@Scheduled` methods only when the job is enabled (never by manual triggers), so a cron that did not start (host off at 9:00) is visible — alert on `time() - max_over_time(...[14d])`, not on the current value, because the series only appears after the first run following a restart. Not instrumented yet: `S3LogAppender` (created by logback before Spring, so it has no `MeterRegistry`). `http.server.requests` uses a few SLO buckets, not a full histogram (Grafana Cloud Free caps active series at 10k); `uri="UNKNOWN"` in it means a request that never reached a controller (CORS preflight `OPTIONS`, or one rejected in a filter) — a 500 there is a bug in a filter (`JwtAuthenticationFilter` once let `ExpiredJwtException` escape → 500 instead of 401; it now catches `JwtException` and continues unauthenticated, so `JwtAuthenticationEntryPoint` answers 401). Metrics are shipped to Grafana Cloud by **Grafana Alloy**, a separate container per host (`monitoring/` — compose file, `config.alloy`, README; deployed by hand, **not** by the GitHub workflows, because they `docker rm -f` the backend on each deploy). Plan: alerts via n8n webhook plus direct e-mail for "backend down"; frontend later via Grafana Faro.
- **KSef integration** (`goahead/domain/invoice/`): Polish e-invoicing public API. Config via `ksef.config.*` properties (base-uri, token, qr-uri). Token rotates — when KSef calls 401, update `ksef.config.token`. XSD files at repo root (`schemat.xsd`, `ElementarneTypyDanych_v10-0E.xsd`, etc.) define the invoice XML; the JAXB-annotated model (`goahead/domain/invoice/ksef/model/`) is committed source, **not** build-generated — `pom.xml` has no JAXB codegen plugin at all (only the `jakarta.xml.bind-api` runtime dep), so a schema change means manually re-adding a codegen step and hand-merging.
- **Expenses (`BankTransaction`) are recorded on a cash basis, one per cost**: a card `Purchase` becomes an expense only when it is repaid (`PurchaseFacade.updatePurchaseStatus` → `CARD_PAYMENT`, `boughtOnCredit=true` = "cost incurred on a credit card"), a loan/fee installment when it is marked `PAID` (`LOAN_PAYMENT` / `TRANSFER_OUT`). An installment paid **with a credit card** (`PUT /api/v1/finance/loan/installment?idCard=` and `PUT /api/v1/finance/fee/installment?idCard=`, same logic in `LoanFacade` and `FeeFacade`) must not produce both: the facade then creates no transaction, but a `Purchase` on that card linked by `Purchase.idLoanInstallment` / `idFeeInstallment` (system-managed — `updatePurchase` keeps them, the API only returns them; `Purchase.paysInstallment()`); repaying that purchase records the single expense with the loan/fee category (`LoanFacade.TRANSACTION_CATEGORY_ID_LOAN`, `FeeFacade.TRANSACTION_CATEGORY_ID_FEE`). Reverting the installment deletes the purchase while it is unpaid, and is rejected (`InstallmentCardPurchaseAlreadyPaidException`, 400) once it is repaid. `PAID` without `paymentDate` is rejected (400, `LoanNotValidException` / `FeeNotValidException`) before anything is saved — otherwise the installment would be `PAID` with no expense forever, since a later `PAID` → `PAID` update is not a payment. Transactions created before this (`boughtOnCredit` was always `false`) were left as they are.
- **AI-assisted extraction**: Claude via Spring AI parses invoice/loan-proposal PDFs and matches bank transactions to firms — `finance/infrastructure/claude/`, `fileService/infrastructure/claude/` (uses `pdfbox` for text extraction first).
- **Book search by title/author** (`GET /api/v1/library/book/search?title=&author=`, `library/domain/BookSearchService`; full docs in `docs/BOOK_SEARCH.md`): returns candidates (`BookSearchResult`: title, authors, cover, url, source, series), not full books — the client then calls the existing `GET /book/url?url=` for the chosen one. Sources are `BookSearchPort` adapters in `library/infrastructure/<technology>/` (`lubimyczytac/` `@Order(1)`, `bookbeat/` `@Order(2)` — order decides which source wins a duplicate); the service asks all ports sequentially, skips a failing one, dedupes by title+first author, ranks (exact title > contains, + author surname) and caps at 10 — the ranking matters because Lubimyczytac's own order is fuzzy (the right book was 6th). Per-source quirks: Lubimyczytac understands a combined "title author" phrase; **BookBeat's search API does not** (combined query → 0 results, search by title only and compare the author yourself — see `BookbeatAudiobookChecker`); **upolujebooka.pl is behind a Cloudflare challenge** (plain HTTP gets 403 even on `/`, search is a `POST /szukaj.html` with a CSRF token `keyword` field, GET does not search), so it has no search adapter yet. `POST /api/v1/library/book/search/text` (`{"text": "..."}`, max 500 chars, one Claude call per request) takes free/dictated text ("znajdź mi książkę X autora Y"): `ClaudeBookQueryExtractorAdapter` (`BookQueryExtractorPort`) turns it into a `BookQuery` (title, author + optional `editionType`/`ownershipStatus` hints to prefill the add-book form — never guesses an author that was not said), then the same search runs; the response is `{query, candidates, bestMatch}` so the UI can show what was understood (`bestMatch` is one of the candidates that can be preselected, or null when the user should choose: it needs an exact title, a matching author if one was given — so a typo in the surname gives null — and a strictly higher score than the runner-up, which is why "Rodzinny interes" without an author is never a best match: three different books have that title; only the text endpoint has it, `GET /search` stays a plain list), no recognised title → empty candidates (not an error), Claude failure → `BookQueryExtractionException` → 503 (`ExceptionHandling`). Claude only interprets the text; candidate URLs always come from the source adapters. Voice dictation is meant to happen in the browser (Web Speech API), the backend only sees text. `POST /api/v1/library/book/search/image` (multipart field `image`) is the same pipeline from a cover photo: `BookQueryExtractorPort.extractFromImage` sends the image to Claude via Spring AI `Media` (vision) to read title/author only, the result is always `FIND_BOOK` with no form hints, and the response has the `/search/text` shape. The image type is detected from the file signature (`BookController.detectImageType`: JPEG/PNG/GIF/WebP, anything else incl. iPhone HEIC → 415), max 5 MB (Claude's per-image limit) → 413; the frontend is expected to downscale to ~1568 px JPEG before upload. `BookScraperService.findVolumesInSeries` sleeps 1.5–2.5 s between book pages (a series of ~15 volumes used to be ~15 requests in seconds, which got the user blocked by upolujebooka.pl); the scheduled series check additionally starts each series 3 min after the previous one (`LibraryFacade`). Audiobook availability (Legimi/BookBeat/Storytel/Audioteka) is a separate step on an already known book (`AudiobookChecker`). `AudiotekaAudiobookChecker` parses HTML with selectors independent of CSS-module hashes (`[class*=...]`, `a[href*=...]`) — hashed classes such as `teaser_title__hDeCG` change on every frontend build (the old `li.adtk-item` selector silently broke it).
- **Series questions through the same text endpoint** (`BookQueryIntent`: `FIND_BOOK` default, `SERIES_ALL`, `SERIES_UNREAD`, `SERIES_NEXT`; the Claude extractor returns `intent` plus `series` in the nominative): the `POST /book/search/text` response carries `intent` and, for series intents, a `series` section (`status`, `title`, `url`, `options`, `volumes`, `lastRead`, `next`) with empty `candidates`; `FIND_BOOK` responses are unchanged apart from `intent`. `SeriesQueryService` (`SearchSeriesUseCase`) looks the series up among the user's own `Series` (token match tolerant of inflection — "Bezimiennym" ~ "Bezimienny", words up to 4 letters must be equal; an exact title wins, a tie gives `AMBIGUOUS_SERIES` + `options`), takes the first supported url from `Series.url` (a `;;`-separated list with duplicates and sometimes a trailing `;;`; only lubimyczytac.pl `/cykl/ID` and `/seria/ID` are supported, so a series that has only upolujebooka.pl/legimi.pl urls — about 8 of 79 in the author's data, e.g. "Saga o wiedźminie" — answers `NO_SUPPORTED_SOURCE`), fetches all volumes through `SeriesCatalogPort` and overlays the user's books (matched by normalized title, else by volume number if that number is unique in the series; user books the source did not return are appended, so they still count as "last read"). Volume status: `READ` (any edition) > `READING` > `ON_SHELF` > `NOT_IN_LIBRARY`. "Next" = first volume with a number greater than the highest `READ` or `READING` one (a volume being read counts as read, so reading vol. 2 gives `lastRead` = vol. 2 with status `READING` and `next` = vol. 3); numbers can be fractional (15.5, 10.1 — volumes in their own right) and duplicated (English editions), with nothing read it is the first volume ≥ 1 (number 0 is a prequel/extra), `/seria/` pages (publisher series) have no numbers → `NOT_ORDERED`. A Lubimyczytac series page shows only the first 20 books, so `LubimyczytacSeriesCatalogAdapter` pages through `POST /series/getMoreBooks` (form `serieId`, `viewType=cykle` for `/cykl/` and `serie` for `/seria/`, `phrase=`, `sortBy=default`, `page=N`; JSON `data.content` is the same `book-card` HTML as search results, `data.left` the remainder, a page past the end is a 404) with a 0.5–1 s pause between pages and a 6 h in-memory cache (Jack Reacher = 46 books = 3 pages). `FindUserBookUseCase.findUserBooksInSeries` filters by series id because the repository query matches title fragments ("The Frontiers Saga" also catches "... Part 2"). Known gap: `BookController` still sorts `bookInSeriesNo` as a String in `/series/{id}` and `/author/{id}` ("10" before "2"); numeric order exists only in `SeriesQueryService.parseNumber`.
- **Shelf status on the catalog page** (`GET /api/v1/library/book/page`, also `GET /book/series/{id}`): every `BookApiDto` carries `shelfStatus` — the logged-in user's most relevant `ReadingStatus` for that book (`READ_NOW` > `NOT_READ` > `READ`, a book can have several userbook rows, e.g. per edition), `null` when it is not on the shelf. One query per page (`UserBookDtoRepository.findReadingStatusesByUserIdAndBookIds`, projection of book id + status, no entity loading) via `FindUserBookUseCase.findShelfStatusesForBooks`; other endpoints returning `BookApiDto` leave it `null`, and it is ignored on save.
- **Series progress** (`GET /api/v1/library/series`): every `SeriesDto` carries `bookCount` (books of the series in the catalog), `readCount` (distinct books the logged-in user has READ in any edition) and `readNowCount` (distinct books READ_NOW) — two grouped queries per request (`BookDtoRepository.countBooksGroupedBySeries`, `UserBookDtoRepository.countBooksBySeriesAndStatus`), combined in `LibraryFacade.findSeriesProgress` into `SeriesProgress`. Other series endpoints leave them `null`.
- **New volumes of a series** (`library_series_new_volumes`, `V12`; `SeriesNewVolumesService`): checking a source (`POST /api/v1/library/series/{id}/new-volumes/check[?url=]` — no `url` = every supported source of the series; the old `GET /book/series/new/{id}?url=` runs the same logic) scrapes the series page, keeps volumes whose normalized title (`TitleNormalizer`, whole-title equality — the old substring match on joined titles missed short titles) is not in the catalog, and **replaces only that source's rows**, so results of several sources add up instead of the last one winning. `Series.hasNewBooks` = any non-dismissed row left; `checkDate` = last check. A row disappears when a book with the same title is saved in that series (`LibraryFacade.addBook/updateBook` → `onBookSavedInCatalog`) or when a re-check no longer returns it; `DELETE /series/{id}/new-volumes/{volumeId}` marks it (and same-title rows of other sources) `dismissed` — it no longer counts and is not re-added. Reading a book does **not** touch the flag any more (it used to clear it). `GET /series/{id}/new-volumes` lists the stored volumes (`url` = book page, imported with `GET /book/url`). `PUT /series` keeps `checkDate`/`hasNewBooks` from the DB (system-managed). The Friday scheduler checks every series with a supported url (lubimyczytac / legimi / upolujebooka — never AI), including flagged ones. No FK to `library_series` (pre-Flyway table, id type uncertain) — rows are deleted in `deleteSeries`.
- **Security**: JWT (24h access, 7d refresh), `@PreAuthorize("hasAnyAuthority('ROLE_X')")` on controllers. Public endpoints listed in `cors.public-url`. Login also supports Google Sign-In (`POST /api/v1/auth/google` — ID-token verification, never auto-registers accounts, see `docs/GOOGLE_LOGIN.md`) and passkeys/WebAuthn (`/webauthn/**`, `/login/webauthn`, see `docs/PASSKEYS_LOGIN.md`). Passkeys need a **second `SecurityFilterChain`** (`WebAuthnSecurityConfig`, `@Order(1)`, session-based — the main API chain in `SecurityConfig` is `@Order(2)` and stays `STATELESS`); any further extra `SecurityFilterChain` must repeat `.cors(...)` + an explicit `OPTIONS` `permitAll()` itself, or CORS preflight breaks silently (only 401, no CORS headers) even though the global `CorsFilter` bean looks like it should cover everything.
- **Password reset** (`userservice/domain/PasswordResetFacade.java`, `PasswordResetToken` entity, `password_reset_tokens` table from `V8__add_password_reset_tokens.sql`): `POST /api/v1/auth/forgot-password` (always `200 OK`, never reveals whether the e-mail exists) emails a link built from `app.password-reset.frontend-url` with a one-time token; `POST /api/v1/auth/reset-password` consumes it. Only the SHA-256 hash of the raw token is stored (`token_hash`), TTL 30 min, single-use (`used_at`), and a new request invalidates the user's other unused tokens. Resetting the password does **not** revoke already-issued JWTs (stateless, no blacklist) — existing sessions stay valid until they expire naturally. Password policy regex lives in `UserConstant.PASSWORD_POLICY`, shared with `IChangePasswordUseCase`.

### UseCase Pattern (Ports & Adapters)

Every business operation is exposed through a **UseCase interface** (port) in `domain/*/port/primary/`:

```java
// Port interface (domain layer)
public interface GetCardUseCase {
    Card findById(int id);
    List<Card> findByStatus(ActiveStatus status);
}

// Implementation (domain component, not infrastructure)
@Component
public class CardFacade implements AddCardUseCase, UpdateCardUseCase, 
                                   GetCardUseCase, DeleteCardUseCase {
    private final CardService cardService;
    // Aggregates multiple UseCase interfaces, delegates to service
}

// Usage in controller
@RestController
public class CardController {
    private final GetCardUseCase getCardUseCase; // Inject the port, not the impl
}
```

**When to use Facade vs. direct Service implementation:**
- **Use Facade**: Aggregates multiple UseCase interfaces (CRUD operations) or complex orchestration
- **Use Service implementing UseCase directly**: Single UseCase with domain logic (e.g., `GenerateBankTransactionReportUseCase`)

**Do not use Facade if:**
- You have a single UseCase interface
- Service only delegates to other UseCase ports without aggregation logic
- No orchestration needed between multiple operations

Example of unnecessary Facade:
```java
// ❌ Don't do this
public class BankTransactionFacade implements GenerateBankTransactionReportUseCase {
    private final BankTransactionReportService service;
}

// ✅ Do this instead
public class BankTransactionReportService implements GenerateBankTransactionReportUseCase {
    private final GetBankTransactionUseCase getBankTransactionUseCase;
    // Direct implementation without intermediary
}
```

Controllers always depend on `*UseCase` port interfaces from `domain/`, never on `*Service` or `*Facade` directly.

Keep ports focused: one `*UseCase` set per aggregate (e.g. `devices` has separate `FindDeviceTypeUseCase`/`SaveDeviceTypeUseCase`, not extra methods on `FindDeviceUseCase`). A module must reach another module's functionality through its `port/primary` use case (e.g. `SaveFileUseCase.downloadAndSaveImage`), never through that module's `port/secondary` repository.

### Conventions to follow

- Always use Moneta `Money` for currency, never `double` or raw `BigDecimal` in domain.
- ModelMapper is `STRICT` — DTO and domain field names must match exactly; add explicit converters for type mismatches.
- DB schema changes go in `src/main/resources/db/migration/V{next}__{description}.sql` (Flyway) — `{next}` is a plain incrementing integer, **unrelated to the `pom.xml` project version**. Do **not** rely on Hibernate auto-DDL. DB predates Flyway (`baseline-version=0`); the pre-Flyway schema (e.g. `users`) isn't captured in any migration file.
- Long operations follow the async-task pattern; do not block HTTP threads on KSef calls or PDF generation.
- Match the hexagonal layering in any new module — put the port interface in `domain/`, the adapter in `infrastructure/`.
- Inject `*UseCase` port interfaces in controllers, not `*Service` or `*Facade` implementations.

## Versioning

Before creating a git commit, bump the project `<version>` in `pom.xml` (the top-level `<project><version>`, **not** the `<parent><version>` — that one pins the Spring Boot BOM) according to Semantic Versioning, based on what the commit actually changes:

- **MAJOR** (`X.0.0`, reset MINOR and PATCH to 0): breaking changes — removed/renamed public `*UseCase` ports or REST endpoints, incompatible request/response DTO changes, a DB schema change with no backward-compatible migration path.
- **MINOR** (`x.Y.0`, reset PATCH to 0): new backward-compatible functionality — a new endpoint, new `*UseCase`, new module, new optional feature/config flag.
- **PATCH** (`x.y.Z`): bug fixes, internal refactors, dependency bumps, test-only changes — anything that doesn't change a public contract.

Skip the bump when the commit touches only non-shippable files with no effect on the built JAR: `.github/workflows/`, `CLAUDE.md`, other docs (incl. `docs/`), IDE/editor config, `docker-compose.yml`, local dev scripts under `scripts/`.

Bump exactly one level per commit, and fold the `pom.xml` change into the same commit as the rest of the diff — never a separate "bump version" commit. When unsure which level applies (e.g. a change could read as either MINOR or PATCH), ask rather than guessing.

## Documentation upkeep

After a non-trivial change (new dependency, new config/env var, new architectural pattern, a new
gotcha worth remembering, or a fix to something this file already claims incorrectly), check
whether `CLAUDE.md` (or the relevant file under `docs/`) needs updating too, and fold that into
the same commit — don't wait to be asked. Stale docs that confidently state the wrong thing
(wrong versions, wrong class locations, invented behavior — see the `AGENTS.md` cleanup) are
worse than no docs, since they actively mislead the next session instead of just staying silent.
Routine CRUD additions, internal refactors, and bug fixes with no behavior change visible outside
the code don't need a doc update — this is for changes that shift what a future Claude session
needs to know to work in this repo correctly.

## Git commits

Never stage or commit untracked files (new files git doesn't already know about) without the user explicitly naming each one first — this applies even to files Claude itself created earlier in the same session (new source files, new docs, new migrations). When asked to commit, only add already-tracked (modified) files by default; call out any untracked files that logically belong with the change and ask before including them, rather than assuming "commit the changes" covers them. `git add -A`/`git add .` are unsafe here for exactly this reason — this repo's working tree routinely carries unrelated untracked local files (scratch docs, debug scripts, local-only property files with real secrets) that must never end up in a commit.

## Deployment

Dockerfile copies whatever single jar exists at `target/homeoffice-*.jar` (wildcard — doesn't need `APP_VERSION` to find it). CI workflows in `.github/workflows/` (`deploy-to-synology.yml`, `ec2.yml`) handle release; they still read the version from `pom.xml` (`<version>`) via `mvn help:evaluate` to tag the Docker image and pass it as the `APP_VERSION` build-arg (used only as a cosmetic `ENV` in the container — not read anywhere in application code).

## Troubleshooting

- **`./mvnw clean verify` / `HomeOfficeApplicationTests` needs a real, reachable DB**: it's a plain `@SpringBootTest` that boots the full context — same required env vars as `spring-boot:run`, no `application-test.properties` override exists today.
- **PDF generation slow/timing out**: `KsefAsyncWorker`/`PdfAsyncWorker` use plain `@Async` with **no dedicated executor bean** anywhere in the codebase (no `AsyncConfigurer`, no unqualified `Executor`/`TaskExecutor` bean) — they fall back to Spring's default `SimpleAsyncTaskExecutor` (unbounded, one new thread per call). The only explicit thread pool in the app is `emailTaskExecutor` in `emailservice/config/EmailConfig.java` (core 2 / max 5), used only for email. There is no existing pool size to "increase" for KSef/PDF jobs — bounding them would mean adding a new `@Bean Executor`.
- **403 on S3**: check `AwsConfig` startup log first — it validates bucket reachability at boot and logs a clear error before anything else goes wrong.
- **Money mapping silently drops/nulls a field**: missing converter registration in `Config.modelMapper()` for that `Money`/`BigDecimal` field — ModelMapper `STRICT` mode fails closed, not loud.

## AWS CLI / Agent Toolkit

- AWS CLI credentials: use `aws login --profile agent-toolkit` for local AWS access via the Agent Toolkit MCP server (SigV4, browser-based, auto-refreshes).
- Do not use the `default` profile for Agent Toolkit — it holds the application's long-lived access keys (`AWS_ACCESS_KEY_ID`/`AWS_SECRET_ACCESS_KEY`).
- AWS MCP server `aws-mcp` is registered in Claude Code (user scope) for AWS documentation/skill lookups and read/write AWS operations via SigV4.