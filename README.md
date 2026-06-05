# Patient Tracker — Microservices

A hospital **patient-tracking platform** built as a Spring Boot 3 / Spring Cloud microservices
system. It manages users, patients, doctors, medical cases, and appointments, with
event-driven notifications over Kafka and JWT-secured access through an API gateway.

> **Version 2.0.0** — this is the microservices rewrite of an earlier monolith. The original
> monolith has been removed from the working tree (it remains in git history if ever needed);
> the deployable system is the set of modules listed below.

---

## Contents

- [Architecture at a glance](#architecture-at-a-glance)
- [Services](#services)
- [Tech stack](#tech-stack)
- [Quick start](#quick-start)
- [API overview](#api-overview)
- [Security model](#security-model)
- [Documentation map](#documentation-map)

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

See [ARCHITECTURE.md](ARCHITECTURE.md) for the full design walkthrough.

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
`patient-tracker-microservices-ui` repo. It runs as its own Docker stack on
http://localhost:3000 (its nginx proxies `/api` to this gateway), or can be launched *together*
with the backend via the optional single-run `ui` service in `docker-compose.yml` — see
[RUNNING.md](RUNNING.md) → *Front-end (web UI)*.

Full instructions, local (non-Docker) runs, and troubleshooting are in **[RUNNING.md](RUNNING.md)**.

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

This keeps token verification in one place while letting each service make fine-grained
authorization decisions. Details and the rationale are in [ARCHITECTURE.md](ARCHITECTURE.md).

---

## Documentation map

| File | What's in it |
|---|---|
| **README.md** | This overview |
| **[RUNNING.md](RUNNING.md)** | How to build and run (Docker + local), ports, the web UI / single-run, troubleshooting |
| **[ARCHITECTURE.md](ARCHITECTURE.md)** | Design deep-dive (the *why*): request flow, auth model, data ownership, events |
| **[TECHNICAL.md](TECHNICAL.md)** | Mechanics deep-dive (the *how*): component wiring, function-level flows, sequence diagrams |
| **[SYNOPSIS.md](SYNOPSIS.md)** | Project synopsis / overview document |
| **[sample-data/](sample-data/)** | Seed script + IntelliJ HTTP request collection + walkthrough of the demo dataset |
| **[postman/](postman/)** | Postman collections (gateway E2E + direct-service debugging) |
| Web UI | Separate repo `patient-tracker-microservices-ui` (React + TS + MUI) — see its own README |
