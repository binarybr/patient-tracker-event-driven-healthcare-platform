# Architecture & Design

This document explains *how* the Patient Tracker system is put together and *why*. For setup
and run instructions see [RUNNING.md](RUNNING.md); for a quick overview see [README.md](README.md).

---

## 1. What the system does

The platform tracks the clinical workflow of a hospital:

- **Users** authenticate and are assigned a role: `ADMIN`, `DOCTOR`, or `PATIENT`.
- **Patients** and **Doctors** are profile records. Doctors go through an **approval** workflow
  and publish weekly **availability** slots.
- **Medical cases** capture a patient's diagnosis, symptoms, and medicines for a given doctor,
  with a **versioned history** of every change.
- **Appointments** link a case + patient + doctor at a point in time and move through a
  lifecycle (`SCHEDULED → COMPLETED | CANCELLED`). Lifecycle changes emit **events**.
- **Notifications** are sent (email) in response to those events, including time-based
  **reminders**.

---

## 2. Why microservices

The project began as a single Spring Boot monolith (since removed from the working tree, but
preserved in git history). Version 2.0.0 decomposed it along business capability boundaries so
each concern can scale, deploy, and fail independently:

- **auth** is isolated because security changes shouldn't force redeploys of clinical features.
- **patient / doctor / case / appointment** are separate aggregates with distinct lifecycles.
- **notification** is purely reactive and stateless — it scales on event volume, not requests.

The **deployable system is the eight modules** listed in the root `pom.xml`. A few monolith-only
features (Excel export, SMS notifications, the data seeder) were not carried over and live only
in history.

---

## 3. Component topology

```
                        ┌──────────────────────────┐
   Client ─── HTTPS ───▶│        API Gateway        │ :8080
                        │  Spring Cloud Gateway      │
                        │  • route by path           │
                        │  • validate JWT            │
                        │  • check Redis blacklist   │
                        │  • inject identity headers │
                        │  • rate limit (Redis)      │
                        │  • CORS                    │
                        └─────────────┬──────────────┘
                                      │  lb://<service>  (Eureka load balancing)
       ┌───────────┬──────────────┬───┴────────┬───────────────┬────────────────┐
       ▼           ▼              ▼            ▼               ▼                ▼
   auth-service patient-svc   doctor-svc    case-svc    appointment-svc  notification-svc
       │           │              │            │               │  produces        ▲ consumes
       │           │              │            │               ▼  ───────────────▶│
       │           │              │            │           ┌─────────┐            │
       ▼           ▼              ▼            ▼           │  Kafka  │────────────┘
    auth_db    patient_db     doctor_db     case_db        └─────────┘
       └───────────┴──────────────┴────────────┴── appointment_db
                         MySQL 8 (schema-per-service)

   service-registry (Eureka) :8761  ◀── every service registers & discovers peers
   Redis :6379  ── blacklist · rate-limit buckets · caches
```

### Supporting infrastructure

| Concern | Technology | Used by |
|---|---|---|
| Service discovery | Netflix Eureka (`service-registry`) | all services + gateway |
| Edge routing / auth | Spring Cloud Gateway (`api-gateway`) | all client traffic |
| Persistence | MySQL 8, one schema per service | auth, patient, doctor, case, appointment |
| Schema versioning | Flyway (`ddl-auto: validate`) | all DB-backed services |
| Token blacklist, rate limiting, cache | Redis | gateway, auth, patient, doctor, appointment |
| Async messaging | Apache Kafka | appointment (producer) → notification (consumer) |

---

## 4. Request flow & the security model

Authentication is centralized at the gateway; **authorization** is enforced at each service.

### Login and token issuance (`auth-service`)

1. `POST /api/auth/register` creates a `UserAccount` (BCrypt password hash) and returns tokens.
   The endpoint accepts any role, which is how the **first admin** is bootstrapped.
2. `POST /api/auth/login` authenticates and issues:
   - an **access token** — JWT, ~30 minutes, carries `subject` (email) and `role`;
   - a **refresh token** — JWT, longer-lived; its hash is stored in `refresh_tokens`.
3. `POST /api/auth/refresh` **rotates** the refresh token: the old one is revoked and linked to
   its replacement (`replaced_by`), and a new access+refresh pair is issued.
4. `POST /api/auth/logout` adds the access token's hash to a **Redis blacklist** with a TTL equal
   to the token's remaining lifetime, so it can't be reused before it would naturally expire.

### Every subsequent request (gateway → service)

```
Client ──Authorization: Bearer <jwt>──▶ Gateway
                                         │ 1. public path?  → pass through
                                         │ 2. signature valid?            (JwtService)
                                         │ 3. token hash in Redis blacklist? → 401
                                         │ 4. extract email + role
                                         │ 5. add headers:
                                         │      X-User-Email: <email>
                                         │      X-User-Role:  <role>
                                         ▼
                              downstream service
                              HeaderAuthFilter builds an Authentication
                              from the trusted headers (ROLE_<role>)
                              @PreAuthorize on each endpoint enforces the rule
```

**Public paths** (no token required): `/api/auth/login|register|refresh|forget-password|reset-password`,
`/api/health`, `/actuator`, Swagger/OpenAPI routes. See
[`JwtAuthenticationFilter`](api-gateway/src/main/java/com/patienttracker/gateway/filter/JwtAuthenticationFilter.java).

**Why trust headers downstream?** The JWT is verified exactly once, at the edge. Internal
services aren't exposed publicly (only the gateway is), so they accept the gateway's asserted
identity via `X-User-Email` / `X-User-Role` and focus on role checks. This avoids duplicating
JWT parsing in every service. The trade-off: services must **not** be reachable directly from
outside the cluster — in production, lock them to the gateway's network.

### Roles & representative rules

| Action | ADMIN | DOCTOR | PATIENT |
|---|:--:|:--:|:--:|
| Create/update patients & doctors | ✅ | — | — |
| Soft/hard delete, approve/reject | ✅ | — | — |
| List patients | ✅ | ✅ | — |
| View a single patient | ✅ | ✅ | ✅ |
| Create medical case | ✅ | ✅ | — |
| Post own availability | — | ✅ | — |
| Book an appointment | ✅ | ✅ | ✅ |
| Complete an appointment | ✅ | ✅ | — |

Rules are expressed with `@PreAuthorize("hasRole(...)")` / `hasAnyRole(...)` on the controllers.

---

## 5. Data ownership & cross-service references

Each service has a **private schema** and no service queries another's tables. Relationships
that span services are stored as **plain ID columns**, not foreign keys:

- `medical_cases` holds `patient_id` and `doctor_id`.
- `appointments` holds `case_id`, `patient_id`, `doctor_id`.
- `users` holds optional `doctor_id` / `patient_id` to link a login to its profile
  (set via `PATCH /api/users/me/link-profile`).

This keeps services decoupled at the database level — there is no shared transaction across
services, and referential integrity across boundaries is the application's responsibility.

### Core entities

| Entity | Service | Key fields |
|---|---|---|
| `UserAccount` (`users`) | auth | email, passwordHash, role, status, doctorId?, patientId? |
| `RefreshToken` | auth | subject, tokenHash, expiresAt, revoked, replacedBy |
| `PasswordResetToken` | auth | userId, tokenHash, expiresAt, used |
| `Patient` | patient | name, dateOfBirth, address, phone, gender, deleted (soft) |
| `Doctor` | doctor | name, speciality, hospital, address, phone, gender, approved, deleted |
| `DoctorAvailability` | doctor | doctorId, dayOfWeek, startTime, endTime |
| `MedicalCase` | case | patientId, doctorId, title, diagnosis, symptoms, medicines, status (OPEN/CLOSED) |
| `MedicalCaseVersion` | case | snapshot of a case at each change (history) |
| `Appointment` | appointment | caseId, patientId, doctorId, apptTime, status, reminderSent |

Soft-deletable records (`Patient`, `Doctor`) carry a `deleted` flag and have
`soft` / `hard` / `restore` admin operations, plus an admin `GET /api/admin/{patients|doctors}`
that lists records *including* soft-deleted ones (the public lists hide them).

---

## 6. Event-driven notifications

Appointments are the system's event source. On each lifecycle change,
[`AppointmentEventProducer`](appointment-service/src/main/java/com/patienttracker/appointment/kafka/AppointmentEventProducer.java)
publishes an `AppointmentEvent` to a topic keyed by appointment ID:

| Topic | Published when | Consumer reaction |
|---|---|---|
| `appointment.created` | a new appointment is booked | email patient **and** doctor |
| `appointment.cancelled` | an appointment is cancelled | email patient and doctor |
| `appointment.completed` | a doctor/admin completes it | email patient |
| `appointment.reminder` | the reminder scheduler fires | remind patient and doctor |

`notification-service` subscribes to all four via `@KafkaListener` (consumer group
`notification-service`, `auto-offset-reset: earliest`) and sends `SimpleMailMessage`s through
`JavaMailSender`. The event payload is self-contained (ids, time, status, `occurredAt`), so the
notifier never calls back into other services.

**Reminders:** `appointment-service` runs a scheduler
([`AppointmentReminderScheduler`](appointment-service/src/main/java/com/patienttracker/appointment/service/AppointmentReminderScheduler.java))
that finds upcoming appointments not yet reminded, publishes `appointment.reminder`, and marks
`reminder_sent = true` so each is reminded once.

**Why Kafka here?** Notifications are a side effect that must not block or fail the booking
transaction. Publishing an event decouples "appointment changed" from "someone was told,"
lets notification scale independently, and leaves room for more consumers later (SMS, audit,
analytics) without touching the appointment service.

---

## 7. Per-service responsibilities

- **service-registry** — Eureka server. The discovery backbone; the gateway resolves
  `lb://auth-service` etc. through it.
- **api-gateway** — the only public surface. Routes by path
  ([`application.yml`](api-gateway/src/main/resources/application.yml)), validates JWTs, enforces
  a Redis-backed per-IP rate limit on auth routes, applies CORS, and aggregates each service's
  OpenAPI docs into one Swagger UI.
- **auth-service** — identity & tokens: register, login, refresh rotation, logout blacklist,
  user management, password reset (emails a reset token).
- **patient-service** — patient profiles with paging and soft-delete lifecycle.
- **doctor-service** — doctor profiles, the approve/reject workflow, search (name/speciality/
  hospital), and weekly availability slots.
- **case-service** — medical cases plus an append-only version history of every change.
- **appointment-service** — booking, cancel, complete; publishes lifecycle events; runs the
  reminder scheduler.
- **notification-service** — stateless Kafka consumer that turns events into emails.

---

## 8. Configuration & environment

- Every service reads its dependencies from environment variables with localhost defaults, so
  the same jar runs locally or in Docker. The compose file supplies the in-network values
  (`mysql:3308`, `redis`, `kafka:29092`, `service-registry:8761`).
- The **JWT signing secret** is shared by auth-service and the gateway via `APP_JWT_SECRET` —
  both must agree for signature validation to work. The default in the repo is for local dev
  only; supply a real secret in any shared environment.
- **Flyway** owns the schema; `ddl-auto: validate` means a drift between entities and migrations
  is a hard startup failure by design.

---

## 9. Notable trade-offs & things to know

- **Header-based downstream trust** requires that business services are never exposed publicly.
  Treat the gateway as a security boundary.
- **No distributed transactions.** Cross-service consistency (e.g. an appointment referencing a
  real patient/doctor) is not enforced at the DB layer; it relies on the calling flow and could
  be hardened with validation calls or sagas.
- **Email transport** points at `localhost:1025` by default and the stack ships no SMTP server,
  so notifications are logged rather than delivered unless you run one (e.g. MailHog). See
  [RUNNING.md](RUNNING.md#email-notifications).
- **Refresh-token lifetime** is configured in `auth-service` (`refresh-expiration-days`) while
  the stored record's expiry is set in code — keep them consistent if you tune token policy.
