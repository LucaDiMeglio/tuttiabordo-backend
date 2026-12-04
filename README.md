# TuttiABordo Backend

Backend Java 17 / Spring Boot 3.5 per la sincronizzazione in tempo reale tra autisti e passeggeri di TuttiABordo (linee UNISA Fisciano/Baronissi).

## Stack principale
- **Java 17 + Spring Boot 3.5** (Web, Data JPA, Security, Validation, Actuator)
- **Database:** H2 in-memory (profilo `dev`) / MySQL 8 (profilo `prod`) con migrazioni **Flyway**
- **Real-time:** Server-Sent Events (`GET /api/v1/transit/stream`)
- **Sicurezza:** JWT HS256 (`Bearer` token) + password cifrate con BCrypt
- **Documentazione API:** OpenAPI / Swagger UI (`/swagger-ui.html`)

## Avvio rapido in sviluppo (H2)
Richiede JDK 17+ (`JAVA_HOME` configurato):

```powershell
$env:JAVA_HOME="C:\Program Files\Java\jdk-19"
.\gradlew.bat bootRun
```

Endpoint principali in locale (`http://localhost:8080`):
- Swagger UI: `/swagger-ui.html`
- Health check: `/actuator/health`
- Console H2 (solo `dev`): `/h2-console`
- Bootstrap dati pubblici: `GET /api/v1/transit/bootstrap`
- Stream SSE: `GET /api/v1/transit/stream`

Credenziali autista di default (seed dev):
- `autista` / `unisa` (`driver-1`)
- `autista2` / `unisa` (`driver-2`)

## Avvio con Docker e MySQL (profilo `prod`)
```bash
docker compose up --build
```
In produzione sovrascrivere sempre `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD` e `JWT_SECRET` (almeno 32 caratteri) tramite variabili d'ambiente o file `.env`.

## Test
```powershell
$env:JAVA_HOME="C:\Program Files\Java\jdk-19"
.\gradlew.bat test --no-daemon
```
