# TuttiABordo — Documentazione Architetturale Completa

Guida tecnica e didattica al funzionamento end-to-end del sistema **TuttiABordo** (monitoraggio in tempo reale del trasporto universitario UNISA verso i Campus di Fisciano e Baronissi), composta dall'app Android nativa (`TuttiABordo`) e dal backend Java/Spring Boot (`TuttiABordoBackend`) distribuito su **Microsoft Azure**.

---

## 1. Panoramica generale e mappa delle 2 cartelle

Il sistema adotta un'architettura **client-server disaccoppiata** suddivisa in due repository/cartelle affiancate:

| Cartella | Ruolo | Tecnologie principali |
|---|---|---|
| `TuttiABordo/` | **App mobile Android** (sia modalità **Passeggero** sia modalità **Autista** nella stessa app) | 100% Java 11 (`minSdk 26`, `compileSdk/targetSdk 37`), Android Views XML, ViewBinding, Material 3, Google Maps & Location, **OkHttp 5.5.1**, **OkHttp-SSE 5.5.1**, **Gson 2.15.0** |
| `TuttiABordoBackend/` | **Backend REST + SSE** e persistenza relazionale condivisa | Java 17, **Spring Boot 3.5.7** (Web, Data JPA, Security, Validation, Actuator), **Flyway**, **JWT (JJWT 0.12.6)**, **H2** (`dev`), **MySQL 8** (`prod`), **OpenAPI/Swagger** |

> **Documentazione complementare:** questo documento copre l'architettura end-to-end del sistema, il backend Spring Boot, lo schema MySQL, la sicurezza JWT, le API REST/SSE e il deploy su Azure. Per l'architettura interna dettagliata del client mobile (package Android, navigazione Activity/Fragment, motori di dominio in Java puro, strategia GPS/`DriverTrackingService`, mappe/OSRM/Places, notifiche e suite di test unitari), consultare **[`TuttiABordo/DOCS_ANDROID.md`](https://github.com/LucaDiMeglio/TuttiABordo/blob/main/DOCS_ANDROID.md)**.

### Perché due modalità di comunicazione (REST + SSE)?
- **REST (HTTP JSON)**: usato per le operazioni *request/response* (login autista, scaricamento dello snapshot iniziale `/bootstrap`, invio di comandi autista come avvio/fine/cancellazione corsa, aggiornamento GPS, affollamento e avvisi).
- **SSE (Server-Sent Events)**: usato per il canale *push* unidirezionale dal server verso tutti i Passeggeri connessi (`GET /api/v1/transit/stream`). Rispetto al polling riduce drasticamente traffico e latenza; rispetto ai WebSocket è più semplice, viaggia su standard HTTP/HTTPS e si integra nativamente con proxy e load balancer cloud.

### Diagramma architetturale su Azure

```mermaid
flowchart LR
    subgraph DriverPhone["Smartphone Autista (TuttiABordo)"]
        DUI["LoginActivity / DriverConsoleActivity"]
        DFGS["DriverTrackingService (ForegroundService GPS)"]
        DREPO["RemoteAuthRepository + RemoteTransitRepository"]
    end

    subgraph PassengerPhone["Smartphone Passeggero (TuttiABordo)"]
        PUI["PassengerMapFragment / LineDetail / TripDetail"]
        PNOTIF["TripNotificationManager"]
        PREPO["RemoteTransitRepository (Cache + Listener)"]
        PSSE["TransitSseClient (OkHttp-SSE)"]
    end

    subgraph AzureCloud["Microsoft Azure"]
        PROXY["Azure App Service Front-End (HTTPS / Reverse Proxy)"]
        subgraph AppService["App Service Linux Java 17 (TuttiABordoBackend)"]
            SEC["Spring Security + JwtAuthenticationFilter"]
            CTRL["REST Controllers + TransitQueryController"]
            SVC["AuthService + TransitService"]
            SSEB["TransitEventBroadcaster (SseEmitter + Heartbeat 15s)"]
            JOB["Scheduled Job: cleanupStaleVehicles (60s)"]
            JPA["Spring Data JPA + Flyway + UnisaDataSeeder"]
        end
        MYSQL[("Azure Database for MySQL Flexible Server (tuttiabordo)")]
    end

    DUI --> DREPO
    DFGS --> DREPO
    DREPO -- "HTTPS REST (POST/PUT + Bearer JWT)" --> PROXY
    PROXY --> SEC --> CTRL --> SVC
    SVC --> JPA --> MYSQL
    SVC -- "afterCommit()" --> SSEB
    JOB --> JPA
    JOB -- "VEHICLE_REMOVED" --> SSEB

    PREPO -- "HTTPS GET /bootstrap" --> PROXY
    SSEB -- "HTTPS text/event-stream (SSE push)" --> PROXY
    PROXY -- "Eventi live JSON" --> PSSE
    PSSE --> PREPO
    PREPO -- "Main Thread callback" --> PUI
    PREPO -- "onTripEvent" --> PNOTIF
```

### Separazione dati condivisi vs dati personali
Non tutto viene salvato sul server:
- **Condivisi sul backend MySQL (`RemoteTransitRepository` + `RemoteAuthRepository`):** fermate, linee e tracciati stradali, corse programmate e relativo stato live, posizioni GPS dei pullman in viaggio, avvisi di servizio, storico report affollamento, account autisti.
- **Privati sul singolo smartphone (`SharedPreferences`):** fermate preferite (`LocalFavoritesRepository`), luoghi personali casa/università (`LocalUserPlacesRepository`), corse seguite per le notifiche "Aggiornami" (`LocalFollowedTripsRepository`) e sessione/JWT dell'utente (`TokenStore`).

---

## 2. Mappa dei package e dei file del backend

Radice Java: `TuttiABordoBackend/src/main/java/com/example/tuttiabordo/backend/`

- **`TuttiABordoBackendApplication.java`**: entry point Spring Boot con `@SpringBootApplication` e `@EnableScheduling` (abilita i due job periodici: heartbeat SSE ogni 15s e rimozione veicoli GPS inattivi ogni 60s).

### `config/` — Configurazione infrastrutturale
| Classe | Responsabilità |
|---|---|
| `AppProperties` | Mappa in modo tipizzato le proprietà `tuttiabordo.*` di `application.yml` (`jwt.secret`, `jwt.expirationMillis`, `tracking.staleVehicleTimeoutMillis`, `seed.enabled`, `seed.demoDriverUsername`, `seed.demoDriverPassword`). |
| `SecurityConfig` | Definisce la `SecurityFilterChain` stateless (CSRF disabilitato, nessuna sessione HTTP), i permessi per URL, il filtro JWT e il bean `BCryptPasswordEncoder`. |
| `OpenApiConfig` | Configura Swagger UI (`/swagger-ui.html`) registrando lo schema `bearerAuth` (HTTP Bearer JWT) così da poter testare anche gli endpoint autista da browser. |

### `controller/` — Espone le API REST e lo stream SSE
I controller sono intenzionalmente sottili: validano l'input (`@Valid`), estraggono l'identità autista (`@AuthenticationPrincipal AuthenticatedDriver`) e delegano ai `Service`.
| Classe | Base Path | Ruolo |
|---|---|---|
| `AuthController` | `/api/v1/auth` | Login autista (`POST /login`). |
| `TransitQueryController` | `/api/v1/transit` | Letture pubbliche per Passeggeri (`/bootstrap`, `/vehicles`, `/alerts`, `/trips`) e stream SSE (`/stream`). |
| `TripCommandController` | `/api/v1/driver/trips` | Comandi sul ciclo di vita corsa (`POST /{tripId}/start`, `/end`, `/cancel`, `/restore`). |
| `TripLiveController` | `/api/v1/driver/trips` | Aggiornamenti periodici in marcia (`PUT /{tripId}/position`, `PUT /{tripId}/crowding`). |
| `DriverReportController` | `/api/v1/driver` | Avvisi di servizio (`POST /alerts`), report affollamento fine corsa (`POST /crowding-reports`) e tracciato stradale linea (`PUT /lines/{lineId}/road-path`). |

### `dto/` — Contratto JSON verso i client (Java `record` immutabili)
- **Richieste (input con validazione Bean Validation):** `LoginRequest`, `UpdatePositionRequest`, `UpdateCrowdingRequest`, `CancelTripRequest`, `RestoreTripRequest`, `PublishAlertRequest`, `CreateCrowdingReportRequest`, `UpdateRoadPathRequest`.
- **Risposte (output):** `LoginResponse`, `TransitBootstrapDto`, `BusStopDto`, `BusLineDto`, `ScheduledTripDto`, `VehiclePositionDto`, `ServiceAlertDto`, `CrowdingReportDto`, `TripEventDto`, `GeoPointDto`, `ApiErrorResponse`.

### `exception/` — Gestione uniforme degli errori HTTP
| Classe | Codice HTTP | Quando viene lanciata |
|---|---|---|
| `InvalidCredentialsException` | `401 Unauthorized` | Username inesistente, account disattivo o password BCrypt errata. |
| `ResourceNotFoundException` | `404 Not Found` | `tripId` o `lineId` inesistente su database. |
| `TripStateConflictException` | `409 Conflict` | Tentativo di avviare/aggiornare una corsa cancellata/completata, o di prendere in carico una corsa già guidata da un altro autista. |
| `GlobalExceptionHandler` | `400` / `401` / `404` / `409` | `@RestControllerAdvice` che converte le eccezioni applicative, `IllegalArgumentException` e `MethodArgumentNotValidException` in JSON coerente (`ApiErrorResponse`). |

### `model/` — Entità JPA ed Enum di dominio
- **Enum:** `ServiceDays` (`DAILY`, `WEEKDAYS_AND_SATURDAY`, `WEEKDAYS`), `TripStatus` (`SCHEDULED`, `ACTIVE`, `DELAYED`, `COMPLETED`, `CANCELLED`), `CrowdingLevel` (`LOW`, `MEDIUM`, `HIGH`), `TripEventType` (`STARTED`, `DELAYED`, `SERVICE_ALERT`, `CANCELLED`, `RESTORED`, `CROWDING_UPDATED`).
- **Entità JPA:** `DriverEntity`, `BusStopEntity`, `BusLineEntity`, `BusLineStopEntity` (con chiave composta `@Embeddable` `BusLineStopId`), `ScheduledTripEntity`, `TripCancellationEntity` (con chiave composta `TripCancellationId`), `VehiclePositionEntity`, `ServiceAlertEntity`, `CrowdingReportEntity`.

### `repository/` — Accesso dati Spring Data JPA
Nove interfacce che estendono `JpaRepository`:
- `DriverRepository` (`findByUsernameIgnoreCase`)
- `BusStopRepository` (`findAllByOrderByNameAsc`)
- `BusLineRepository` (`findAllByOrderByIdAsc`)
- `BusLineStopRepository` (`findByIdLineIdOrderByIdStopOrderAsc`, `findAllByOrderByIdLineIdAscIdStopOrderAsc`)
- `ScheduledTripRepository` (`findAllByOrderByDepartureMinuteAscLineIdAsc`, `findByLineIdOrderByDepartureMinuteAsc`)
- `TripCancellationRepository` (cancellazioni per singola data di servizio e ripristino)
- `VehiclePositionRepository` (`findByTimestampMillisBefore` — usato dal job anti-veicoli fantasma)
- `ServiceAlertRepository` (`findByExpiresAtMillisGreaterThanOrderByCreatedAtMillisDesc`, `deleteByTripId`, `deleteByTripIdAndIdStartingWith`, `deleteByTripIdAndDelayMinutesGreaterThan`, `deleteByLineIdAndTripIdIsNullAndDelayMinutesGreaterThan`)
- `CrowdingReportRepository` (`findAllByOrderByCreatedAtMillisAsc`)

### `security/` — Autenticazione stateless JWT
- `JwtService`: firma e verifica token HMAC-SHA256 (HS256); definisce i record `IssuedToken` e `AuthenticatedDriver`.
- `JwtAuthenticationFilter`: filtro servlet (`OncePerRequestFilter`) che legge `Authorization: Bearer <token>` e popola `SecurityContextHolder`.

### `service/` — Logica di business e inizializzazione dati
- `AuthService`: verifica credenziali autista con BCrypt e delega a `JwtService` la generazione del token.
- `TransitService`: cuore operativo del backend. Esegue tutte le operazioni in transazione (`@Transactional`), controlla l'ownership dell'autista sulla corsa (`assertDriverOwnership`), registra gli eventi SSE da inviare **solo dopo il commit** su database (`broadcastAfterCommit`) ed esegue il job schedulato `cleanupStaleVehicles()`.
- `UnisaDataSeeder` + `PolylineDecoder`: `ApplicationRunner` che popola in modo idempotente gli account autisti e l'intera rete UNISA (con tracciati stradali reali decodificati da Google Encoded Polyline) all'avvio se il DB è vuoto.

### `sse/` — Push in tempo reale
- `TransitEventBroadcaster`: mantiene la lista thread-safe (`CopyOnWriteArrayList<SseEmitter>`) di tutti i client Passeggero connessi, emette l'evento `CONNECTED` alla sottoscrizione, invia i broadcast JSON tipizzati e trasmette un `HEARTBEAT` ogni 15 secondi per mantenere vive le connessioni dietro NAT/proxy.

### `src/main/resources/` e `src/test/`
- `application.yml`, `application-dev.yml`, `application-prod.yml`: configurazione multi-profilo.
- `db/migration/V1__init_schema.sql`, `V2__fix_sa_conc_coordinates.sql`, `V3__trip_cancellations_by_date.sql`: migrazioni Flyway versionate dello schema relazionale.
- `AuthAndQueryApiTest.java` (7 test) e `DriverTripApiTest.java` (9 test): 16 test di integrazione `@SpringBootTest` + `MockMvc` sul profilo `dev` (H2).

---

## 3. Database MySQL, Flyway e Seeder

### Schema relazionale (`V1__init_schema.sql` → `V3__trip_cancellations_by_date.sql`)
Flyway applica automaticamente le migrazioni all'avvio (`V1` schema iniziale, `V2` correzione coordinate `SA_CONC`, `V3` tabella `trip_cancellations` per cancellazioni/ripristini per data) **prima** che Hibernate validi lo schema (`spring.jpa.hibernate.ddl-auto: validate`). Questo garantisce che il codice Java e il database non vadano mai fuori sincrono.

| Tabella | Chiave Primaria | Colonne chiave e vincoli | Scopo |
|---|---|---|---|
| `drivers` | `id` (`VARCHAR(64)`) | `username` (`UNIQUE`), `password_hash`, `full_name`, `active`, `created_at_millis` | Account autisti abilitati al login JWT. |
| `bus_stops` | `id` (`VARCHAR(32)`) | `name`, `latitude`, `longitude` | Catalogo delle 15 fermate UNISA. |
| `bus_lines` | `id` (`VARCHAR(32)`) | `code`, `name`, `color_hex`, `average_speed_kmh`, `road_path_json` (`TEXT`) | Le 8 linee orientate (`11A/R`, `17A/R`, `23A/R`, `83A/R`); il tracciato stradale è serializzato come array JSON di `GeoPointDto`. |
| `bus_line_stops` | `(line_id, stop_order)` | `stop_id`, `offset_minutes`, FK → `bus_lines(id)` e `bus_stops(id)`, indice `idx_line_stops_stop` | Tabella associativa ordinata linea–fermata con minutaggio programmato dal capolinea. |
| `scheduled_trips` | `id` (`VARCHAR(64)`) | `line_id`, `departure_minute`, `service_days`, `status`, `delay_minutes`, `cancellation_reason`, `live_crowding_level`, `active_driver_id`, `updated_at_millis`; FK → `bus_lines(id)`, `drivers(id)`; indice `idx_trips_line_departure` | Le 151 corse giornaliere con stato operativo live e lock logico sull'autista corrente (`active_driver_id`). |
| `trip_cancellations` | `(trip_id, service_date)` | `reason`, `created_at_millis`; FK → `scheduled_trips(id)`; indice `idx_trip_cancellations_date` | Cancellazioni mirate per singola data di servizio (consente di cancellare o ripristinare una data specifica senza alterare gli altri giorni). |
| `vehicle_positions` | `trip_id` (`VARCHAR(64)`) | `line_id`, `latitude`, `longitude`, `bearing`, `timestamp_millis`; FK → `scheduled_trips(id)`, `bus_lines(id)`; indice `idx_vehicle_timestamp` | 1 riga per ciascuna corsa attualmente in movimento (aggiornata in-place ad ogni fix GPS). |
| `service_alerts` | `id` (`VARCHAR(64)`) | `line_id`, `trip_id` (nullable), `message`, `delay_minutes`, `created_at_millis`, `expires_at_millis`; FK → `bus_lines(id)`, `scheduled_trips(id)`; indice `idx_alerts_expires` | Avvisi di traffico/ritardo/cancellazione validi per 60 minuti (`ALERT_VALIDITY_MILLIS`). |
| `crowding_reports` | `id` (`VARCHAR(64)`) | `trip_id`, `line_id`, `minute_of_day`, `crowding_level`, `note`, `created_at_millis`; FK → `bus_lines(id)`; indice `idx_crowding_line_minute` | Storico dei report di affollamento di fine corsa per le statistiche per fascia oraria. |

### Diagramma ER delle tabelle

```mermaid
erDiagram
    drivers ||--o{ scheduled_trips : "active_driver_id"
    bus_lines ||--|{ bus_line_stops : "line_id"
    bus_stops ||--|{ bus_line_stops : "stop_id"
    bus_lines ||--|{ scheduled_trips : "line_id"
    scheduled_trips ||--o| vehicle_positions : "trip_id (1:0..1)"
    bus_lines ||--o{ vehicle_positions : "line_id"
    bus_lines ||--o{ service_alerts : "line_id"
    scheduled_trips ||--o{ service_alerts : "trip_id (opzionale)"
    bus_lines ||--o{ crowding_reports : "line_id"
```

### Scelta progettuale sulle entità JPA (utile per la tesi)
In database tutte le **Foreign Key** e gli indici sono definiti formalmente in `V1__init_schema.sql` per garantire l'integrità referenziale. Lato Java, invece, le entità JPA mappano gli ID esterni come campi scalari (`lineId`, `stopId`, `activeDriverId`, con chiave composta `@EmbeddedId` solo su `BusLineStopEntity`), combinati con `spring.jpa.open-in-view: false`. Questa scelta:
1. elimina alla radice il classico problema **N+1 query** e le `LazyInitializationException`;
2. rende `getBootstrap()` velocissimo (6 query lineari e prevedibili, zero join cartesiane).

### Come funziona `UnisaDataSeeder` all'avvio
`UnisaDataSeeder` implementa `ApplicationRunner` e gira una sola volta allo startup dentro `@Transactional`:
1. Controlla `tuttiabordo.seed.enabled` (default `true`).
2. `seedDrivers()`: inserisce in modo **idempotente** (controllando `findByUsernameIgnoreCase`) gli account `autista` (`driver-1`) e `autista2` (`driver-2`) con password cifrata via `BCryptPasswordEncoder` (default `unisa`, sovrascrivibile con `DEMO_DRIVER_USERNAME` / `DEMO_DRIVER_PASSWORD`).
3. Se `stopRepository.count() == 0`, popola l'intera rete allineata 1:1 a `UnisaDatasetFactory` dell'app Android:
   - **15 fermate** UNISA (Salerno, Pellezzano, Baronissi, Lancusi, Fisciano, Nocera, Roccapiemonte, Castel San Giorgio, Mercato S. Severino);
   - **8 linee** orientate (`11A/R`, `17A/R`, `23A/R`, `83A/R`) con offset fermate e tracciati stradali iniziali;
   - **151 corse** (`scheduled_trips`) con ID nel formato `<lineId>-<HHmm>` (es. `17A-0700`);
   - **22 report storici** di affollamento (`seed-*`).
4. Nei riavvii successivi su MySQL, trovando `stopRepository.count() > 0`, non duplica nulla e preserva lo stato operativo già salvato.

### Differenze tra profilo `dev` (H2) e profilo `prod` (MySQL su Azure)

| Aspetto | Profilo `dev` (`application-dev.yml`) | Profilo `prod` (`application-prod.yml`) |
|---|---|---|
| **Database** | H2 in-memory (`jdbc:h2:mem:tuttiabordo;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1`) | Azure MySQL 8 (`jdbc:mysql://${DB_HOST}:${DB_PORT}/${DB_NAME}...&sslMode=${DB_SSL_MODE:PREFERRED}`) |
| **Persistenza ai riavvii** | Effimera (si azzera a ogni riavvio; ideale per sviluppo e test `MockMvc`) | Persistente su Azure Database for MySQL Flexible Server |
| **Connection Pool** | Default HikariCP | HikariCP configurato (`max-pool-size: 10`, `min-idle: 2`, `connection-timeout: 20000`) |
| **Console H2** | Abilitata su `/h2-console` | Disabilitata (`enabled: false`) |
| **Segreto JWT** | Default di sviluppo in `application.yml` | **Obbligatorio** tramite env `JWT_SECRET` (almeno 32 byte, altrimenti l'avvio fallisce intenzionalmente) |
| **Reverse Proxy** | Locale diretto | `server.forward-headers-strategy: framework` (rispetta `X-Forwarded-Proto/Host` di Azure) |
| **Logging** | `DEBUG` sul package del backend | `INFO` sul package del backend |

---

## 4. Sicurezza e autenticazione JWT

Il backend usa **Spring Security 6 in modalità completamente stateless** (`SessionCreationPolicy.STATELESS`, nessun cookie di sessione, CSRF disabilitato perché l'autenticazione passa nell'header `Authorization` e non tramite cookie browser).

### Flusso passo-passo del login Autista (`POST /api/v1/auth/login`)
1. `AuthController.login()` riceve `LoginRequest(username, password)` e attiva `@Valid` (`@NotBlank` su entrambi i campi; se vuoti → `400 Bad Request`).
2. `AuthService.loginDriver()` normalizza lo username (`trim()`), cerca il driver con `driverRepository.findByUsernameIgnoreCase(...)` e verifica `DriverEntity::isActive`.
3. Confronta la password in chiaro con l'hash salvato su DB tramite `passwordEncoder.matches(rawPassword, passwordHash)` (**BCrypt** con salt casuale per ogni hash). Se utente o password non combaciano → `InvalidCredentialsException` → `401 Unauthorized` con messaggio generico (evita user enumeration).
4. `JwtService.issueDriverToken(driverId, username)` genera un JWT firmato **HMAC-SHA256 (HS256)** usando `Keys.hmacShaKeyFor(secret)` (validato all'avvio: minimo 32 byte):
   - `sub` (subject): `username` (es. `autista`)
   - `driverId`: `driver-1`
   - `role`: `DRIVER`
   - `iat` / `exp`: timestamp di emissione e scadenza (default **12 ore**, `43_200_000` ms)
5. Risponde `200 OK` con `LoginResponse(token, role, driverId, fullName, expiresAtMillis)`.

### Validazione di ogni richiesta successiva (`JwtAuthenticationFilter`)
Su ogni richiesta HTTP in ingresso:
1. `JwtAuthenticationFilter` (registrato **prima** di `UsernamePasswordAuthenticationFilter`) controlla l'header `Authorization`.
2. Se inizia con `Bearer `, estrae il token e chiama `jwtService.parseToken(token)`:
   - verifica la firma crittografica HS256 e la scadenza (`exp`);
   - controlla che `sub`, `driverId` siano presenti e `role == "DRIVER"`.
3. Se il token è valido, crea un `UsernamePasswordAuthenticationToken` con:
   - **principal:** `AuthenticatedDriver(driverId, username, "DRIVER")` (iniettato nei controller via `@AuthenticationPrincipal`);
   - **authority:** `SimpleGrantedAuthority("ROLE_DRIVER")`.
4. Se il token manca, è malformato o scaduto, il filtro **non** blocca direttamente ma lascia il `SecurityContext` vuoto: sarà Spring Security a consentire il passaggio agli endpoint `permitAll()` o a rispondere `401 Unauthorized` (tramite `HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)`) sugli endpoint protetti.

### Regole di accesso in `SecurityConfig`

| Regola / Percorso | Accesso | Motivo |
|---|---|---|
| `DispatcherType.ASYNC`, `DispatcherType.ERROR` | `permitAll()` | Necessario per completare le risposte asincrone SSE e per inoltrare gli errori interni su `/error` restituendo `400`/`404` reali invece di mascherarli come `401`. |
| `/error`, `/favicon.ico` | `permitAll()` | Pagine di errore Spring e richieste automatiche dei browser. |
| `/api/v1/auth/**` | `permitAll()` | Endpoint di login autista. |
| `GET /api/v1/transit/**` | `permitAll()` | Consultazione Passeggeri (`/bootstrap`, `/vehicles`, `/alerts`, `/trips`, `/stream`) senza account. |
| `/actuator/health`, `/actuator/health/**`, `/actuator/info` | `permitAll()` | Health check di Azure App Service e diagnostica. |
| `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**` | `permitAll()` | Documentazione OpenAPI interattiva. |
| `/h2-console/**` | `permitAll()` | Console H2 (attiva comunque solo nel profilo `dev`). |
| `/api/v1/driver/**` | `hasRole("DRIVER")` | Tutti i comandi operativi dell'autista (richiede `Bearer` JWT valido). |
| Qualsiasi altra richiesta (`anyRequest()`) | `authenticated()` | Principio di *deny-by-default*. |

---

## 5. Catalogo completo degli endpoint REST e SSE

| Metodo | URL | Chi può chiamarlo | Input (DTO / Parametri) | Output (HTTP + DTO) | Azione interna (`Service` + DB + SSE) |
|---|---|---|---|---|---|
| `POST` | `/api/v1/auth/login` | Pubblico (Autista) | `LoginRequest` (`username`, `password`) | `200` `LoginResponse` (`token`, `role`, `driverId`, `fullName`, `expiresAtMillis`) | Verifica BCrypt su `drivers` ed emette JWT HS256 (12h). |
| `GET` | `/api/v1/transit/bootstrap` | Pubblico (Passeggero) | — | `200` `TransitBootstrapDto` | Legge in un'unica transazione `readOnly` fermate, linee+fermate, corse, veicoli attivi, avvisi normalizzati (solo corse attive per avvisi operativi e sola cancellazione per corse soppresse) e storico affollamento. |
| `GET` | `/api/v1/transit/vehicles` | Pubblico (Passeggero) | — | `200` `List<VehiclePositionDto>` | Restituisce tutte le righe correnti di `vehicle_positions`. |
| `GET` | `/api/v1/transit/alerts` | Pubblico (Passeggero) | — | `200` `List<ServiceAlertDto>` | Restituisce gli avvisi non scaduti filtrati con `filterActiveAlerts` (solo corse attive per ritardi/traffico, ultimo ritardo per corsa, sola cancellazione per corse cancellate) ordinati dal più recente. |
| `GET` | `/api/v1/transit/trips` | Pubblico (Passeggero) | — | `200` `List<ScheduledTripDto>` | Restituisce tutte le corse ordinate per `departure_minute`, `line_id`. |
| `GET` | `/api/v1/transit/stream` | Pubblico (Passeggero) | — | `200` `text/event-stream` (`SseEmitter`) | Imposta `X-Accel-Buffering: no`, registra il client in `TransitEventBroadcaster` e invia subito `CONNECTED`. |
| `POST` | `/api/v1/driver/trips/{tripId}/start` | Autista (`DRIVER`) | Path `tripId` + JWT | `200` `ScheduledTripDto` | Verifica che non sia `CANCELLED` né di un altro autista; imposta `ACTIVE`, `activeDriverId`, `delay=0`; broadcast SSE `TRIP_UPDATED` + `TRIP_EVENT(STARTED)`. |
| `POST` | `/api/v1/driver/trips/{tripId}/end` | Autista (`DRIVER`) | Path `tripId` + JWT | `200` `ScheduledTripDto` | Idempotente se già `COMPLETED`/`CANCELLED`; imposta `COMPLETED`, azzera `activeDriverId`/`liveCrowdingLevel`, elimina riga da `vehicle_positions`; broadcast SSE `TRIP_UPDATED` (+ `VEHICLE_REMOVED`). |
| `POST` | `/api/v1/driver/trips/{tripId}/cancel` | Autista (`DRIVER`) | Path `tripId` + `CancelTripRequest(reason, serviceDate?)` | `200` `ScheduledTripDto` | Registra cancellazione per data (default oggi) con motivazione; se odierna elimina posizione GPS ed eventuali avvisi precedenti sulla corsa (`deleteByTripId`) prima di creare il `ServiceAlert` `cancel-...` di 60 min; broadcast SSE `TRIP_UPDATED`, `VEHICLE_REMOVED`, `ALERT_PUBLISHED`, `TRIP_EVENT(CANCELLED)`. |
| `POST` | `/api/v1/driver/trips/{tripId}/restore` | Autista (`DRIVER`) | Path `tripId` + `RestoreTripRequest(serviceDate?)` | `200` `ScheduledTripDto` | Rimuove la cancellazione per la data indicata (default oggi) e ripristina lo stato `SCHEDULED`; broadcast SSE `TRIP_UPDATED`, `TRIP_EVENT(RESTORED)`. |
| `PUT` | `/api/v1/driver/trips/{tripId}/position` | Autista (`DRIVER`) | Path `tripId` + `UpdatePositionRequest(lat, lng, bearing, timestampMillis)` | `200` `VehiclePositionDto` | Rifiuta se corsa `CANCELLED`/`COMPLETED` o di altro autista; se era `SCHEDULED` la promuove ad `ACTIVE`; fa upsert su `vehicle_positions`; broadcast SSE `VEHICLE_UPDATED` (e `TRIP_UPDATED` se appena attivata). |
| `PUT` | `/api/v1/driver/trips/{tripId}/crowding` | Autista (`DRIVER`) | Path `tripId` + `UpdateCrowdingRequest(level)` | `200` `ScheduledTripDto` | Aggiorna `live_crowding_level` sulla corsa attiva; broadcast SSE `TRIP_UPDATED` + `TRIP_EVENT(CROWDING_UPDATED)`. |
| `POST` | `/api/v1/driver/alerts` | Autista (`DRIVER`) | `PublishAlertRequest(lineId, tripId?, message, delayMinutes)` | `201` `ServiceAlertDto` | Rifiuta con `409 Conflict` se la corsa è `COMPLETED` o cancellata oggi. Se `delayMinutes > 0`, rimuove i precedenti avvisi di ritardo della stessa corsa (o di linea) sostituendoli con il nuovo e marca `DELAYED` la corsa indicata (o le corse attive della linea); broadcast SSE `ALERT_PUBLISHED`, `TRIP_UPDATED`, `TRIP_EVENT(DELAYED)`. |
| `POST` | `/api/v1/driver/crowding-reports` | Autista (`DRIVER`) | `CreateCrowdingReportRequest(tripId, lineId, minuteOfDay, level, note)` | `201` `CrowdingReportDto` | Inserisce un nuovo record in `crowding_reports` per lo storico fasce orarie; broadcast SSE `CROWDING_REPORT_ADDED`. |
| `PUT` | `/api/v1/driver/lines/{lineId}/road-path` | Autista (`DRIVER`) | Path `lineId` + `UpdateRoadPathRequest(path ≥ 2 punti)` | `200` `BusLineDto` | Aggiorna `road_path_json` su `bus_lines`; broadcast SSE `LINE_PATH_UPDATED`. |
| `GET` | `/actuator/health` | Pubblico | — | `200` `{"status":"UP"}` | Verifica salute dell'app e connessione DB. |

### Eventi emessi sullo stream SSE (`/api/v1/transit/stream`)
1. `CONNECTED`: `{"serverTimeMillis": ...}` — inviato subito all'apertura.
2. `HEARTBEAT`: `{"timestampMillis": ...}` — ogni 15s per impedire timeout silenziosi di proxy/reti mobili.
3. `VEHICLE_UPDATED`: payload `VehiclePositionDto`.
4. `VEHICLE_REMOVED`: payload `{"tripId": "..."}` (inviato su fine corsa, cancellazione o cleanup stale dopo 3 minuti).
5. `TRIP_UPDATED`: payload `ScheduledTripDto`.
6. `ALERT_PUBLISHED`: payload `ServiceAlertDto`.
7. `CROWDING_REPORT_ADDED`: payload `CrowdingReportDto`.
8. `LINE_PATH_UPDATED`: payload `BusLineDto`.
9. `TRIP_EVENT`: payload `TripEventDto` (`STARTED`, `DELAYED`, `CANCELLED`, `CROWDING_UPDATED`).

---

## 6. Flussi end-to-end (con diagrammi di sequenza)

### Flusso A — Apertura app Passeggero → Bootstrap → Stream SSE

1. All'avvio del processo Android, `TuttiABordoApp.onCreate()` richiama `RepositoryProvider.transit(this)` e registra `TripNotificationManager` come `Listener`.
2. Poiché `BuildConfig.REMOTE_BACKEND_ENABLED == true`, `RepositoryProvider` istanzia `RemoteTransitRepository`.
3. Il costruttore di `RemoteTransitRepository`:
   - pre-carica immediatamente in cache il dataset statico di fallback (`UnisaDatasetFactory`) così la UI non è mai vuota nemmeno offline;
   - lancia in background `refreshBootstrapAsync()` (`GET /api/v1/transit/bootstrap`) su `syncExecutor`;
   - avvia `TransitSseClient.start()` (`GET /api/v1/transit/stream`).
4. Appena arriva il JSON di bootstrap, `RemoteTransitRepository.applyBootstrap()` sostituisce la cache in modo thread-safe (`stateLock`) e notifica tutti i `Listener` sul **Main Thread** (`onLinesChanged`, `onTripsChanged`, `onVehiclesChanged`, `onAlertsChanged`, `onCrowdingReportsChanged`).
5. Se la connessione SSE cade (es. cambio Wi-Fi/4G), `TransitSseClient` applica un **backoff esponenziale** (`1s → 2s → 4s → ... → max 30s`) e alla riconnessione (`isReconnect == true`) invoca automaticamente `refreshBootstrapAsync()` per recuperare eventuali eventi persi durante l'assenza di rete.

```mermaid
sequenceDiagram
    participant App as TuttiABordoApp / UI Passeggero
    participant Repo as RemoteTransitRepository
    participant SSE as TransitSseClient
    participant API as TransitQueryController
    participant SVC as TransitService
    participant DB as MySQL Azure
    participant BRC as TransitEventBroadcaster

    App->>Repo: RepositoryProvider.transit() + addListener()
    Repo->>Repo: seedFallbackDataset() (cache immediata)
    par Bootstrap iniziale
        Repo->>API: GET /api/v1/transit/bootstrap
        API->>SVC: getBootstrap()
        SVC->>DB: Query stops, lines, trips, vehicles, alerts, reports
        DB-->>SVC: Risultati
        SVC-->>API: TransitBootstrapDto
        API-->>Repo: 200 OK JSON
        Repo->>Repo: applyBootstrap() (aggiorna cache)
        Repo-->>App: onLines/Trips/Vehicles/AlertsChanged (Main Thread)
    and Sottoscrizione SSE
        Repo->>SSE: start()
        SSE->>API: GET /api/v1/transit/stream (Accept: text/event-stream)
        API->>BRC: register()
        BRC-->>SSE: event: CONNECTED
        loop Ogni 15 secondi
            BRC-->>SSE: event: HEARTBEAT
        end
    end
```

---

### Flusso B — Login Autista → Avvio corsa → GPS / Affollamento / Avvisi → Schermo Passeggero

Un punto architetturale fondamentale del backend è il metodo **`broadcastAfterCommit()`** in `TransitService`: gli eventi SSE non vengono inviati durante l'esecuzione del metodo, ma registrati tramite `TransactionSynchronizationManager.registerSynchronization(... afterCommit())`. In questo modo **nessun passeggero riceve mai un aggiornamento se la transazione MySQL fallisce o fa rollback**.

```mermaid
sequenceDiagram
    participant DrvUI as Smartphone Autista (Login / Console / TrackingService)
    participant DrvRepo as RemoteAuthRepo / RemoteTransitRepo
    participant Sec as JwtAuthenticationFilter
    participant Ctrl as Auth / TripCommand / TripLive / DriverReport Ctrl
    participant Svc as TransitService / AuthService
    participant DB as MySQL Azure
    participant Brc as TransitEventBroadcaster
    participant PaxRepo as RemoteTransitRepository (Passeggero)
    participant PaxUI as Mappa + TripNotificationManager

    DrvUI->>DrvRepo: loginDriverAsync("autista", "unisa")
    DrvRepo->>Ctrl: POST /api/v1/auth/login
    Ctrl->>Svc: loginDriver() (verifica BCrypt)
    Svc->>DB: SELECT * FROM drivers
    Svc-->>DrvRepo: 200 OK LoginResponse (JWT HS256)
    DrvRepo->>DrvRepo: TokenStore.saveDriverSession(jwt, expiresAt)

    DrvUI->>DrvRepo: startTrip("17A-0700")
    DrvRepo->>DrvRepo: Optimistic update locale
    DrvRepo->>Sec: POST /api/v1/driver/trips/17A-0700/start (Bearer JWT)
    Sec->>Ctrl: AuthenticatedDriver(driver-1, ROLE_DRIVER)
    Ctrl->>Svc: startTrip("17A-0700", "driver-1")
    Svc->>DB: UPDATE scheduled_trips SET status=ACTIVE, active_driver_id=driver-1 (COMMIT)
    Svc->>Brc: afterCommit -> broadcast TRIP_UPDATED + TRIP_EVENT(STARTED)
    Brc-->>PaxRepo: SSE event: TRIP_UPDATED & TRIP_EVENT
    PaxRepo-->>PaxUI: onTripsChanged() + notifica "Corsa partita" (se seguita)

    loop Ogni ~2s (DriverTrackingService GPS reale o SimulatedGpsProvider)
        DrvUI->>DrvRepo: updateVehiclePosition(lat, lng, bearing)
        DrvRepo->>Sec: PUT /api/v1/driver/trips/17A-0700/position (Bearer JWT)
        Sec->>Ctrl: AuthenticatedDriver(driver-1)
        Ctrl->>Svc: updateVehiclePosition()
        Svc->>DB: UPSERT vehicle_positions (COMMIT)
        Svc->>Brc: afterCommit -> broadcast VEHICLE_UPDATED
        Brc-->>PaxRepo: SSE event: VEHICLE_UPDATED
        PaxRepo-->>PaxUI: onVehiclesChanged() -> sposta marker bus + ricalcola ETA
    end

    DrvUI->>DrvRepo: updateLiveCrowding("17A-0700", HIGH) / publishAlert(ritardo +10m)
    DrvRepo->>Sec: PUT /crowding o POST /alerts (Bearer JWT)
    Sec->>Ctrl: AuthenticatedDriver(driver-1)
    Ctrl->>Svc: Aggiorna DB (COMMIT)
    Svc->>Brc: afterCommit -> broadcast TRIP_UPDATED / ALERT_PUBLISHED / TRIP_EVENT
    Brc-->>PaxRepo: Eventi SSE
    PaxRepo-->>PaxUI: Aggiorna badge affollamento, banner avvisi e notifiche
```

---

### Flusso C — Chiusura / Cancellazione corsa, pulizia veicoli stale e gestione errori

1. **Chiusura regolare (`POST /end`):** marca `COMPLETED`, libera `active_driver_id`, rimuove la riga da `vehicle_positions` e invia `TRIP_UPDATED` + `VEHICLE_REMOVED` (il marker sparisce dalla mappa e gli avvisi operativi/ritardo della corsa conclusa non vengono più esposti nella vista generale della linea). L'operazione è **idempotente**: chiamarla due volte non produce errore.
2. **Cancellazione (`POST /cancel`):** richiede una motivazione non vuota (`@NotBlank`), imposta `CANCELLED`, rimuove la posizione GPS ed eventuali avvisi precedenti sulla corsa (`deleteByTripId`), crea automaticamente un `ServiceAlert` di cancellazione (`cancel-...`) valido 60 minuti e propaga `TRIP_UPDATED`, `VEHICLE_REMOVED`, `ALERT_PUBLISHED` e `TRIP_EVENT(CANCELLED)`.
3. **Pulizia automatica veicoli inattivi (`cleanupStaleVehicles`):** ogni 60 secondi `TransitService` elimina da `vehicle_positions` qualsiasi mezzo che non trasmette da oltre **3 minuti** (`STALE_VEHICLE_TIMEOUT_MILLIS=180000`), libera `active_driver_id` ed emette `VEHICLE_REMOVED`, evitando pullman "fantasma" se il telefono dell'autista si spegne o perde campo.
4. **Gestione errori (`GlobalExceptionHandler`):** ogni violazione di business o validazione viene tradotta in `ApiErrorResponse(status, error, message, timestampMillis)`:
   - `400 Bad Request`: input non valido (`@Valid`, coordinate fuori `[-90,90]`/`[-180,180]`, motivazione vuota, JSON malformato).
   - `401 Unauthorized`: credenziali errate o token JWT mancante/scaduto su `/api/v1/driver/**`.
   - `404 Not Found`: `tripId` o `lineId` inesistente.
   - `409 Conflict`: tentativo di avviare/inviare avvisi su una corsa `CANCELLED` o `COMPLETED` oppure corsa già guidata da un altro autista (`assertDriverOwnership`). Lato Android, se un comando remoto fallisce, `RemoteTransitRepository` richiama `refreshBootstrapAsync()` per riallineare la cache locale allo stato reale del server.

```mermaid
sequenceDiagram
    participant Drv2 as Autista 2 (driver-2)
    participant Ctrl as TripCommandController
    participant Svc as TransitService
    participant GEH as GlobalExceptionHandler
    participant DB as MySQL Azure

    Drv2->>Ctrl: POST /api/v1/driver/trips/17A-0700/start (Bearer driver-2)
    Ctrl->>Svc: startTrip("17A-0700", "driver-2")
    Svc->>DB: SELECT trip (status=ACTIVE, active_driver_id=driver-1)
    Svc->>Svc: assertDriverOwnership() -> driver-1 != driver-2
    Svc-->>GEH: throws TripStateConflictException
    GEH-->>Drv2: 409 Conflict ApiErrorResponse("Corsa già presa in carico da un altro autista")
```

---

## 7. Integrazione con `TuttiABordo` (App Android)

L'app Android **non usa Retrofit né framework di Dependency Injection (Hilt/Dagger)**, mantenendo uno stack snello e 100% Java 11. Tutta la comunicazione con il backend è concentrata in un layer dedicato basato su **OkHttp + OkHttp-SSE + Gson**.

> Per l'analisi completa dell'architettura interna dell'app Android (tutti i package UI, `domain/`, `location/`, `notification/`, `data/source/` e i 146 unit test), vedere **[`TuttiABordo/DOCS_ANDROID.md`](https://github.com/LucaDiMeglio/TuttiABordo/blob/main/DOCS_ANDROID.md)**.

### Configurazione URL e sicurezza di rete
- **`TuttiABordo/local.properties`** *(mai versionato)*: contiene `MAPS_API_KEY=<YOUR_GOOGLE_MAPS_API_KEY>` e `API_BASE_URL=https://<YOUR_BACKEND_HOST>` (se `API_BASE_URL` è omesso o vuoto, l'app gira in modalità locale/demo offline).
- **`app/build.gradle.kts` & `gradle/libs.versions.toml`**:
  - dichiara `okhttp:5.5.1`, `okhttp-sse:5.5.1`, `gson:2.15.0`;
  - genera `BuildConfig.API_BASE_URL`, `BuildConfig.REMOTE_BACKEND_ENABLED` (booleano `true` se `API_BASE_URL` è non vuoto), `BuildConfig.MAPS_API_KEY` e `BuildConfig.MAPS_KEY_CONFIGURED`.
- **`app/src/main/res/xml/network_security_config.xml`**: blocca HTTP in chiaro in release (`cleartextTrafficPermitted="false"`), consentendolo solo per `localhost`, `127.0.0.1` e `10.0.2.2`.
- **`app/src/debug/res/xml/network_security_config.xml`**: in build debug abilita `cleartextTrafficPermitted="true"` per consentire test locali su rete LAN (es. `192.168.x.x`) verso dispositivi fisici.
- **`app/src/main/AndroidManifest.xml`**: collega `android:networkSecurityConfig="@xml/network_security_config"` e registra `DriverTrackingService` con `android:foregroundServiceType="location"` + permessi `FOREGROUND_SERVICE` e `FOREGROUND_SERVICE_LOCATION`.

### File Java del client remoto (`app/src/main/java/com/example/tuttiabordo/`)

| File | Ruolo esatto nell'integrazione |
|---|---|
| `data/repository/RepositoryProvider.java` | **Service Locator unico**: se `BuildConfig.REMOTE_BACKEND_ENABLED` è `true` istanzia `RemoteTransitRepository` e `RemoteAuthRepository`; altrimenti ricade trasparentemente su `LocalTransitRepository` e `LocalAuthRepository`. |
| `data/remote/TokenStore.java` | Salva `jwt_token`, `jwt_expires_at`, `driver_id`, `driver_name` e `current_role` in `SharedPreferences` (`tuttiabordo_auth`). Se il token è scaduto, invalida automaticamente la sessione autista. |
| `data/remote/ApiClient.java` | Wrapper OkHttp con due client: `httpClient` per REST (connect 10s, read/write 15s) e `sseClient` con `readTimeout = 0` per stream SSE persistente. Aggiunge automaticamente `Authorization: Bearer <jwt>` se `authenticated = true` e solleva `ApiException(statusCode, message)` su errori HTTP. |
| `data/remote/ApiDtos.java` | Classi DTO Java con annotazioni `@SerializedName` (indispensabili per non rompere la serializzazione Gson quando R8 è attivo in release). |
| `data/remote/TransitDtoMapper.java` | Converte in modo difensivo i DTO Gson nei modelli immutabili di dominio (`BusStop`, `BusLine`, `ScheduledTrip`, `VehiclePosition`, `ServiceAlert`, `CrowdingReport`, `TripEvent`), scartando payload malformati senza crashare l'app. Coperto da unit test in `app/src/test/.../TransitDtoMapperTest.java` (parte della suite di 146 test unitari Android). |
| `data/remote/RemoteAuthRepository.java` | Implementa `AuthRepository`: esegue `POST /api/v1/auth/login` su un `ExecutorService` dedicato (`loginDriverAsync`), distingue `400`/`401`/`403` (`onInvalidCredentials`) da errori di rete (`onNetworkError`) e consegna il risultato sul Main Thread. |
| `data/remote/TransitSseClient.java` | Gestisce `EventSource` di OkHttp-SSE su `/api/v1/transit/stream` con riconnessione automatica a backoff esponenziale (`1s → 30s`). |
| `data/remote/RemoteTransitRepository.java` | Implementa `TransitRepository`: cache thread-safe con fallback `UnisaDatasetFactory`, bootstrap REST, applicazione incrementale degli eventi SSE, invio ordinato dei comandi autista su `commandExecutor` (single-thread) con *optimistic update*, riconciliazione su errore via `refreshBootstrapAsync()` e notifiche ai `Listener` sul Main Thread. |

### Componenti UI e servizi Android collegati ai repository
Tutti i componenti dipendono **solo dalle interfacce** `AuthRepository` e `TransitRepository` (nessun riferimento diretto a OkHttp/JSON nella UI):
- **Autenticazione:** `ui/common/LoginActivity` chiama `authRepository.loginDriverAsync(...)`; logout in `PassengerMainActivity` e `DriverTripSelectionActivity`.
- **Lato Autista:**
  - `ui/driver/DriverTripSelectionActivity`: legge linee/corse, permette la cancellazione (`cancelTrip`) e il ripristino (`restoreTrip`) per data.
  - `ui/driver/DriverConsoleActivity`: applica lo Strategy Pattern tramite `LocationProvider`, invoca `startTrip`, `endTrip`, `cancelTrip`, `restoreTrip`, `updateLiveCrowding`, `publishAlert`, `submitCrowdingReport` e, in modalità simulatore (`SimulatedGpsProvider`), `updateVehiclePosition`.
  - `location/DriverTrackingService`: Foreground Service GPS (`location`) attivo in background durante una corsa in modalità **GPS reale**; riceve i fix da `RealGpsProvider` e li invia a `RepositoryProvider.transit(this).updateVehiclePosition(...)`.
- **Lato Passeggero (osservatori `TransitRepository.Listener`):**
  - `TuttiABordoApp` + `notification/TripNotificationManager`: ascolta `onTripEvent` per emettere notifiche locali sulle corse seguite.
  - `ui/passenger/PassengerMapFragment`, `LinesListFragment`, `NearbyStopsFragment`, `RoutePlannerFragment`, `FavoritesFragment`, `LineDetailActivity`, `TripDetailActivity`: leggono dallo snapshot in cache e si aggiornano automaticamente quando arrivano gli eventi SSE.

---

## 8. Deploy e configurazione su Microsoft Azure

Il backend gira su **Azure App Service (Linux, Java 17 SE)** collegato ad **Azure Database for MySQL Flexible Server (MySQL 8.x)**.

### Build artifact (`build.gradle`)
- Compila con **Java 17** e flag `-parameters` (necessario per binding parametri Spring MVC).
- `bootJar` produce un unico fat JAR eseguibile con nome fisso **`build/libs/app.jar`** (`jar` standard disabilitato), così sia GitHub Actions sia Docker trovano sempre un solo file prevedibile.
- Dipendenze DB runtime: `com.h2database:h2` (dev/test) e `com.mysql:mysql-connector-j` + `org.flywaydb:flyway-mysql` (prod).

### Pipeline CI/CD (`.github/workflows/deploy-azure.yml`)
Ad ogni `git push` sul branch `main` (o avvio manuale `workflow_dispatch`):
1. Checkout del repository su runner `ubuntu-latest`.
2. Setup **Eclipse Temurin Java 17** con cache Gradle.
3. Esecuzione di `./gradlew --no-daemon test bootJar` — **il deploy avviene solo se tutti i test di integrazione passano** (16/16).
4. Azione `azure/webapps-deploy@v3` che carica `build/libs/app.jar` sull'App Service usando:
   - GitHub Variable `AZURE_WEBAPP_NAME`
   - GitHub Secret `AZURE_WEBAPP_PUBLISH_PROFILE`

*(Sono presenti anche `Dockerfile` multi-stage Temurin 17 non-root e `docker-compose.yml` con MySQL 8.4 per eventuali deploy containerizzati locali o su VPS.)*

### Variabili d'ambiente configurate su Azure App Service
| Variabile | Valore / Ruolo |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` — attiva `application-prod.yml` (MySQL + H2 console spenta). |
| `WEBSITES_PORT` e `PORT` | `8080` — allinea la porta su cui ascolta Tomcat embedded con il router di Azure App Service. |
| `DB_HOST` | Host del server Azure MySQL (`<server>.mysql.database.azure.com`). |
| `DB_PORT` | `3306` |
| `DB_NAME` | `tuttiabordo` |
| `DB_USERNAME` / `DB_PASSWORD` | Credenziali amministratore/applicazione MySQL. |
| `DB_SSL_MODE` | `REQUIRED` — impone connessione TLS cifrata tra App Service e Azure MySQL. |
| `JWT_SECRET` | Chiave segreta casuale di almeno 32 byte (consigliati ≥ 40 caratteri) usata per firmare i JWT HS256. |

### Accorgimenti specifici per far funzionare SSE su Azure
1. **Header anti-buffering su `/api/v1/transit/stream`** (`TransitQueryController.stream`):
   - `X-Accel-Buffering: no`
   - `Cache-Control: no-cache, no-transform`
   Senza questi header, i reverse proxy HTTP tendono ad accumulare i chunk in buffer prima di inoltrarli al client, ritardando o bloccando gli aggiornamenti live.
2. **Heartbeat periodico (`TransitEventBroadcaster.sendHeartbeat`)**: invia un evento `HEARTBEAT` ogni **15 secondi** per evitare che il load balancer di Azure (idle timeout ~230s) o gli operatori mobili chiudano silenziosamente la connessione TCP.
3. **Always On = On** (piano Basic B1): impedisce ad Azure App Service di mettere in sleep il processo JVM e di troncare gli stream SSE attivi.
4. **`server.forward-headers-strategy: framework`** (`application-prod.yml`): informa Spring Boot che TLS termina sul front-end Azure e che gli schemi/host reali arrivano tramite `X-Forwarded-*`.
5. **Dispatcher `ASYNC` ed `ERROR` aperti in `SecurityConfig`**: evita eccezioni `401` spurie alla chiusura/disconnessione asincrona degli `SseEmitter`.
