# Technical Deep-Dive

How the Patient Tracker system actually works at the code level: the runtime wiring, the
request and event flows function-by-function, and how the components interconnect.

This complements the two higher-level docs:
- [README.md](README.md) — what the system is.
- [ARCHITECTURE.md](ARCHITECTURE.md) — *why* it's designed this way.
- **This document** — *how* it works mechanically, end to end.

---

## Contents

1. [Component interconnection map](#1-component-interconnection-map)
2. [Discovery & routing: how a request finds a service](#2-discovery--routing-how-a-request-finds-a-service)
3. [The gateway request lifecycle](#3-the-gateway-request-lifecycle)
4. [Authentication subsystem](#4-authentication-subsystem)
5. [Downstream trust & authorization](#5-downstream-trust--authorization)
6. [Anatomy of a downstream service](#6-anatomy-of-a-downstream-service)
7. [Caching subsystem](#7-caching-subsystem)
8. [Event-driven subsystem (Kafka)](#8-event-driven-subsystem-kafka)
9. [Case versioning mechanics](#9-case-versioning-mechanics)
10. [Cross-service data linkage](#10-cross-service-data-linkage)
11. [Configuration resolution & startup ordering](#11-configuration-resolution--startup-ordering)
12. [End-to-end worked example](#12-end-to-end-worked-example)

---

## 1. Component interconnection map

Who talks to what, and over which protocol:

| Component | Talks to | Protocol | Purpose |
|---|---|---|---|
| Client | API Gateway | HTTP/REST | All external traffic |
| API Gateway | Eureka | HTTP | Resolve `lb://<service>` to instances |
| API Gateway | Redis | RESP | JWT blacklist check, rate-limiter buckets |
| API Gateway | business services | HTTP (load-balanced) | Forward routed requests + identity headers |
| Every service | Eureka | HTTP | Register on startup, fetch registry |
| auth-service | MySQL `auth_db` | JDBC | Users, refresh & reset tokens |
| auth-service | Redis | RESP | JWT logout blacklist (StringRedisTemplate) |
| patient/doctor/appointment | MySQL (own schema) | JDBC | Domain data |
| patient/doctor/appointment | Redis | RESP | Entity caches (`@Cacheable`) |
| case-service | MySQL `case_db` | JDBC | Cases + versions (no cache) |
| appointment-service | Kafka | Kafka protocol | Publish lifecycle events |
| notification-service | Kafka | Kafka protocol | Consume lifecycle events |
| notification-service | SMTP | SMTP | Send emails |

**Key principle:** services never call each other synchronously. They are linked only by
(a) the gateway forwarding requests, (b) plain ID references in their data, and (c) Kafka
events. There is no service-to-service REST call in the codebase.

---

## 2. Discovery & routing: how a request finds a service

1. **Registration.** Each service has `@EnableDiscoveryClient` and an
   `eureka.client.service-url.defaultZone` pointing at the registry. On boot it registers its
   name (e.g. `AUTH-SERVICE`) and instance address with Eureka and begins sending heartbeats.
2. **Gateway route table.** `api-gateway/src/main/resources/application.yml` declares routes by
   path predicate, each targeting `uri: lb://<service-id>`:
   ```
   /api/auth/**, /api/users/**          -> lb://auth-service
   /api/patients/**, /api/admin/patients/**   -> lb://patient-service
   /api/doctors/**, /api/doctor-availability/**, /api/admin/doctors/**  -> lb://doctor-service
   /api/cases/**                        -> lb://case-service
   /api/appointments/**                 -> lb://appointment-service
   /api/notifications/**                -> lb://notification-service
   ```
3. **Resolution.** When a request matches a predicate, Spring Cloud Gateway's load balancer
   asks Eureka for instances of that service id and forwards the request to one. The `lb://`
   scheme is what ties routing to discovery — no hostnames are hard-coded.

> A freshly started service can briefly return **503** at the gateway: the gateway is up but
> hasn't yet pulled the new instance from Eureka. This is normal startup lag, not an error.

---

## 3. The gateway request lifecycle

The single most important class is
[`JwtAuthenticationFilter`](api-gateway/src/main/java/com/patienttracker/gateway/filter/JwtAuthenticationFilter.java),
a `GlobalFilter` with `getOrder() == -100` so it runs **before** routing.

```
filter(exchange, chain):
  path = request path
  if path starts with any PUBLIC_PATHS:                # login, register, refresh,
       return chain.filter(exchange)                   # forget/reset-password, /actuator,
                                                        # /swagger-ui, /v3/api-docs, /aggregate
  authHeader = request "Authorization"
  if missing or not "Bearer ...":  -> 401
  token = authHeader.substring(7)
  if !jwtService.isValid(token):   -> 401              # signature/expiry check
  tokenHash = sha256Hex(token)
  redisTemplate.hasKey("jwt:blacklist:" + tokenHash)   # reactive Redis lookup
       └─ if blacklisted -> 401
          else:
             email = jwtService.extractSubject(token)
             role  = jwtService.extractRole(token)      # "role" claim
             mutate request: add headers
                 X-User-Email: <email>
                 X-User-Role:  <role>
             chain.filter(mutated exchange)             # forward downstream
```

Two collaborators:
- [`JwtService`](api-gateway/src/main/java/com/patienttracker/gateway/security/JwtService.java) —
  read-only HMAC verification using the shared `app.jwt.secret`. It only validates and reads
  claims; it never mints tokens.
- `ReactiveStringRedisTemplate` — the blacklist lookup is non-blocking, matching the reactive
  gateway runtime.

`sha256Hex()` here must produce the **same hash** auth-service uses when blacklisting on logout
(SHA-256 → Base64), otherwise a logged-out token would never be found.

Other gateway filters configured in `application.yml`:
- **RequestRateLimiter** on the auth route, keyed by client IP via
  [`RateLimiterConfig.ipKeyResolver`](api-gateway/src/main/java/com/patienttracker/gateway/config/RateLimiterConfig.java),
  backed by Redis (replenishRate 20 / burstCapacity 40).
- **CORS** for the configured front-end origins.
- **OpenAPI aggregation** — `/aggregate/<service>/v3/api-docs` rewrites feed the unified
  Swagger UI.

---

## 4. Authentication subsystem

All token logic lives in auth-service. The token mint is
[`JwtService`](auth-service/src/main/java/com/patienttracker/auth/security/JwtService.java):
- `generateAccessToken(subject, role)` → JWT with subject = email and a `role` claim, expiring
  in `app.jwt.expiration-minutes` (default 30).
- `generateRefreshToken(subject)` → subject-only JWT, expiring in `refresh-expiration-days`.

### 4.1 Registration

```
AuthController.register(dto)                                    POST /api/auth/register
  └─ AuthService.register(dto)
       if users.existsByEmail(email)        -> 409 Conflict
       user = UserAccount{ email, passwordHash = BCrypt.encode(pw), role = ROLE.upper, ACTIVE }
       users.save(user)
       return issueTokens(user)                                # 201 + tokens
```

`issueTokens(user)`:
```
access  = jwtService.generateAccessToken(email, role)
refresh = jwtService.generateRefreshToken(email)
refreshRepo.save(RefreshToken{ subject=email,
                               tokenHash = TokenHash.hash(refresh),   # stored hashed
                               expiresAt = now + 14 days })
return AuthResponseDto(access, refresh, "Bearer")
```

### 4.2 Login

```
AuthController.login(dto)                                       POST /api/auth/login
  └─ AuthService.login(dto)
       authManager.authenticate(UsernamePasswordAuthenticationToken(email, pw))
          └─ DaoAuthenticationProvider
               └─ AppUserDetailsService.loadUserByUsername(email)
                    user = users.findByEmail(email)             # UsernameNotFound -> 401
                    return Spring User{ username, passwordHash,
                                        authorities = ["ROLE_" + role],
                                        locked = user.locked, disabled = !user.isEnabled() }
               └─ BCrypt match(pw, passwordHash)                # BadCredentials -> 401
       user.lastLoginAt = now; users.save(user)
       return issueTokens(user)
```

### 4.3 Refresh (rotation)

```
AuthService.refresh(rawRefreshToken)                            POST /api/auth/refresh
  jwtService.isValid(raw)                       -> else 401
  subject = jwtService.extractSubject(raw)
  user    = users.findByEmail(subject)          -> else 401
  stored  = refreshRepo.findByTokenHash(TokenHash.hash(raw))   -> else 401 (not recognized)
  if stored.revoked || expired                  -> 401
  # ---- rotate ----
  stored.revoked = true
  newAccess  = generateAccessToken(subject, user.role)
  newRefresh = generateRefreshToken(subject)
  stored.replacedBy = TokenHash.hash(newRefresh)               # link old -> new
  refreshRepo.save(stored)
  refreshRepo.save(new RefreshToken for newRefresh)
  return (newAccess, newRefresh)
```
Rotation means a refresh token is single-use; reuse of a revoked token is detectable via the
`replacedBy` chain.

### 4.4 Logout (blacklist)

```
AuthService.logout(bearer)                                     POST /api/auth/logout
  token = bearer.substring(7)
  if !isValid(token) return
  ttlMs = getExpiration(token) - now
  if ttlMs > 0:
     redis.set("jwt:blacklist:" + TokenHash.hash(token), "1", ttlMs, MILLISECONDS)
```
The entry self-expires exactly when the token would have expired anyway, so the blacklist
stays bounded. Both the gateway and auth's own `JwtAuthFilter` consult this key.

### 4.5 Token-hash symmetry

```
TokenHash.hash(raw)            = Base64( SHA-256( raw ) )      # auth-service
gateway JwtAuthenticationFilter.sha256Hex(token) = same       # must match for blacklist hits
```

---

## 5. Downstream trust & authorization

Business services do **not** parse JWTs. Each has a
[`HeaderAuthFilter`](patient-service/src/main/java/com/patienttracker/patient/security/HeaderAuthFilter.java)
(one per service, identical pattern):

```
doFilterInternal(request, ...):
  email = request header "X-User-Email"
  role  = request header "X-User-Role"
  if email and role present:
     auth = UsernamePasswordAuthenticationToken(email, null, ["ROLE_" + role])
     SecurityContextHolder.getContext().setAuthentication(auth)
  chain.doFilter(...)
```

The service's `SecurityConfig` registers this filter, disables CSRF, sets stateless sessions,
permits `/actuator` and Swagger paths, and requires authentication for everything else.
`@EnableMethodSecurity` then activates the `@PreAuthorize` rules on controllers, e.g.:

```
@PreAuthorize("hasRole('ADMIN')")                 # ROLE_ADMIN required
@PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
```

So the **authority** that `hasRole(...)` checks is exactly the `ROLE_<role>` built from the
gateway-supplied `X-User-Role` header. This is why the services must only be reachable through
the gateway — anyone able to hit them directly could set those headers themselves (which is
precisely what the "Direct Services" Postman collection does for debugging).

---

## 6. Anatomy of a downstream service

Every business service follows the same layered shape. Tracing
`GET /api/doctors/{id}`:

```
Gateway ──X-User-*──▶ DoctorController.findById(id)            @PreAuthorize hasAnyRole(...)
                         └─ DoctorService.findById(id)         @Cacheable("doctors", key=#id)
                              └─ DoctorRepository.findByIdAndDeletedFalse(id)   # soft-delete aware
                                   └─ MySQL doctor_db
                              orElseThrow ResponseStatusException(404)
```

- **Controller** — thin; maps HTTP + role rules, delegates to the service.
- **Service** — business logic + cache annotations + `ResponseStatusException` for errors.
- **Repository** — Spring Data JPA; derived queries encode rules like soft-delete
  (`...AndDeletedFalse`) and approval (`...ApprovedTrue...`).
- **Exception handling** — each service's
  [`ApiExceptionHandler`](doctor-service/src/main/java/com/patienttracker/doctor/web/advice/ApiExceptionHandler.java)
  (`@RestControllerAdvice`) turns `ResponseStatusException` into its status and bean-validation
  failures into a 400 listing each bad field, producing a consistent `{"error": ...}` body.

Soft-delete lifecycle (patient/doctor): `softDelete` sets `deleted=true` (hidden from normal
finders), `restore` uses the plain `findById` to reach a hidden row and clears the flag, and
`hardDelete` physically removes it. Because the public list endpoints filter out deleted rows,
each service also exposes an admin-only **list-including-deleted** endpoint
(`GET /api/admin/patients`, `GET /api/admin/doctors`) so an administrator can see soft-deleted
records in order to restore or permanently purge them.

---

## 7. Caching subsystem

patient, doctor, and appointment services cache read-heavy lookups in Redis.

- **Reads** are annotated `@Cacheable(value="<name>", key="#id")` — first call hits the DB and
  stores the result; subsequent calls return from Redis.
- **Writes** evict: a targeted mutation uses `@CacheEvict(value, key="#id")`; a create uses
  `@CacheEvict(value, allEntries=true)` because it changes list/search results, not just one key.

The serializer is configured in each service's `RedisConfig.jsonRedisSerializer()`:
```
ObjectMapper:
   registerModule(JavaTimeModule)                       # serialize LocalDateTime fields
   disable(WRITE_DATES_AS_TIMESTAMPS)                   # ISO-8601, not epoch
   activateDefaultTyping(LaissezFaire, NON_FINAL, PROPERTY)   # keep @class so reads
                                                              # deserialize back to the entity
GenericJackson2JsonRedisSerializer(mapper)
```
The `JavaTimeModule` is essential: entities carry `LocalDateTime` (`createdAt`, `apptTime`, …),
and without it the cache `put` throws while serializing. Default typing preserves the concrete
type so a cache hit returns a `Doctor`, not a generic map.

Cache names / keys: `doctors`(#id), `patients`(#id), `appointments`(#id),
`doctor-availability`(#doctorId). TTLs differ per service (60/30/15 min).

---

## 8. Event-driven subsystem (Kafka)

### 8.1 Producer side (appointment-service)

[`KafkaConfig`](appointment-service/src/main/java/com/patienttracker/appointment/config/KafkaConfig.java)
creates four topics on startup (`appointment.created|cancelled|completed|reminder`, 3
partitions each) and a durable `KafkaTemplate` (`acks=all`, retries=3, no type headers).

Lifecycle methods in
[`AppointmentService`](appointment-service/src/main/java/com/patienttracker/appointment/service/AppointmentService.java)
are `@Transactional` and publish **after** the DB save:

```
create(dto)  @Transactional @CacheEvict(allEntries)
  appt = repo.save(Appointment{ ...ids, apptTime, status=SCHEDULED })
  eventProducer.publishCreated(appt)            # only published because save succeeded
  return appt

cancel(id)   guard: status != COMPLETED  else 400 ; status=CANCELLED ; publishCancelled
complete(id) guard: status != CANCELLED  else 400 ; status=COMPLETED ; publishCompleted
```

[`AppointmentEventProducer`](appointment-service/src/main/java/com/patienttracker/appointment/kafka/AppointmentEventProducer.java)
builds an `AppointmentEvent` record (eventType, ids, apptTime, status, occurredAt) and sends it
**keyed by appointment id** so all events for one appointment land on the same partition and
stay ordered. The send is fire-and-forget (logged on completion) so it never blocks the caller.

### 8.2 Reminder scheduler

[`AppointmentReminderScheduler`](appointment-service/src/main/java/com/patienttracker/appointment/service/AppointmentReminderScheduler.java):
```
@Scheduled(fixedDelay = app.reminder.check-interval-ms, default 1h) @Transactional
sendDueReminders():
  window = now .. now + leadHours (default 24h)
  due = repo.findByStatusAndReminderSentFalseAndApptTimeBetween(SCHEDULED, now, window)
  for each appt: eventProducer.publishReminder(appt); appt.reminderSent = true
  repo.saveAll(due)                              # flag flip => reminded exactly once
```

### 8.3 Consumer side (notification-service)

[`KafkaConfig`](notification-service/src/main/java/com/patienttracker/notification/config/KafkaConfig.java)
builds a `JsonDeserializer<AppointmentEvent>` (always deserializes to its own copy of the
record) and a listener container with `concurrency=3`.

[`AppointmentEventConsumer`](notification-service/src/main/java/com/patienttracker/notification/kafka/AppointmentEventConsumer.java)
has four `@KafkaListener` methods (group `notification-service`, `auto-offset-reset=earliest`),
each dispatching to
[`NotificationService`](notification-service/src/main/java/com/patienttracker/notification/service/NotificationService.java),
which composes emails and sends them via `JavaMailSender`. Send failures are caught and logged
so a bad mail server can't stall or endlessly retry event processing.

### 8.4 End-to-end booking sequence

```
Client      Gateway     appointment-svc      Kafka            notification-svc     SMTP
  │  POST /api/appointments │                  │                    │               │
  │────────▶│  (JWT ok, +headers)              │                    │               │
  │         │────────▶ create() @Transactional │                    │               │
  │         │            save -> appointment_db│                    │               │
  │         │            publishCreated ───────▶ appointment.created │               │
  │◀────────│◀──────── 201 {appointment}       │                    │               │
  │         │                                  │── onAppointmentCreated ▶            │
  │         │                                  │     notifyAppointmentCreated        │
  │         │                                  │            sendEmail ──────────────▶│
```

The client gets its `201` immediately; the email happens asynchronously afterwards.

---

## 9. Case versioning mechanics

[`MedicalCaseService`](case-service/src/main/java/com/patienttracker/caseservice/service/MedicalCaseService.java)
create/update are `@Transactional` and snapshot in the same transaction:

```
create(dto): mc = repo.save(MedicalCase{...ids, fields, status=OPEN}); versionService.snapshot(mc)
update(id,dto): mc = findById; apply non-null fields; repo.save; versionService.snapshot(mc)
changeStatus(id, status): NOT snapshotted (status isn't clinical content)
```

[`MedicalCaseVersionService.snapshot`](case-service/src/main/java/com/patienttracker/caseservice/service/MedicalCaseVersionService.java):
```
next = versionRepo.findMaxVersionByCaseId(mc.id).map(v -> v+1).orElse(1)
versionRepo.save(MedicalCaseVersion{ medicalCase=mc, version=next,
                                     diagnosis/symptoms/medicines = current })
getHistory(caseId) = findByMedicalCase_IdOrderByVersionDesc   # newest first
```
Because the case row and its version row commit together, the history can never diverge from
the case. Versions are append-only (the entity stamps `updatedAt` only on persist).

---

## 10. Cross-service data linkage

Relationships that cross service boundaries are stored as **plain IDs**, never JPA foreign keys:

- `medical_cases.patient_id`, `medical_cases.doctor_id`
- `appointments.case_id / patient_id / doctor_id`
- `users.doctor_id` / `users.patient_id` (links a login to its profile)

A login is tied to a profile via
`PATCH /api/users/me/link-profile` → `UserService.linkProfile`, which sets `doctorId`/`patientId`
on the `UserAccount`. There is **no** distributed transaction or referential integrity across
services: e.g. booking an appointment trusts that the supplied `patientId`/`doctorId` exist.
This keeps services decoupled; the trade-off (application-level consistency) is noted in
[ARCHITECTURE.md](ARCHITECTURE.md).

Within a single service, real associations are used — e.g. `DoctorAvailability` `@ManyToOne`
`Doctor`, and `MedicalCaseVersion` `@ManyToOne` `MedicalCase` — because those live in the same
schema.

---

## 11. Configuration resolution & startup ordering

- **Externalized config.** Every service reads dependencies from environment variables with
  localhost defaults, e.g.
  `SPRING_DATASOURCE_URL: ${SPRING_DATASOURCE_URL:jdbc:mysql://localhost:3306/...}`. Running
  locally uses the default; under Compose the environment provides in-network values
  (`mysql:3306`, `redis`, `kafka:29092`, `service-registry:8761`). The same jar runs in both.
- **Shared secret.** `APP_JWT_SECRET` must be identical for the gateway and auth-service or
  signature verification at the gateway fails. The default in the repo is for local dev only.
- **Schema control.** `ddl-auto: validate` + Flyway: each service runs its
  `db/migration/V*.sql` on startup and validates the entities against the result. A
  drift = a hard startup failure (by design). `init-db.sql` pre-creates the per-service schemas
  in the MySQL container.
- **Startup ordering.** `docker-compose.yml` health checks gate startup: MySQL, Redis, Kafka,
  and service-registry must be healthy before the business services start (`condition:
  service_healthy`). The gateway/notification depend on registry + Kafka. This is why the
  business services are the last to come up.

---

## 12. End-to-end worked example

A complete clinical scenario and the components each step touches:

| # | Action (via gateway) | Services & infra involved |
|---|---|---|
| 1 | Admin registers, logs in | auth → MySQL `auth_db`, refresh token stored hashed |
| 2 | Admin creates a doctor, approves it | gateway → doctor-svc → MySQL `doctor_db`; cache evicted |
| 3 | Admin creates a patient | gateway → patient-svc → MySQL `patient_db` |
| 4 | A doctor user logs in, links profile, posts availability | auth (login), auth (link-profile), doctor-svc (availability, `@ManyToOne` Doctor) |
| 5 | Doctor creates a medical case | case-svc → MySQL `case_db`; version #1 snapshotted in same tx |
| 6 | Doctor updates the case | case-svc; version #2 snapshotted |
| 7 | Patient books an appointment | appointment-svc save → **Kafka `appointment.created`** → notification-svc → email |
| 8 | Scheduler fires (hourly) | appointment-svc finds due SCHEDULED appts → **`appointment.reminder`** → notification-svc |
| 9 | Doctor completes the appointment | appointment-svc status=COMPLETED → **`appointment.completed`** → notification-svc |
| 10 | Admin views case history | case-svc returns versions newest-first |

At every authenticated step: the gateway verifies the JWT once, checks the Redis blacklist,
and injects `X-User-Email`/`X-User-Role`; the target service's `HeaderAuthFilter` rebuilds the
`Authentication` and `@PreAuthorize` enforces the role. No service ever calls another over
REST — they are linked only through the gateway, shared IDs, and Kafka events.

---

*For request payloads and a runnable walkthrough, see the [Postman collections](postman/) and
the [seed script](sample-data/). For build/run details and troubleshooting, see
[RUNNING.md](RUNNING.md).*
