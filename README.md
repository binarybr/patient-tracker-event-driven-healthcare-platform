# Patient Tracker — Microservices

A hospital **patient-tracking platform** built as a Spring Boot 3 / Spring Cloud microservices
system. It manages users, patients, doctors, medical cases, and appointments, with
event-driven notifications over Kafka and JWT-secured access through an API gateway.

> **Version 2.0.0** — this is the microservices rewrite of an earlier monolith. The original
> monolith has been removed from the working tree (it remains in git history if ever needed);
> the deployable system is the set of modules listed below.

---

## Architecture at a glance

```
                          ┌─────────────────┐
   browser / client ─────▶│   API Gateway   │  :8080   (JWT validation, routing,
                          │  (Spring Cloud) │           rate limiting, CORS)
                          └────────┬────────┘
                                   │ routes by path, forwards
                                   │ X-User-Email / X-User-Role headers
        ┌──────────────┬───────────┼───────────┬──────────────┬───────────────┐
        ▼              ▼           ▼            ▼              ▼               ▼
   auth-service  patient-svc  doctor-svc   case-svc    appointment-svc  notification-svc
     :8081         :8082        :8083        :8084         :8085             :8086
        │              │           │            │              │               ▲
        │              │           │            │              │ Kafka events  │
        │              │           │            │              └───────────────┘
        ▼              ▼           ▼            ▼              ▼
     auth_db      patient_db   doctor_db    case_db     appointment_db   (no DB — email only)
        └──────────────┴───────────┴────────────┴──────────────┘
                              MySQL 8  (one schema per service)

   All services register with  Eureka (service-registry :8761)
   Redis :6379  → JWT blacklist + rate-limiter buckets + caches
   Kafka :9092  → appointment lifecycle events
```

Each business service owns its **own database schema** and never reaches into another
service's tables. Cross-service relationships are stored as plain IDs (e.g. an appointment
holds `patientId`, `doctorId`, `caseId`). Services discover each other through Eureka, and all
external traffic enters through the gateway.

---

## Services

| Service | Port | Database | Responsibility |
|---|---|---|---|
| **service-registry** | 8761 | — | Eureka service discovery dashboard |
| **api-gateway** | 8080 | — | Single entry point: routing, JWT auth, rate limiting, CORS, OpenAPI aggregation |
| **auth-service** | 8081 | `auth_db` | Registration, login, JWT issue/refresh/logout, users, password reset |
| **patient-service** | 8082 | `patient_db` | Patient CRUD, soft-delete/restore |
| **doctor-service** | 8083 | `doctor_db` | Doctor CRUD, approval workflow, weekly availability |
| **case-service** | 8084 | `case_db` | Medical cases + versioned history |
| **appointment-service** | 8085 | `appointment_db` | Appointment lifecycle, reminders, Kafka event publishing |
| **notification-service** | 8086 | — | Consumes appointment events, sends emails |

**Infrastructure containers:** MySQL 8, Redis 7.2, Kafka + Zookeeper (Confluent 7.6),
Kafka UI.

---

## Tech stack

- **Java 21**, **Spring Boot 3.3.4**, **Spring Cloud 2023.0.3**
- Spring Cloud Gateway (reactive) · Netflix Eureka · Spring Security + JWT (jjwt 0.11.5)
- Spring Data JPA · **MySQL 8** · **Flyway** migrations (`ddl-auto: validate`)
- **Redis** (token blacklist, rate-limiter, cache) · **Apache Kafka** (async events)
- springdoc-openapi (Swagger UI) · MapStruct · Lombok
- **Docker Compose** for the full local stack · Maven multi-module build

---

## Quick start

The fastest path is Docker Compose. The Dockerfiles copy pre-built jars, so package first, then
build the images:

```powershell
mvn clean package -DskipTests      # build every module's jar (JDK 21+)
docker compose up -d --build       # build images and start the whole stack
```

Then watch them come up and confirm registration:

- **Eureka dashboard:** http://localhost:8761 — all six business services should appear as `UP`
- **Swagger UI (aggregated):** http://localhost:8080/swagger-ui.html
- **Kafka UI:** http://localhost:8090

Load demo data (admin, doctors, patients, cases, appointments) with the seed script:

```powershell
.\sample-data\seed.ps1
```

> ⚠️ **MySQL is published on host port `3308`** (not the default 3306) to avoid clashing with a
> local MySQL install. Inside the Docker network services still use `mysql:3306`. To connect a
> GUI client from your host, use `localhost:3308`.

**Web UI.** A React + TypeScript + MUI front-end lives in the separate
`patient-tracker-event-driven-healthcare-platform-ui` repo. It runs as its own Docker stack on
http://localhost:3000 (its nginx proxies `/api` to this gateway), or can be launched *together*
with the backend via the optional single-run `ui` service in `docker-compose.yml`


---

## API overview

All endpoints are reached through the gateway at `http://localhost:8080`. Authentication is a
**Bearer JWT** obtained from `/api/auth/login`.

| Area | Base path | Notable endpoints |
|---|---|---|
| Auth | `/api/auth` | `POST /register`, `POST /login`, `POST /refresh`, `POST /logout`, `POST /forget-password`, `POST /reset-password` |
| Users | `/api/users` | `GET /me`, `GET /` (admin), `PUT /{id}` (admin), `POST /me/change-password`, `PATCH /me/link-profile` |
| Patients | `/api/patients` | `GET /`, `GET /paged`, `GET /{id}`, `POST /`, `PUT /{id}` · admin: `GET /api/admin/patients` (all, incl. deleted), `{id}/soft`, `{id}/restore`, `{id}/hard` |
| Doctors | `/api/doctors` | `GET /`, `GET /approved`, `GET /search`, `GET /{id}`, `POST /`, `PUT /{id}` · admin: `GET /api/admin/doctors` (all, incl. deleted), `{id}/approve`, `{id}/reject`, `{id}/soft`, `{id}/restore`, `{id}/hard` |
| Availability | `/api/doctor-availability` | `GET /doctor/{id}`, `POST /` (doctor), `DELETE /{id}` |
| Cases | `/api/cases` | `GET /`, `GET /{id}`, `GET /patient/{id}`, `POST /`, `PUT /{id}`, `PATCH /{id}/status`, `GET /{id}/history` |
| Appointments | `/api/appointments` | `GET /`, `GET /patient/{id}`, `GET /doctor/{id}`, `POST /`, `PATCH /{id}/cancel`, `PATCH /{id}/complete` |

A ready-to-run request collection for the **IntelliJ HTTP client** is in
[`sample-data/requests.http`](sample-data/requests.http).

---

## Security model

1. A client logs in via `auth-service` and receives a short-lived **access token** (30 min) and
   a **refresh token**.
2. Every request carries `Authorization: Bearer <token>`. The **gateway** validates the
   signature, checks a **Redis blacklist** (populated on logout), then injects trusted
   `X-User-Email` and `X-User-Role` headers and forwards the request.
3. Downstream services **trust those headers** (they do not re-validate the JWT) and enforce
   role rules with `@PreAuthorize`. Roles are `ADMIN`, `DOCTOR`, `PATIENT`.

---

# Running the Patient Tracker

This guide covers building and running the full stack with Docker Compose (recommended) and
running individual services locally for development.

---

## Prerequisites

| Tool | Version | Notes |
|---|---|---|
| Docker Desktop | recent | Includes Docker Compose v2 (`docker compose`, not `docker-compose`) |
| Java JDK | **21** | Only needed for local (non-Docker) runs |
| Maven | 3.9+ | The bundled wrapper `./mvnw` works too |

You do **not** need a local MySQL, Redis, or Kafka — Compose provides them.

---

## Option A — Run everything with Docker Compose (recommended)

> **Build the jars first.** Each service's `Dockerfile` *copies a pre-built jar*
> (`COPY target/<service>-2.0.0.jar`) — it does **not** compile inside Docker. So you must
> package the modules before building images, or the image build fails on a missing jar.

From the project root:

```powershell
mvn clean package -DskipTests      # produce every module's target/*.jar (requires JDK 21+)
docker compose up -d --build       # build images from those jars and start everything
```

This builds all eight modules into images and starts them plus MySQL, Redis,
Kafka/Zookeeper, and Kafka UI. First build takes a few minutes; subsequent runs reuse layers.
After changing Java code in a service, re-run `mvn package` for it before
`docker compose up -d --build <service>`.

### Startup order

Compose enforces ordering with health checks. Infrastructure (MySQL, Redis, Kafka) and the
service-registry must report **healthy** before the business services start. Expect the
business services to come up ~25–30 s after the platform is healthy.

### Verify it's up

```powershell
docker compose ps
```

All containers should be `running`; `pt-mysql`, `pt-redis`, `pt-kafka`, and
`pt-service-registry` show `(healthy)`.

| Check | URL |
|---|---|
| Eureka — all services registered `UP` | http://localhost:8761 |
| Aggregated Swagger UI | http://localhost:8080/swagger-ui.html |
| Kafka UI | http://localhost:8090 |
| Gateway health | http://localhost:8080/actuator/health |

Confirm each app finished booting:

```powershell
docker compose logs --tail=5 auth-service patient-service doctor-service case-service appointment-service notification-service
```

Look for `Started <Name>Application in N seconds` in each.

### Stop / reset

```powershell
docker compose stop              # stop containers, keep data
docker compose down              # remove containers + network, keep volumes
docker compose down -v           # ALSO wipe MySQL + Redis data (fresh DB next start)
```

---

## Front-end (web UI)

The React/TypeScript web UI lives in a **separate repo**
(`patient-tracker-microservices-ui`) and, by default, runs as its **own** Docker stack — see
that repo's README for details. In short, once the backend is up:

```powershell
# from the UI repo:
docker compose up -d --build      # serves the UI on http://localhost:3000
```

The UI's bundled nginx reverse-proxies `/api` to this gateway, so no extra CORS setup is needed.

**Optional single-run (everything in one command).** To bring the UI up *together* with the
backend, uncomment the `ui` service near the bottom of
[docker-compose.yml](docker-compose.yml) and then run `docker compose up -d --build` from this
folder — it builds the UI image from the UI repo and starts it on `:3000` alongside the backend.
This is off by default so the two stacks stay independent.

---

## Ports

| Component | Host port | In-container | Notes |
|---|-----------|---|---|
| API Gateway | **8080**  | 8080 | All client traffic enters here |
| auth-service | 8081      | 8081 | |
| patient-service | 8082      | 8082 | |
| doctor-service | 8083      | 8083 | |
| case-service | 8084      | 8084 | |
| appointment-service | 8085      | 8085 | |
| notification-service | 8086      | 8086 | |
| service-registry (Eureka) | 8761      | 8761 | |
| **MySQL** | **3308**  | 3306 | ⚠️ host port remapped — see note below |
| Redis | 6379      | 6379 | |
| Kafka (host listener) | 9092      | 9092 | in-network brokers use `kafka:29092` |
| Zookeeper | 2181      | 2181 | |
| Kafka UI | 8090      | 8080 | |
| Web UI (separate stack) | 3000      | 80 | React app + nginx; proxies `/api` to the gateway |

> ⚠️ **MySQL host port is 3308.** It is mapped `3308:3306` in [docker-compose.yml](docker-compose.yml)
> so it won't collide with a MySQL already installed on your machine. Connect host tools to
> `localhost:3308` (user `root`, password `binary777Code`). Services *inside* the Docker
> network still talk to `mysql:3306`, so application config is unaffected.

---

## Option B — Run services locally (development)

Useful when iterating on one service in your IDE while the rest run in Docker.

### 1. Start only the infrastructure

```powershell
docker compose up -d mysql redis kafka zookeeper service-registry
```

### 2. Point the service at local infrastructure

Each service reads its dependencies from environment variables with sensible localhost
defaults (see each `application.yml`). When running locally, MySQL is reached on the host port
**3308**, so override the datasource URL. For example, for `auth-service`:

```powershell
$env:SPRING_DATASOURCE_URL  = "jdbc:mysql://localhost:3308/auth_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true"
$env:SPRING_DATASOURCE_USERNAME = "root"
$env:SPRING_DATASOURCE_PASSWORD = "binary777Code"
$env:SPRING_REDIS_HOST = "localhost"
$env:EUREKA_CLIENT_SERVICE_URL_DEFAULTZONE = "http://localhost:8761/eureka/"

cd auth-service
..\mvnw spring-boot:run
```

(Services that use Kafka also need `$env:SPRING_KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"`.)

### 3. Build the whole project

```powershell
.\mvnw clean package            # build all modules + run tests
.\mvnw clean package -DskipTests
```

Each module produces a runnable Spring Boot jar under its own `target/`.

---

## Database & migrations

- Each service owns one schema: `auth_db`, `patient_db`, `doctor_db`, `case_db`,
  `appointment_db`. They are created by [init-db.sql](init-db.sql) when the MySQL container
  first initializes its data volume.
- Tables are managed by **Flyway** migrations in each service
  (`src/main/resources/db/migration`). JPA runs with `ddl-auto: validate`, so the app will
  **fail to start if the schema doesn't match** the entities — migrations are the source of truth.
- There is **no pre-seeded admin user.** Bootstrap one by registering with role `ADMIN`
  (the register endpoint accepts any role) — the seed script does this for you. See
  [sample-data/](sample-data/).

To connect a SQL client:

```
Host: localhost   Port: 3308   User: root   Password: binary777Code
```

---

## Email notifications

`notification-service` consumes appointment events from Kafka and attempts to send emails via
SMTP at `localhost:1025` (the default in its config). The Compose stack does **not** include an
SMTP server, so real delivery will fail and be logged as a caught error — but you can still see
each notification in the logs:

```powershell
docker compose logs -f notification-service
```

Look for `[NOTIFICATION] Appointment CREATED ...` lines. To capture actual emails, run a dev
SMTP server such as **MailHog** on port 1025 and the messages will land in its inbox.

---

## Troubleshooting

**`bind: ... port 3306 ... only one usage of each socket address`**
A MySQL is already running on your host. The container's host port is already remapped to 3308,
so this shouldn't recur — but if you changed it back, either remap again or stop the local
MySQL service (`Stop-Service MySQL80`).

**`dependency failed to start: container pt-service-registry is unhealthy`**
The registry's health check uses `wget` (the image has no `curl`). If you see this after editing
the compose file, make sure the `service-registry` health check command points at a binary that
exists in the image.

**A business service exits / restarts on boot**
Almost always it can't reach MySQL, Redis, Kafka, or Eureka, or a Flyway migration failed.
Check its logs: `docker compose logs <service>`. With `ddl-auto: validate`, a schema mismatch
also stops startup.

**`401 Unauthorized` from the gateway**
The token is missing, expired (access tokens last 30 min), malformed, or was blacklisted by a
logout. Re-login via `/api/auth/login`, or use `/api/auth/refresh`.

**Changes to a service aren't reflected**
Rebuild its image: `docker compose up -d --build <service>`.

**Compose warns `the attribute version is obsolete`**
Harmless. You can delete the `version:` line at the top of `docker-compose.yml` to silence it.
