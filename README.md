# TuttiABordo Backend

Backend **Java 17 / Spring Boot 3.5** per la sincronizzazione in tempo reale tra autisti e passeggeri dell'app Android **TuttiABordo** (linee universitarie UNISA verso Fisciano e Baronissi), distribuito su **Microsoft Azure App Service + Azure Database for MySQL**.

## Stack tecnologico
- **Runtime & Framework:** Java 17, Spring Boot `3.5.7` (Web, Data JPA, Security, Validation, Actuator)
- **Database & Migrazioni:** H2 in-memory (profilo `dev`), MySQL 8 + HikariCP (profilo `prod`), **Flyway** (`V1`–`V3`) con `ddl-auto: validate`
- **Real-time:** Server-Sent Events (`GET /api/v1/transit/stream`, heartbeat ogni 15s, header anti-buffering cloud)
- **Sicurezza:** Spring Security stateless, JWT **HMAC-SHA256** (`JJWT 0.12.6`, scadenza 12h), password cifrate con **BCrypt**
- **API Docs & CI/CD:** Springdoc OpenAPI / Swagger UI (`2.8.13`), Docker multi-stage, GitHub Actions (`.github/workflows/deploy-azure.yml`)
- **Testing:** `@SpringBootTest` + `MockMvc` (16 test di integrazione)

## Prerequisiti
- **JDK 17+** configurato in `JAVA_HOME`
- *(Opzionale)* **Docker + Docker Compose** per eseguire in locale lo stack completo con MySQL 8 (profilo `prod`)

## Avvio rapido in sviluppo (profilo `dev`, database H2 in memoria)

Su Windows (PowerShell):
```powershell
.\gradlew.bat bootRun
```
Su Linux/macOS:
```bash
./gradlew bootRun
```

All'avvio Flyway crea automaticamente lo schema su H2 e `UnisaDataSeeder` popola le 15 fermate, 8 linee, 151 corse, 22 report storici e gli account autista demo (personalizzabili via variabili d'ambiente `DEMO_DRIVER_USERNAME` e `DEMO_DRIVER_PASSWORD`).

Endpoint utili in locale (`http://localhost:8080`):
- **Swagger UI:** `/swagger-ui.html`
- **Health check:** `/actuator/health`
- **Console H2 (solo profilo `dev`):** `/h2-console`
- **Snapshot iniziale pubblico:** `GET /api/v1/transit/bootstrap`
- **Stream SSE live:** `GET /api/v1/transit/stream`

## Avvio con Docker e MySQL 8 (profilo `prod`)

Impostare le variabili richieste (mai usare valori deboli o di sviluppo in produzione):
```bash
export DB_PASSWORD="<YOUR_DB_PASSWORD>"
export MYSQL_ROOT_PASSWORD="<YOUR_MYSQL_ROOT_PASSWORD>"
export JWT_SECRET="<YOUR_STRONG_JWT_SECRET_MIN_32_CHARS>"

docker compose up --build
```
> **Nota:** in produzione `JWT_SECRET` è **obbligatorio** e deve essere lungo almeno **32 byte (256 bit)**, altrimenti `JwtService` blocca intenzionalmente l'avvio del server.

## Build e Test

```powershell
# Eseguire tutti i 16 test di integrazione (profilo dev / H2)
.\gradlew.bat --no-daemon test

# Generare il fat JAR eseguibile (build/libs/app.jar)
.\gradlew.bat --no-daemon bootJar
```
*(Su Linux/macOS sostituire `.\gradlew.bat` con `./gradlew`.)*

## Documentazione del progetto
- **[`README.md`](README.md)** — Guida rapida di avvio, configurazione, test e mappa dei file.
- **[`DOCS_ARCHITETTURA.md`](DOCS_ARCHITETTURA.md)** — Documentazione architetturale completa end-to-end (package, schema MySQL/ER, sicurezza JWT, catalogo endpoint REST/SSE, diagrammi di sequenza e deploy Azure).
- **[`TuttiABordo/DOCS_ANDROID.md`](https://github.com/LucaDiMeglio/TuttiABordo/blob/main/DOCS_ANDROID.md)** — Documentazione tecnica interna dell'app Android client.

## Mappa di ingresso rapida

| Se vuoi modificare... | Apri questi file (`src/main/`) |
|---|---|
| Regole di accesso HTTP, filtro Bearer JWT o firma token | `java/.../config/SecurityConfig.java`, `security/JwtAuthenticationFilter.java`, `security/JwtService.java` |
| Login autisti e verifica BCrypt | `controller/AuthController.java`, `service/AuthService.java` |
| Endpoint pubblici Passeggero (`/bootstrap`, `/stream`, ecc.) | `controller/TransitQueryController.java` |
| Endpoint protetti Autista (avvio/fine/cancella/ripristina, GPS, affollamento, avvisi) | `controller/TripCommandController.java`, `controller/TripLiveController.java`, `controller/DriverReportController.java` |
| Logica di business, transazioni, lock autista, `broadcastAfterCommit` e pulizia veicoli stale | `service/TransitService.java` |
| Stream SSE, lista client connessi e `HEARTBEAT` 15s | `sse/TransitEventBroadcaster.java` |
| Contratti JSON (input `@Valid` e output) o mapping errori HTTP | `dto/*.java`, `exception/GlobalExceptionHandler.java` |
| Schema database, migrazioni Flyway, entità JPA o query Spring Data | `resources/db/migration/V1..V3*.sql`, `model/*Entity.java`, `repository/*Repository.java` |
| Dataset iniziale UNISA e account autisti seed | `service/UnisaDataSeeder.java` |
| Profili `dev`/`prod`, HikariCP, Docker o CI/CD Azure | `resources/application*.yml`, `config/AppProperties.java`, `Dockerfile`, `docker-compose.yml`, `.github/workflows/deploy-azure.yml` |
