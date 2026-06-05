# Interview Prep — Patient Tracker (Backend)

Talking points and Q&A for backend / system-design interviews, grounded in the actual
implementation. Pair this with [ARCHITECTURE.md](ARCHITECTURE.md) (the *why*) and
[TECHNICAL.md](TECHNICAL.md) (the *how*).

---

## 90-second project pitch

> Use this as the opener when an interviewer says "walk me through a project." ~220 words /
> ~90 seconds. Speak it; don't recite. Pause after the architecture sentence to let them steer.

"I built **Patient Tracker**, a backend platform for a hospital that manages users, patients,
doctors, medical cases, and appointments. I designed it as **eight Spring Boot microservices**
on Java 21 — split by business domain, each owning its **own database schema** — behind a single
**Spring Cloud Gateway**, with Eureka for service discovery.

The decision I'm most proud of is the **security model**: rather than every service validating
JWTs, the gateway verifies the token **once** at the edge, checks a Redis revocation list for
logout, and forwards a trusted identity to downstream services, which enforce role-based access.
That keeps auth in one place — the trade-off being that the services must stay behind the gateway,
which I'd enforce with mTLS in production.

For anything that's a **side effect** — like notifications — I went **event-driven with Kafka**:
booking an appointment publishes an event that an independent, stateless notification service
consumes, so notifications never block or fail the booking. Events are keyed by appointment id for
ordering, and reminders are idempotent via a database flag.

The hardest part was debugging cross-cutting issues — for instance, a missing `-parameters`
compiler flag silently broke path-variable binding across *every* service. If I extended it, I'd
add a transactional outbox for reliable eventing and distributed tracing."

---

## Technical depth call-outs

Lead with these — the "I can go deep on this" list:

- **Microservices decomposition** — 8 services split by business capability, **schema-per-service**, no shared tables, no synchronous service-to-service calls.
- **Edge authentication** — JWT verified once at the gateway; trusted identity headers forwarded downstream; per-endpoint RBAC via `@PreAuthorize`.
- **Token security** — short-lived access tokens, **refresh-token rotation with reuse detection**, TTL-bounded Redis logout blacklist, hashed token storage.
- **Event-driven design** — Kafka topics for appointment lifecycle, entity-keyed for ordering, independent stateless consumer; side effects decoupled from the transaction.
- **Idempotency** — reminder scheduler delivers once via a DB flag + windowed query; understanding of at-least-once vs exactly-once.
- **Caching** — Redis `@Cacheable`/`@CacheEvict`, eviction correctness across mutations, JSON serialization pitfalls (type info + JSR-310).
- **Data consistency without distributed transactions** — cross-service references as plain IDs; where consistency is/ isn't guaranteed and how I'd harden it (saga/outbox).
- **Schema management** — Flyway migrations + JPA `validate`; schema/entity drift is a hard startup failure by design.
- **Operability** — Docker Compose with health-gated startup ordering, multi-stage image builds, nginx-served SPA with reverse-proxied API.
- **Debugging depth** — three cross-cutting bugs I root-caused and fixed end-to-end (below).

---

## Q&A

### Architecture & decomposition

**Q: Why microservices instead of a monolith here?**
To decouple concerns that change and scale at different rates — e.g., auth can be hardened and
redeployed without touching appointment logic, and the notification workload scales on event
volume independent of request traffic. The trade-off is operational complexity (discovery,
network calls, distributed data), which is justified when services have genuinely distinct
lifecycles. For a small team I'd be honest that a modular monolith is often the better start.

**Q: How did you decide service boundaries?**
By business capability / aggregate: identity (auth), patient, doctor, case, appointment, and a
reactive notification service. Each owns one aggregate and its data. The test I used: a boundary
is right if a change to one domain rarely forces a change in another and each service can own its
schema.

**Q: How do services communicate?**
Three ways, deliberately: (1) the gateway forwards client requests, (2) data references other
domains by **plain ID** (no cross-service joins), and (3) **Kafka events** for side effects.
There are **no synchronous service-to-service REST calls** — that avoids tight coupling and
cascading latency/failures.

### API gateway & authentication

**Q: Walk me through what happens on an authenticated request.**
The client sends `Authorization: Bearer <jwt>` to the gateway. A global filter (order −100, before
routing) checks public-path bypass, verifies the JWT signature, checks a Redis blacklist (logout),
then extracts subject+role and injects `X-User-Email`/`X-User-Role` headers before forwarding via
`lb://<service>`. Downstream, a `HeaderAuthFilter` builds the Spring Security `Authentication` from
those headers and `@PreAuthorize` enforces the role.

**Q: Why trust headers downstream instead of validating the JWT in each service?**
The token is verified once at the single public boundary, so internal services don't duplicate
crypto/parsing and don't all need the signing secret. The hard requirement is that services are
**not publicly reachable** — only the gateway is — otherwise a caller could forge the headers.
In production I'd enforce that with network policy / mTLS between gateway and services.

**Q: What's the risk of that model and how would you mitigate it?**
If a service port is exposed, header spoofing bypasses auth. Mitigations: private network/service
mesh, mTLS, or signing the forwarded identity (e.g., a short-lived internal token the services
verify). I'd pick mesh-level mTLS for least app-code change.

**Q: How does logout work with stateless JWTs?**
You can't "delete" a stateless token, so logout writes the token's hash to Redis
(`jwt:blacklist:<hash>`) with a TTL equal to its remaining lifetime. The gateway checks that key on
every request. TTL-bounding keeps the blacklist size proportional to active-but-revoked tokens, and
the entry self-expires exactly when the token would anyway.

**Q: Refresh tokens — how do you prevent reuse?**
**Rotation**: each refresh revokes the presented token and issues a new pair, linking old→new via
`replaced_by`. Only the hash is stored. If a revoked token is presented again, that's a detectable
reuse signal (token theft), which you can act on by revoking the whole chain.

### Data & consistency

**Q: You have no foreign keys across services. How do you keep data consistent?**
Within a service, real JPA associations and transactions. Across services, references are plain IDs
and there's **no distributed transaction** — consistency is the application's responsibility. Today
booking trusts that the patient/doctor IDs exist. To harden it I'd use the **outbox pattern** or a
**saga**: e.g., validate via an event/command and compensate on failure, accepting eventual
consistency.

**Q: Appointment booking writes to the DB and publishes a Kafka event — what if the publish fails after the commit?**
That's the dual-write problem. Currently publish is fire-and-forget after `save`, so a broker
outage could drop an event (the booking still succeeds, which is the right priority). The correct
fix is the **transactional outbox**: write the event to an `outbox` table in the same DB
transaction, then a relay (or Debezium CDC) publishes it to Kafka — guaranteeing the event iff the
row committed.

**Q: Why schema-per-service?**
So a service fully owns its data and can evolve its schema independently — no other service can
couple to its tables. It's what makes the services independently deployable. The cost is no cross-
service joins and no DB-level referential integrity, which pushes those concerns into the app/event
layer.

### Caching

**Q: Where and how do you cache?**
Read-heavy single-entity lookups (`findById`) in patient/doctor/appointment services use Redis via
`@Cacheable`. Writes evict: a mutation evicts the single key (`@CacheEvict(key=#id)`), while a
create evicts all entries (`allEntries=true`) because it changes list/search results too.

**Q: You hit a serialization bug with caching — what was it?**
The cache used `GenericJackson2JsonRedisSerializer` with a default `ObjectMapper` that had no
JSR-310 module, so serializing entities with `LocalDateTime` threw on cache `put`. Worse, the
failure surfaced as a 403 (it broke inside the method-security/serialization path). Fix: register
`JavaTimeModule`, disable `WRITE_DATES_AS_TIMESTAMPS`, and **keep default typing** (`NON_FINAL`)
so cache hits deserialize back to the concrete entity type rather than a `LinkedHashMap`.

**Q: How do you avoid stale cache?**
Eviction tied to writes (per-key for updates, all-entries for creates), plus TTLs per service
(15–60 min). For a read-mostly domain that's adequate; for hotter data I'd consider write-through or
shorter TTLs and measure hit-rate.

### Messaging / event-driven

**Q: Why Kafka for notifications?**
Notifications are a side effect that must not block or fail the booking transaction. Publishing an
event decouples "appointment changed" from "someone was told," lets the notifier scale on event
volume, and leaves room for more consumers (SMS, audit, analytics) with zero changes to the
producer.

**Q: What ordering guarantees do you get, and how?**
Kafka orders within a partition. I **key events by appointment id**, so all events for one
appointment land on the same partition and are processed in order. Cross-appointment ordering isn't
guaranteed, which is fine — they're independent.

**Q: What delivery semantics does the consumer have?**
At-least-once: the consumer group commits offsets and `auto-offset-reset=earliest`; there's no
dedup, so a redelivery could re-send an email. For true once-only user-facing effects you'd add an
idempotency key / processed-event table. I made the **reminder** path once-only at the *producer*
side instead (below).

**Q: How are reminders idempotent?**
The scheduler queries SCHEDULED appointments in a lead-time window **with `reminderSent=false`**,
publishes a reminder, and sets `reminderSent=true` in the same transaction. So each appointment is
reminded exactly once regardless of how often the job runs.

**Q: A consumer throws while sending email — what happens?**
The send is wrapped in try/catch and logged; the listener still commits. That prevents a bad mail
server from stalling the partition or causing infinite redelivery. The trade-off is a dropped
notification on failure; a production system would route failures to a **dead-letter topic** with
retry/backoff.

### Reliability & failure modes

**Q: A downstream service is briefly unavailable — what does the client see?**
The gateway returns 503 until Eureka has the instance / the service is healthy (e.g., right after
startup). I'd add gateway-level retries for idempotent GETs and a circuit breaker (Resilience4j) to
fail fast and shed load rather than pile up requests.

**Q: How do you handle startup ordering?**
Compose health checks gate it: MySQL, Redis, Kafka, and the registry must be healthy before
business services start (`depends_on: condition: service_healthy`). Services also tolerate the
registry not being instantly available via Eureka client retries.

**Q: What happens if Redis is down?**
Gateway blacklist checks and caching degrade. Caching is fail-safe-ish (a cache miss just hits the
DB), but the blacklist check failing-open vs failing-closed is a real decision — failing closed is
safer for security. I'd make that explicit and monitored.

### Build, deploy, ops

**Q: How is it deployed?**
Docker Compose: each service is a multi-stage-friendly image (the Dockerfiles copy a pre-built jar,
so `mvn package` runs first), MySQL/Redis/Kafka as containers, health-gated ordering. The React UI
is a separate stack (nginx serving the SPA, reverse-proxying `/api`), with an optional single-run
service to launch both together.

**Q: How would you take this to production / scale it?**
Kubernetes with HPA per service; externalized config + real secrets (Vault); the outbox pattern for
reliable events; observability (structured logs, Prometheus metrics, OpenTelemetry tracing across
the gateway→service→Kafka path); a managed DB per service; and a CDN for the SPA. I'd load-test to
find the first bottleneck (likely the gateway or MySQL connections) before scaling blindly.

### Debugging war stories (great for "tell me about a hard bug")

**Q: Tell me about a tricky bug you debugged.**
After wiring everything up, every endpoint with a path variable returned **403**, but creates
worked. The 403 was misleading — the real error in the service logs was
`IllegalArgumentException: Name for argument of type [Long] not specified ... ensure the compiler
uses '-parameters'`. Root cause: the project uses the Spring Boot **BOM** instead of
`spring-boot-starter-parent`, so it didn't inherit Boot's default `-parameters` compiler flag;
without parameter names, Spring couldn't bind `@PathVariable Long id`, and method security
surfaced the failure as a 403. Fix: add `<parameters>true</parameters>` to the compiler plugin and
rebuild all modules. Lesson: read the *actual* exception, not just the HTTP status, and understand
what your parent POM gives you for free.

**Q: Any others?**
Two more: (1) The gateway 404'd on `/api/admin/**` because the route predicates only listed
`/api/patients/**` and `/api/doctors/**` — admin sub-paths matched no route; fixed the predicates.
(2) The Redis `LocalDateTime` serialization bug above. All three only surfaced under real
end-to-end exercise (a seed script), which is why I built that script — unit-level checks wouldn't
have caught cross-cutting wiring issues.

### Trade-offs & "what would you change"

**Q: What would you do differently?**
Add the transactional outbox for reliable eventing; introduce distributed tracing from day one (the
header-trust flow is hard to debug without it); replace the dev-default JWT secret with managed
secrets; and add contract tests between the gateway and services since the header contract is
implicit. I'd also reconsider whether all 8 services earn their keep or whether a couple should
merge.

**Q: Where's the single point of failure?**
The gateway (all traffic) and Eureka (discovery). I'd run multiple gateway replicas behind a load
balancer and a multi-node Eureka (or move to a platform-native discovery like Kubernetes DNS).

### Rapid-fire fundamentals

- **Access vs refresh token?** Access is short-lived and sent on every request; refresh is
  longer-lived, stored hashed, used only to mint new access tokens, and rotated on use.
- **Why hash stored tokens?** A DB/Redis leak then exposes no usable credentials.
- **`@Transactional` on create-case — why?** It saves the case and writes a version snapshot
  atomically, so history can't diverge from the case.
- **Idempotent HTTP methods you rely on?** GETs (safe to retry); PATCH cancel/complete guarded by
  state checks so repeats are safe-ish; POST booking is not idempotent (would need an idempotency
  key to make it so).
- **Eureka's role?** Service registry; the gateway resolves `lb://service-id` to live instances and
  load-balances, so no hostnames are hard-coded.
