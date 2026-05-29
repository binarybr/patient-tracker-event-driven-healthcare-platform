# Sample / Test Data

Tools to populate a running stack with a realistic demo dataset and to exercise the API.

| File | Use it for |
|---|---|
| [`seed.ps1`](seed.ps1) | One command to create admin + doctors + patients + cases + appointments + logins |
| [`requests.http`](requests.http) | Step-through API collection for the IntelliJ HTTP client (or VS Code REST Client) |

Both drive the **gateway** at `http://localhost:8080` — the same path a real client takes —
so they double as an end-to-end smoke test of routing, auth, and the Kafka → notification flow.

---

## Prerequisites

The stack must be **up and healthy** first (see [../RUNNING.md](../RUNNING.md)):

```powershell
docker compose up -d --build
```

Confirm all six business services are `UP` at http://localhost:8761 before seeding.

---

## Option 1 — Seed script (fastest)

From the project root:

```powershell
.\sample-data\seed.ps1
```

or against a custom gateway URL:

```powershell
.\sample-data\seed.ps1 -BaseUrl http://localhost:8080
```

It is **safe to re-run**: existing logins fall back to login instead of failing. (Profile
records like patients/cases are not de-duplicated, so re-running adds more of them.)

### What it creates

- **1 admin** — `admin@hospital.local`
- **3 doctors** (Cardiology, Orthopedics, Dermatology), all **approved**
- **4 patients**
- **3 medical cases** linking patients to doctors
- **3 appointments** in the near future — each publishes an `appointment.created` event
- **Weekly availability** for the first doctor
- **A DOCTOR login and a PATIENT login**, each linked to its profile

### Demo accounts

| Role | Email | Password |
|---|---|---|
| ADMIN | `admin@hospital.local` | `Admin@12345` |
| DOCTOR | `asha.menon@hospital.local` | `Doctor@12345` |
| PATIENT | `ramesh.iyer@patient.local` | `Patient@12345` |

The script prints the generated doctor / patient / case IDs at the end so you can plug them
into further requests.

### See the notifications fire

Booking appointments emits Kafka events that `notification-service` consumes:

```powershell
docker compose logs -f notification-service
```

You'll see `[NOTIFICATION] Appointment CREATED ...` lines. (Actual email delivery needs a local
SMTP server on port 1025 — see [../RUNNING.md](../RUNNING.md#email-notifications). Without one
the attempts are logged, which is enough to verify the event pipeline.)

You can also watch the raw events in **Kafka UI** at http://localhost:8090 under topics
`appointment.created`, `appointment.cancelled`, `appointment.completed`, `appointment.reminder`.

---

## Option 2 — IntelliJ HTTP client

Open [`requests.http`](requests.http) in IntelliJ and click the green ▶ gutter arrow next to a
request. Run them **top to bottom**:

1. **Register** (first time) or **Login** — stores `accessToken` / `refreshToken` in client
   globals automatically.
2. Create a doctor → approve → create a patient → create a case → book an appointment. Each
   response's `id` is captured into a global (`doctorId`, `patientId`, `caseId`, …) and reused
   by later requests, so the chain just works.
3. The doctor-availability section logs in as a DOCTOR user (create it with `seed.ps1` first, or
   register one) and posts slots.

The response-handler scripts (the `> {% ... %}` blocks) are what capture tokens and IDs between
requests — no manual copy/paste needed.

---

## Resetting

To start from an empty database:

```powershell
docker compose down -v      # wipes MySQL + Redis volumes
docker compose up -d --build
.\sample-data\seed.ps1
```

---

## Notes & gotchas

- **No admin exists out of the box.** The seed/HTTP register step bootstraps one by registering
  with role `ADMIN` (the register endpoint accepts any role). This is intended for local/demo
  use — in a real deployment you'd restrict role assignment.
- **`apptTime` must be a valid future `LocalDateTime`** in `yyyy-MM-ddTHH:mm:ss` form. The seed
  script computes near-future times for you; in `requests.http` edit the literal if the sample
  date has passed.
- **Access tokens expire in ~30 minutes.** If requests start returning `401`, re-run the Login
  request (or `/api/auth/refresh`).
- Everything targets the gateway on `:8080`. Hitting a service's own port directly bypasses the
  gateway and the identity headers, so role-protected endpoints will reject you.
