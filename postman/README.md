# Postman Collections

Two collections for testing the Patient Tracker platform.

| File | Use it for |
|---|---|
| `PatientTracker-Gateway.postman_collection.json` | **Primary** — end-to-end testing through the API gateway (`:8080`) with real JWT auth, organized by domain. |
| `PatientTracker-DirectServices.postman_collection.json` | Debugging individual services on their own ports, health checks, Eureka, and Swagger. |

## Import

In Postman: **Import** → drop both `*.json` files. Each collection ships with its own
variables (URLs, demo credentials), so no separate environment file is required — though you can
promote the variables to a Postman Environment if you want to switch between local/remote.

## Prerequisites

The stack must be running and seeded (see [../RUNNING.md](../RUNNING.md) and
[../sample-data/](../sample-data/)):

```powershell
docker compose up -d --build
.\sample-data\seed.ps1
```

## Gateway collection — how the chaining works

Run the requests roughly top-to-bottom; they pass state through collection variables via test
scripts, so you rarely need to copy/paste anything:

1. **Auth → Register Admin** (first run) or **Auth → Login (Admin)** — stores `accessToken` and
   `refreshToken`. The collection sends `accessToken` as a Bearer token on every other request.
2. **Doctors → Create Doctor** stores `doctorId`; **Admin: Approve Doctor** then approves it.
3. **Patients → Create Patient** stores `patientId`.
4. **Cases → Create Case** (uses `patientId` + `doctorId`) stores `caseId`.
5. **Appointments → Book Appointment** (uses `caseId`/`patientId`/`doctorId`) stores
   `appointmentId`; a pre-request script fills `apptTime` with a near-future timestamp.
6. **Doctor Availability → Create Availability** needs a DOCTOR token — run
   **Auth → Login (Doctor)** first (stores `doctorToken`); that one request uses it instead of
   the admin token.

Role rules are enforced by the services, so e.g. creating a patient as a non-admin returns 403 —
that's expected. Booking an appointment publishes a Kafka event; watch it land with
`docker compose logs -f notification-service`.

### Variables you may want to change
`gatewayUrl` (default `http://localhost:8080`) and the demo credentials
(`adminEmail`/`adminPassword`, etc.) — all under the collection's **Variables** tab.

## Direct Services collection — note on auth

These requests bypass the gateway, so there is no JWT validation downstream. The business
services trust the `X-User-Email` / `X-User-Role` headers the gateway normally injects, so the
sample requests set those headers manually (defaults: `admin@hospital.local` / `ADMIN`, under
the collection Variables). Change `userRole` to `DOCTOR` or `PATIENT` to test role behavior.
Health, Eureka, and Swagger endpoints are public and need no headers.

> Reminder: exposing these service ports publicly would bypass authentication entirely. Keep
> them on a private network outside local development.

## Running headless (optional)

With [newman](https://github.com/postmanlabs/newman):

```powershell
npm install -g newman
newman run postman/PatientTracker-Gateway.postman_collection.json
```
