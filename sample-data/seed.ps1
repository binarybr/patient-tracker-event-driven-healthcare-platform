<#
  seed.ps1 - Populate the Patient Tracker with realistic demo data.

  Runs entirely through the API gateway (http://localhost:8080), exactly as a real
  client would. It bootstraps an ADMIN, then creates doctors, patients, medical cases,
  appointments, doctor availability, and sample DOCTOR/PATIENT logins.

  Usage:
      .\sample-data\seed.ps1
      .\sample-data\seed.ps1 -BaseUrl http://localhost:8080

  Idempotency: re-registering an existing email returns 409; the script falls back to
  login, so it is safe to re-run. Profile records (patients/doctors/cases/appointments)
  are NOT de-duplicated - re-running creates fresh copies.
#>
param(
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"

# --- helpers ------------------------------------------------------------------
function Register-OrLogin {
    param([string]$Email, [string]$Password, [string]$Role)
    $body = @{ email = $Email; password = $Password; role = $Role } | ConvertTo-Json
    try {
        $r = Invoke-RestMethod -Uri "$BaseUrl/api/auth/register" -Method Post -ContentType "application/json" -Body $body
        Write-Host "  registered $Email ($Role)" -ForegroundColor Green
        return $r.accessToken
    } catch {
        # Already exists (409) or other - fall back to login
        $loginBody = @{ email = $Email; password = $Password } | ConvertTo-Json
        $r = Invoke-RestMethod -Uri "$BaseUrl/api/auth/login" -Method Post -ContentType "application/json" -Body $loginBody
        Write-Host "  logged in $Email ($Role)" -ForegroundColor DarkGreen
        return $r.accessToken
    }
}

function Invoke-Api {
    param([string]$Method, [string]$Path, [string]$Token, $Body)
    $headers = @{ Authorization = "Bearer $Token" }
    $reqArgs = @{ Uri = "$BaseUrl$Path"; Method = $Method; Headers = $headers }
    if ($null -ne $Body) {
        $reqArgs.ContentType = "application/json"
        $reqArgs.Body = ($Body | ConvertTo-Json -Depth 6)
    }
    return Invoke-RestMethod @reqArgs
}

Write-Host "`nSeeding Patient Tracker via $BaseUrl`n" -ForegroundColor Cyan

# --- 1. Bootstrap admin -------------------------------------------------------
Write-Host "[1/7] Admin account"
$adminToken = Register-OrLogin -Email "admin@hospital.local" -Password "Admin@12345" -Role "ADMIN"

# --- 2. Doctors ---------------------------------------------------------------
Write-Host "[2/7] Doctors"
$doctorSeed = @(
    @{ name = "Dr. Asha Menon";  speciality = "Cardiology";  hospital = "City General";   address = "12 MG Road, Bengaluru";      phone = "+91-90000-11111"; gender = "FEMALE" },
    @{ name = "Dr. Rahul Verma"; speciality = "Orthopedics"; hospital = "City General";   address = "44 Residency Rd, Bengaluru"; phone = "+91-90000-22222"; gender = "MALE" },
    @{ name = "Dr. Neha Kapoor"; speciality = "Dermatology"; hospital = "Sunrise Clinic"; address = "9 Brigade Rd, Bengaluru";    phone = "+91-90000-33333"; gender = "FEMALE" }
)
$doctorIds = @()
foreach ($d in $doctorSeed) {
    $created = Invoke-Api -Method Post -Path "/api/doctors" -Token $adminToken -Body $d
    $doctorIds += $created.id
    Invoke-Api -Method Patch -Path "/api/admin/doctors/$($created.id)/approve" -Token $adminToken | Out-Null
    Write-Host ("  #{0} {1} ({2}) - approved" -f $created.id, $d.name, $d.speciality)
}

# --- 3. Patients --------------------------------------------------------------
Write-Host "[3/7] Patients"
$patientSeed = @(
    @{ name = "Ramesh Iyer";  dateOfBirth = "1978-03-14"; address = "21 Lake View, Bengaluru";  phone = "+91-98800-11111"; gender = "MALE" },
    @{ name = "Sara Thomas";  dateOfBirth = "1990-11-02"; address = "7 Hill Road, Bengaluru";   phone = "+91-98800-22222"; gender = "FEMALE" },
    @{ name = "Imran Sheikh"; dateOfBirth = "1985-07-23"; address = "3 Park Street, Bengaluru"; phone = "+91-98800-33333"; gender = "MALE" },
    @{ name = "Divya Nair";   dateOfBirth = "2001-01-30"; address = "88 Church St, Bengaluru";  phone = "+91-98800-44444"; gender = "FEMALE" }
)
$patientIds = @()
foreach ($p in $patientSeed) {
    $created = Invoke-Api -Method Post -Path "/api/patients" -Token $adminToken -Body $p
    $patientIds += $created.id
    Write-Host ("  #{0} {1}" -f $created.id, $p.name)
}

# --- 4. Medical cases ---------------------------------------------------------
Write-Host "[4/7] Medical cases"
$caseSeed = @(
    @{ patientId = $patientIds[0]; doctorId = $doctorIds[0]; title = "Hypertension follow-up"; diagnosis = "Stage 1 hypertension"; symptoms = "Headaches, elevated BP";    medicines = "Amlodipine 5mg OD" },
    @{ patientId = $patientIds[1]; doctorId = $doctorIds[2]; title = "Skin rash";               diagnosis = "Contact dermatitis";  symptoms = "Itching, redness on forearm"; medicines = "Topical hydrocortisone" },
    @{ patientId = $patientIds[2]; doctorId = $doctorIds[1]; title = "Knee pain";               diagnosis = "Mild osteoarthritis"; symptoms = "Pain on climbing stairs";    medicines = "Ibuprofen 400mg PRN" }
)
$caseIds = @()
foreach ($c in $caseSeed) {
    $created = Invoke-Api -Method Post -Path "/api/cases" -Token $adminToken -Body $c
    $caseIds += $created.id
    Write-Host ("  #{0} {1} (patient {2}, doctor {3})" -f $created.id, $c.title, $c.patientId, $c.doctorId)
}

# --- 5. Appointments (triggers Kafka events -> notification-service) ----------
Write-Host "[5/7] Appointments"
$base = (Get-Date).Date.AddDays(2).AddHours(10)   # day-after-tomorrow 10:00 local
$apptSeed = @(
    @{ caseId = $caseIds[0]; patientId = $patientIds[0]; doctorId = $doctorIds[0]; apptTime = $base.ToString("yyyy-MM-ddTHH:mm:ss") },
    @{ caseId = $caseIds[1]; patientId = $patientIds[1]; doctorId = $doctorIds[2]; apptTime = $base.AddDays(1).ToString("yyyy-MM-ddTHH:mm:ss") },
    @{ caseId = $caseIds[2]; patientId = $patientIds[2]; doctorId = $doctorIds[1]; apptTime = $base.AddDays(2).AddHours(4).ToString("yyyy-MM-ddTHH:mm:ss") }
)
foreach ($a in $apptSeed) {
    $created = Invoke-Api -Method Post -Path "/api/appointments" -Token $adminToken -Body $a
    Write-Host ("  #{0} case {1} @ {2}" -f $created.id, $a.caseId, $a.apptTime)
}

# --- 6. A doctor login + availability -----------------------------------------
Write-Host "[6/7] Doctor login + availability"
$docToken = Register-OrLogin -Email "asha.menon@hospital.local" -Password "Doctor@12345" -Role "DOCTOR"
# Link the login to doctor profile #1 so /me flows resolve
try { Invoke-Api -Method Patch -Path "/api/users/me/link-profile" -Token $docToken -Body @{ doctorId = $doctorIds[0] } | Out-Null } catch {}
$availSeed = @(
    @{ doctorId = $doctorIds[0]; dayOfWeek = "MONDAY";    startTime = "09:00:00"; endTime = "12:00:00" },
    @{ doctorId = $doctorIds[0]; dayOfWeek = "WEDNESDAY"; startTime = "14:00:00"; endTime = "17:00:00" }
)
foreach ($s in $availSeed) {
    try {
        Invoke-Api -Method Post -Path "/api/doctor-availability" -Token $docToken -Body $s | Out-Null
        Write-Host ("  {0} {1}-{2} for doctor {3}" -f $s.dayOfWeek, $s.startTime, $s.endTime, $s.doctorId)
    } catch { Write-Host "  (availability skipped: $($_.Exception.Message))" -ForegroundColor Yellow }
}

# --- 7. A patient login linked to patient profile -----------------------------
Write-Host "[7/7] Patient login"
$patToken = Register-OrLogin -Email "ramesh.iyer@patient.local" -Password "Patient@12345" -Role "PATIENT"
try { Invoke-Api -Method Patch -Path "/api/users/me/link-profile" -Token $patToken -Body @{ patientId = $patientIds[0] } | Out-Null } catch {}

# --- summary ------------------------------------------------------------------
Write-Host "`nDone. Demo accounts (password shown):" -ForegroundColor Cyan
Write-Host "  ADMIN    admin@hospital.local        / Admin@12345"
Write-Host "  DOCTOR   asha.menon@hospital.local   / Doctor@12345   (profile doctor #$($doctorIds[0]))"
Write-Host "  PATIENT  ramesh.iyer@patient.local   / Patient@12345  (profile patient #$($patientIds[0]))"
Write-Host "`nDoctor IDs:  $($doctorIds -join ', ')"
Write-Host "Patient IDs: $($patientIds -join ', ')"
Write-Host "Case IDs:    $($caseIds -join ', ')"
Write-Host "`nTail notifications:  docker compose logs -f notification-service" -ForegroundColor DarkCyan
