# Project Synopsis

## Patient Tracker — A Microservices-Based Hospital Management Platform

**Version:** 2.0.0  
**Architecture:** Spring Boot 3 / Spring Cloud Microservices  
**Document date:** 30 May 2026

---

## 1. Abstract

Patient Tracker is a backend platform that digitises the core clinical workflow of a
hospital — managing user identities, patient and doctor profiles, medical cases, and
appointments — built as a distributed **microservices** system rather than a single
application. Eight independently deployable Spring Boot services communicate through a
central API gateway and a Eureka service registry, persist to isolated MySQL schemas, and
coordinate asynchronous work (appointment notifications and reminders) over Apache Kafka.
The system demonstrates modern backend engineering practices: token-based security with a
single edge-authentication point, per-service data ownership, event-driven messaging,
distributed caching, schema migrations, API documentation, and containerised deployment.

---

## 2. Introduction

Hospitals handle large volumes of inter-related data — patients, doctors, diagnoses,
prescriptions, and scheduled visits — that must remain consistent, secure, and available.
A traditional monolithic application couples all of these concerns into one deployable unit,
making it harder to scale individual features, isolate failures, or evolve parts of the
system independently.

This project re-architects such a hospital management system into a set of small, focused
services, each responsible for one business capability. The result is a platform where, for
example, the authentication service can be hardened and redeployed without touching the
appointment-scheduling logic, and the notification workload can scale on event volume
independently of the request-serving services.

---

## 3. Problem Statement

Build a secure, modular hospital management backend that:

- authenticates and authorises three classes of users (administrators, doctors, patients);
- manages patient and doctor records, medical cases, and appointments;
- keeps each business domain loosely coupled so it can be developed, deployed, and scaled
  on its own;
- delivers timely notifications (appointment confirmations, cancellations, reminders)
  without blocking the core booking workflow;
- exposes a single, consistent, documented API surface to clients.

---

## 4. Objectives

1. Decompose hospital management into cohesive, independently deployable services.
2. Provide a single secure entry point (API gateway) with centralised JWT authentication,
   request routing, rate limiting, and CORS.
3. Implement role-based access control across all services (ADMIN, DOCTOR, PATIENT).
4. Give each service exclusive ownership of its database schema (no shared tables).
5. Decouple side effects (notifications) from primary transactions using event streaming.
6. Apply caching, schema versioning, and API documentation as first-class concerns.
7. Make the whole system reproducible locally through containerisation.

---

## 5. Scope

**In scope**

- User registration, login, JWT issuance/refresh/logout, and password reset.
- Patient profile management with soft-delete and restore.
- Doctor profile management, an approval workflow, search, and weekly availability.
- Medical cases with an append-only version history.
- Appointment lifecycle (book, cancel, complete) with event publication.
- Email notifications and time-based appointment reminders.
- Service discovery, gateway routing, distributed caching, and API docs aggregation.

**Out of scope (current version)**

- Front-end / UI (the platform is a backend API).
- Billing, pharmacy inventory, lab integrations, and reporting/exports.
- Production-grade secrets management and horizontal auto-scaling.

---

## 6. Proposed System

The platform is composed of **eight services** plus shared infrastructure. Clients interact
only with the API gateway; all internal services are discovered dynamically via Eureka.

```
                     ┌─────────────────┐
   Client ──────────▶│   API Gateway   │ :8080  (JWT auth, routing, rate limit, CORS)
                     └────────┬────────┘
                              │  load-balanced routing via Eureka
   ┌──────────┬──────────┬────┴─────┬───────────┬───────────────┬────────────────┐
   ▼          ▼          ▼          ▼           ▼               ▼                ▼
  auth     patient    doctor      case     appointment   notification    (Eureka registry)
 :8081      :8082     :8083      :8084        :8085          :8086            :8761
   │          │          │          │           │ Kafka events  ▲
   ▼          ▼          ▼          ▼           ▼ ──────────────┘
 auth_db  patient_db doctor_db  case_db   appointment_db
   └──────────┴──────────┴──────────┴───────────┘
                 MySQL 8 (one schema per service)
   Redis  — JWT blacklist, rate-limiter buckets, entity caches
   Kafka  — appointment lifecycle events
```

**Authentication flow.** A client logs in through the gateway and receives a short-lived
access token (JWT) and a refresh token. The gateway validates the token once at the edge,
checks a Redis blacklist (for logged-out tokens), and forwards the verified user identity to
downstream services as trusted headers. Downstream services therefore enforce role rules
without re-parsing the token. Refresh tokens are rotated on use, and logout blacklists the
access token for its remaining lifetime.

**Event-driven notifications.** Booking, cancelling, or completing an appointment publishes
an event to Kafka. A separate, stateless notification service consumes these events and
sends emails, so notification work never blocks or fails the booking transaction. A
scheduler publishes reminder events for upcoming appointments.

---

## 7. Modules

| Module | Responsibility |
|---|---|
| **Service Registry** | Eureka server; every service registers and is discovered through it. |
| **API Gateway** | Single public entry point: routing, JWT validation, rate limiting, CORS, API-docs aggregation. |
| **Auth Service** | Registration, login, JWT issue/refresh/logout, user management, password reset. |
| **Patient Service** | Patient profile CRUD, paging, soft-delete and restore. |
| **Doctor Service** | Doctor profile CRUD, approval workflow, search, weekly availability. |
| **Case Service** | Medical cases plus an append-only version history of every change. |
| **Appointment Service** | Appointment lifecycle; publishes Kafka events; runs the reminder scheduler. |
| **Notification Service** | Stateless Kafka consumer that turns appointment events into emails. |

**User roles:** `ADMIN` (full management), `DOCTOR` (clinical operations, own availability),
`PATIENT` (own records, booking).

---

## 8. Technology Stack

| Layer | Technology |
|---|---|
| Language / Runtime | Java 21 |
| Framework | Spring Boot 3.3.4, Spring Cloud 2023.0.3 |
| API Gateway | Spring Cloud Gateway (reactive) |
| Service Discovery | Netflix Eureka |
| Security | Spring Security, JWT (jjwt) with refresh-token rotation |
| Persistence | Spring Data JPA, MySQL 8, Flyway migrations |
| Caching / Store | Redis 7.2 (token blacklist, rate limiting, entity caches) |
| Messaging | Apache Kafka (Confluent 7.6) |
| API Documentation | springdoc-openapi / Swagger UI |
| Build | Apache Maven (multi-module) |
| Deployment | Docker, Docker Compose |
| Utilities | Lombok, MapStruct |

---

## 9. Methodology

The system follows a **domain-driven, capability-based decomposition**: each service maps to
one business aggregate (patient, doctor, case, appointment, identity) and owns its data.
Cross-service relationships are stored as plain identifiers rather than foreign keys, keeping
services independent at the database level.

Development practices applied:

- **Database-first schema control** with Flyway; entities are validated against the migrated
  schema at startup (`ddl-auto: validate`).
- **Edge security**: authentication centralised at the gateway; authorisation enforced
  per-endpoint with method-level checks.
- **Asynchronous integration** for side effects via Kafka topics, with the producer keyed by
  appointment id to preserve per-entity ordering.
- **Containerised, reproducible environment** so the entire stack (services + MySQL + Redis +
  Kafka) starts with a single command.

---

## 10. Key Features

- Centralised JWT authentication with refresh-token rotation and Redis-backed logout.
- Role-based access control (ADMIN / DOCTOR / PATIENT) across all services.
- Per-service database isolation (schema-per-service).
- Doctor approval workflow and searchable, paginated doctor directory.
- Weekly doctor availability scheduling.
- Medical cases with automatic, append-only version history (clinical audit trail).
- Appointment lifecycle with illegal-transition guards.
- Event-driven email notifications and automated appointment reminders.
- Soft-delete, restore, and permanent (hard) delete for patients and doctors, with an
  admin-only view that lists records including soft-deleted ones.
- Distributed caching of read-heavy lookups.
- Per-IP rate limiting on authentication endpoints.
- Aggregated, interactive API documentation (Swagger UI through the gateway).

---

## 11. Data Model (Summary)

| Entity | Owning service | Key attributes |
|---|---|---|
| User Account | Auth | email, password hash, role, status, optional doctor/patient link |
| Refresh Token | Auth | hashed token, expiry, revoked/replaced-by (rotation) |
| Patient | Patient | name, date of birth, contact, gender, soft-delete flag |
| Doctor | Doctor | name, speciality, hospital, approved flag, soft-delete flag |
| Doctor Availability | Doctor | day of week, start/end time, active flag |
| Medical Case | Case | patient id, doctor id, diagnosis, symptoms, medicines, status |
| Medical Case Version | Case | version number + snapshot of clinical fields |
| Appointment | Appointment | case/patient/doctor ids, time, status, reminder-sent flag |

---

## 12. Security Considerations

- Passwords stored as BCrypt hashes; tokens stored only as SHA-256 hashes.
- JWT verified once at the gateway; internal services trust gateway-injected identity headers
  and must therefore not be exposed publicly.
- Short-lived access tokens; refresh tokens rotated and revocable; logout blacklist with TTL.
- A shared signing secret between the gateway and auth service (supplied via configuration).

---

## 13. Hardware & Software Requirements

**Software**

- JDK 21, Apache Maven 3.9+
- Docker Desktop (Docker Compose v2)
- MySQL 8, Redis 7.2, Apache Kafka (provided as containers)

**Hardware (development)**

- 4-core CPU (8 recommended)
- 8 GB RAM minimum (16 GB recommended — the full stack runs ~13 containers)
- ~5 GB free disk for images and build artifacts

---

## 14. Testing

- An automated seed script populates a realistic demo dataset (admin, doctors, patients,
  cases, appointments) through the public API.
- Two Postman collections are provided: an end-to-end gateway collection (with token and id
  chaining) and a direct-service collection for component-level debugging and health checks.
- API behaviour is observable through Swagger UI, Eureka dashboard, and Kafka UI.

---

## 15. Limitations & Future Enhancements

**Current limitations**

- No user interface; backend API only.
- Cross-service consistency is enforced at the application layer, not by distributed
  transactions.
- Email delivery requires an external SMTP server; configuration secrets use development
  defaults.

**Future enhancements**

- Web/mobile front-end and a unified dashboard.
- Saga-based or outbox-pattern consistency for cross-service operations.
- Additional notification channels (SMS, push) and reporting/export modules.
- Centralised logging, distributed tracing, and metrics (observability stack).
- Container orchestration (Kubernetes) with secrets management and auto-scaling.

---

## 16. Conclusion

Patient Tracker demonstrates how a hospital management system can be built as a cohesive set
of small, independently deployable services. By centralising security at the gateway, giving
each service ownership of its data, and decoupling side effects through event streaming, the
platform achieves modularity, clear separation of concerns, and room to scale individual
capabilities — while remaining straightforward to run locally through containerisation. It
serves both as a functional backend for hospital workflows and as a practical reference for
modern microservices design with Spring Boot and Spring Cloud.
