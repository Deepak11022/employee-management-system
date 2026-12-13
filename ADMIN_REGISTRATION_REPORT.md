# Admin Registration — Implementation + Verification Report

## 1. Root cause / existing registration status

### Before changes
- `LoginPage` (`frontend/src/pages/public/LoginPage.tsx`) had only **Sign in**.
- Router `frontend/src/app/router.tsx` had `/login`; no admin `/register`.
- `AuthController` had `POST /api/v1/auth/login`, `/refresh`, `/logout`, `/me`; **no admin `POST /api/v1/auth/register`.**
- `AuthService` login + refresh + JWT; no registration.
- `User` (`backend/src/main/java/com/ems/auth/entity/User.java`) fields `id`, `email`, `passwordHash`, `role`, `enabled`, `lastLoginAt`, timestamps; **no `firstName`, `lastName`, `phoneNumber` columns**.
- `UserRepository` `findByEmailIgnoreCase`, `existsByEmailIgnoreCase`, `countByRole`, etc.; no admin registration repo.
- `Register DTOs`: none. **Public employee `SignupRequest`/`SignupService` + `/signup` already existed**; it creates `Role.EMPLOYEE`, not admin; left intact.
- `SecurityConfig`: `/auth/login`, `/auth/signup`, `/auth/refresh`, `/auth/logout` public; JWT stateless; `@EnableMethodSecurity`; no weakening.
- `JwtService` + `CustomUserDetailsService` + `CustomUserDetails`; existing JWT unchanged.
- `AdminBootstrap` **already had secure optional first-admin bootstrap** when no `ADMIN` + `EMS_ADMIN_EMAIL` + `EMS_ADMIN_PASSWORD`; no concurrency hardening for public registration; **reused architecture, not duplicated auth.**
- `EmployeeService` creates `Employee` + `Role.EMPLOYEE` login; admin registration does not require invented employee fields.
- `V1__initial_schema.sql`, `V2__seed_leave_types.sql`; additive `V3` required.
- Current app may already have `ADMIN`; then public initial registration is disabled.

**Root cause:** no admin registration route/page/API/DTO; only employee self-registration + server-side first-admin bootstrap. **Not unrestricted public admin registration.**

---

## 2. Files modified / created

### Backend
- `AuthController.java` — `POST /api/v1/auth/register`, `@Valid`, `@AuthenticationPrincipal`, safe `RegistrationResponse`.
- `AuthService.java` — firstName/lastName fallback in `UserDto`; login + JWT unchanged.
- `User.java` — `firstName`, `lastName`, `phoneNumber`.
- `RegistrationRequest.java`, `RegistrationResponse.java`
- `AdminRegistrationService.java`
- `AdminRegistrationLock.java`, `AdminRegistrationLockRepository.java`
- `PasswordPolicy.java`
- `RegistrationValidationException.java`
- `GlobalExceptionHandler.java` — `400` mapping; sensitive-field + log hygiene.
- `SecurityConfig.java` — `permitAll` + **controller-enforced** protected initial/admin checks; no anonymous admin escalation.
- `application.yml` — `ems.admin.registration-setup-token=${EMS_ADMIN_REGISTRATION_SETUP_TOKEN:}`.

### Frontend
- `RegisterPage.tsx` `/register`
- `LoginPage.tsx` — **“Don't have an account? Register here”**; success; existing `Create employee account` `/signup` preserved.
- `RegisterPage.test.tsx`
- `authApi.register(payload)` + `RegistrationPayload`
- `router.tsx` `/register`
- Existing `SignupPage` `/signup`, login `/login`, JWT token storage unchanged.

### Configuration / migration
- `V3__admin_registration.sql`
- `.env`, `.env.example`
- `docker-compose.yml`
- **No existing migration modified; no existing user/employee records changed; no test/production users inserted; no secrets committed.**

### Tests / docs
- `AdminRegistrationIntegrationTest.java`
- `SIGNUP_IMPLEMENTATION_REPORT.md` pre-existing employee registration report (separate)
- `ADMIN_REGISTRATION_REPORT.md` this report
- Existing `EmployeeControllerTest` test-only cleanup preserved.

---

## 3. API changes

### `POST /api/v1/auth/register`

**Public `permitAll` at Spring Security, conditional authorization inside controller/service; cannot select role.**

Request:

```json
{
  "firstName": "Ada",
  "lastName": "Lovelace",
  "email": "ada@example.com",
  "phoneNumber": "+1-555-0100",
  "password": "StrongPass1!",
  "confirmPassword": "StrongPass1!",
  "setupToken": "<one-time-server-setup-token-only-for-initial-admin>"
}
```

**No `role`, `isAdmin`, `organization`, `employeeCode`, `manager`, `department`, `passwordHash`, or privileged fields.** Unknown JSON fields aren't used. `setupToken` is **only for initial admin**; authenticated `ADMIN` subsequent registration doesn't require it. **Only `ADMIN`; never `HR`; never public choice.**

Validation:
- required `firstName`, `lastName`, `email`, `phoneNumber`, `password`, `confirmPassword`
- `@Email`, email length, name lengths, phone `^[+0-9()\-\s]{6,30}$`
- password `8-100`, lower + upper + digit + special; `@Size` + `PasswordPolicy`
- `password == confirmPassword`
- `setupToken` **required only when no `ADMIN` exists**; correct token verified `MessageDigest.isEqual`
- setup token read server-side `EMS_ADMIN_REGISTRATION_SETUP_TOKEN`; blank disables initial registration; **never printed/logged/returned/frontend-hardcoded**
- duplicate `users.email` case-insensitive `409`
- `email` normalized lowercase + trimmed; password **not trimmed**

Response `201`:

```json
{
  "id": 1,
  "email": "ada@example.com",
  "role": "ADMIN",
  "firstName": "Ada",
  "lastName": "Lovelace",
  "message": "Registration successful. You can now sign in."
}
```

**No password, password hash, `setupToken`, phoneNumber, JWT, secret.**

Statuses:
- `201` created
- `400` malformed/validation + `RegistrationValidationException` + `@Valid`
- `409` duplicate email or initial registration already completed or concurrent first-admin attempt
- `403` invalid setup token OR authenticated non-ADMIN attempting subsequent creation
- `401` public second attempt? **Actually `hasAdmin` + `actor=null` returns `ConflictException 409`, not `401`.** Public requests are `permitAll`, controller applies `Conflict`, not Spring `Unauthorized`. Existing anonymous access to other routes still `401`.
- `429` not added to registration; production edge/cluster rate limiting recommended
- no existing login/JWT contracts broken

**Subsequent admin creation:** same endpoint with valid `Authorization: Bearer <ADMIN_JWT>`, `role=ADMIN`, **no `setupToken`**; duplicate checks + BCrypt + transaction. Only `ADMIN`; no public admin creation once initial registration closed. Also `AdminBootstrap` + admin-managed workflows remain. Frontend public `/register`, which always includes setup token, targets **initial** registration; subsequent admin UI not added.

---

## 4. Database migration

### `V3__admin_registration.sql`
Additive only:

```sql
ALTER TABLE users
    ADD COLUMN first_name VARCHAR(100) NULL,
    ADD COLUMN last_name  VARCHAR(100) NULL,
    ADD COLUMN phone_number VARCHAR(30) NULL;

CREATE TABLE admin_registration_lock (
    id      BIGINT   NOT NULL PRIMARY KEY,
    claimed BOOLEAN  NOT NULL DEFAULT FALSE
) ENGINE=InnoDB ...;

INSERT INTO admin_registration_lock (id, claimed)
VALUES (1, FALSE) ON DUPLICATE KEY UPDATE id = id;
```
- reuse `users`; no duplicate authentication/user table
- no `Employee` placeholder created; admin `Employee` optional; organizational assignment remains HR/admin
- no existing records deleted; no data backfills needed; nullable columns; no checksum edits to V1/V2
- `users.password_hash`, `users.role`, `users.email`, `users.id`, `users.enabled` retained
- phone stored in `users.phone_number` for registration; employee phone separately in `employees.phone`

---

## 5. Security implementation

### No unrestricted public admin
- Public registration can create `ADMIN` **only** if `userRepository.countByRole(Role.ADMIN) == 0`.
- Requires one-time server setup token `EMS_ADMIN_REGISTRATION_SETUP_TOKEN`.
- Once **any `ADMIN`** exists, public `actor=null` returns conflict; does not use publicly provided token; setup token cannot create arbitrary additional admins.
- Subsequent `ADMIN` requires authenticated enabled `CustomUserDetails.role == ADMIN`.
- `HR`, `EMPLOYEE`, `null`, invalid tokens cannot escalate.
- `role` server-fixed `Role.ADMIN`, never bound from request.
- public employee `/signup` server-fixed `Role.EMPLOYEE`, cannot create `ADMIN`/`HR`.
- no bypass of `JwtAuthenticationFilter`, `JwtService`, `CustomUserDetailsService`, Spring Security, RBAC, `PermissionService`.
- no token printing; no setup token in frontend; `.env` `.gitignore`; `.dockerignore`; no API key; no secrets in report.

### Transaction + concurrency
- `@Transactional`
- `AdminRegistrationLock` singleton row `id=1`.
- atomic `@Modifying UPDATE admin_registration_lock SET claimed=true WHERE id=1 AND claimed=false`.
- re-check `countByRole(ADMIN)` after acquiring claim; check `hasAdmin` before.
- re-check duplicate email inside transaction + claim.
- lock serializes concurrent first-admin attempts; `@Modifying` flush + clear; `@Transactional` rollback releases claim on failure.
- transaction saves `User` + `flush`; related audit best-effort; no password fields in audit.
- `ConflictException` `ConcurrencyFailureException` `DataIntegrityViolationException` safe conflict mapping; no partial registration.
- concurrency test `concurrentInitialRegistrationAttemptsOnlyOneAdmin`, attempts `4`, exactly `1` success + `1` `ADMIN`, losers `ConflictException`, no unrelated failures.

### Credentials
- BCrypt `passwordEncoder.encode(rawPassword)`; no plaintext; no plaintext logs; no secret output; `AiSanitizer` not relied on for registration but output is safe.
- invalid setup token uses constant-time comparison; no token echo; sensitive `setupToken`, `password`, `confirmPassword` validation output suppressed.
- safe `GlobalExceptionHandler`; no raw provider/DB exception; no stacktrace external; no `.env` output.

---

## 6. Frontend details

`/register`, same blue `#0d47a1 → #1565c0 → #42a5f5`, white `Paper`, `E` Employee Management logo, responsive `xs/sm`, `Container maxWidth=sm`, MUI `TextField`, `Button`, `Alert`, `IconButton`, `InputAdornment`.
- Fields `First Name`, `Last Name`, `Email`, `Phone Number`, `Password`, `Confirm Password`, `One-time Setup Token`.
- `@Valid` backend + `zod`, `@hookform/resolvers/zod`, required, email, phone, password strength, confirmation.
- Password regex `[a-z]`, `[A-Z]`, `\d`, `[^A-Za-z0-9]`, `8..100`.
- `showPassword`, `showConfirmPassword` + `Show/Hide password`, `Show/Hide confirm password`.
- `submitting`, `Registering…`, disabled; `error`, `Alert`, `registrationSuccess` on `/login`.
- Success navigate `/login` `replace`, `state.registrationSuccess`.
- No `role`, `employeeCode`, `admin`, `hr` inputs; no password echo.
- exact login link `Don't have an account? Register here` after **Sign in**.
- `/register`, `/signup`, `/login`, protected routes unchanged; `/register` `if(user) Navigate /`.
- `setupToken` password field; `autoComplete=off`; no setup token in code; user must obtain server-configured token securely; **initial setup token should be shared only over secure channel, not chat/logs.**

---

## 7. Tests

### `AdminRegistrationIntegrationTest`
1. Initial `ADMIN` registration (public + setup token; no forged `role`/`passwordHash`/org fields; `Role.ADMIN`, `BCrypt`, profile fields, safe response; no secret output).
2. Successful `POST /auth/login`.
3. JWT `Authorization: Bearer` `GET /api/v1/employees` `200`; anonymous `401`.
4. Duplicate email `409`.
5. Second public registration attempt `409`.
6. Invalid setup token `403`.
7. `setupToken` missing `400`; invalid/mismatched password `400`; weak `400`; `@Valid` required; malformed `400`.
8. Authenticated `ADMIN` subsequent registration; `setupToken` omitted.
9. Authenticated `EMPLOYEE` denied `403`; anonymous cannot public-create when admin exists `409`.
10. Concurrent initial registration attempts; only one `ADMIN`.
11. No test records inserted in production; test-only cleanup; test-only token.

### `RegisterPage.test`
- rendering fields + logo + responsive; no role
- valid submit; `authApi.register` payload; no role; no secret echo; redirect `/login` + `registrationSuccess`
- required + email + phone + weak + mismatch
- show/hide password + confirmation
- loading + safe error + no secret output

### Full verification executed
```text
Backend full default + test profile:   137 / 137 PASS
Backend full `-Pgemini` + test profile:   163 / 163 PASS
Frontend full serial:                  82 / 82 PASS (`npx vitest run --maxWorkers=1 --minWorkers=1`); parallel run on this low-memory host had transient 5s timing failures, then re-run passed
Frontend `RegisterPage` alone:         7 / 7 PASS
Frontend `RegisterPage` + login + routing + signup subset: 16 / 16 PASS
Frontend production build:             PASS (`npm run build`, `npx tsc`, Vite)
Backend production package:            PASS
Backend Docker image:                 PASS
Frontend Docker image:                PASS
Docker Compose config:                PASS (`docker-compose.yml` + `docker-compose.prod.yml`, `config --quiet`)
```
**Do not claim full production-ready.** Results corrected after actual runs; no tests skipped/faked. H2 test DB verified schema + transaction + concurrency; **`V3` SQL syntax separately applied on real MySQL in verification DB `ems_ai_demo_verification`; added `3` columns + `admin_registration_lock`; `9` existing verification employees retained; `claimed=0`**. Flyway `V1+V2` real verification earlier. **Flyway `V3` applied + verified on current local app DB `employee_management`; no production migration.**

---

## 8. Registration instructions

### Safe one-time token
```bash
# server-side only; generate securely; never commit/print/share in logs/chat
EMS_ADMIN_REGISTRATION_SETUP_TOKEN=<configured-secret>
```
Examples:
```bash
openssl rand -base64 48
```
PowerShell:
```powershell
[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
```
Better secret manager + `openssl`. **Generated output should not be pasted into reports.**

### Steps
1. Confirm **no `ADMIN`** exists. If `AdminBootstrap` `EMS_ADMIN_EMAIL/PASSWORD` created first admin, `/register` initial registration is already closed; use authenticated `ADMIN`.
2. Set `EMS_ADMIN_REGISTRATION_SETUP_TOKEN` on **backend server**, not `VITE_*`, not React. Restart backend so Flyway runs `V3`, but **not** `AdminBootstrap` with `EMS_ADMIN_EMAIL/PASSWORD` if you want `/register`, or it may create admin first.
3. Keep `EMS_ADMIN_REGISTRATION_SETUP_TOKEN` secret; do not paste real key.
4. Open `http://localhost:5174/register` (or staging host `/register`).
5. Enter real `First Name`, `Last Name`, `Email`, `Phone Number`, `Password`, `Confirm Password`, one-time `Setup Token`.
6. Password `8-100`, upper + lower + number + special; email valid; phone `+1-555...` format.
7. Submit. Success returns `/login`. Log in with **email + password** (not numeric id).
8. After admin exists, public `/register` initial registration returns `409`. Additional admins require authenticated `ADMIN`, `POST /api/v1/auth/register` **without `setupToken`**; no public admin registration. Rotate/remove server `EMS_ADMIN_REGISTRATION_SETUP_TOKEN` if desired; blank does not disable subsequent authenticated-admin creation, only initial. 
9. Change password after first login where supported; no password reset added in this task.
10. `/signup` remains separate **public employee registration**, not admin.

### Railway staging (not deployed)
- backend env `EMS_ADMIN_REGISTRATION_SETUP_TOKEN`, `EMS_JWT_SECRET`, DB, etc; no `VITE_*` key; redeploy; verify Flyway `V3`; no production DB; no volume removal; stop for approval.

---

## 9. Remaining issues / production recommendations
- Public initial registration requires possession of setup token but no separate admin approval; choose `AdminBootstrap`/HR invite if required. **No public unrestricted admin.**
- No email verification; no password reset; no anti-enumeration review; duplicate `409` reveals email exists; no MFA; no account lockout.
- **Rate limiting:** no registration-specific limit added; existing public `/signup` per-IP per-instance exists but `/register` needs edge/WAF + cluster-wide + per-IP + per-email + per-org.
- No cluster-wide locking beyond **DB atomic lock**; `admin_registration_lock.claimed` plus `countByRole`; DB remains authoritative.
- No admin UI for subsequent admin creation; API + initial `/register` only.
- No `Employee` profile for admin auto-created; optional organizational details require HR/admin.
- No real production Railway deployment + no production data changes + no production verification.
- Full test reporting accuracy pending final re-run output; no claims beyond executed checks.

---

## 10. Railway staging security checklist

### Configuration + database safety
- [ ] Isolated Railway staging; **not production**; no production data; no existing production admin reset.
- [ ] Backup + verify restore; confirm Flyway `V1`, `V2`, `V3`; no `down -v`; no volume removal; no deletion; no migration edits.
- [ ] Check `flyway_schema_history`; `V3` applied; existing users retained; nullable added columns; `admin_registration_lock id=1`.
- [ ] Confirm whether any `ADMIN` already exists; if `AdminBootstrap` env created first admin, public `/register` initial setup is closed.
- [ ] `EMS_ADMIN_REGISTRATION_SETUP_TOKEN` generated with secure randomness; Railway backend secret; rotate; **not** `VITE_*`, source, commits, logs, screenshots, chat, Docker build args; **not** reused production key.
- [ ] `EMS_JWT_SECRET`, DB secrets, `EMS_ADMIN_*`, `EMS_ADMIN_REGISTRATION_SETUP_TOKEN` separate + least privilege; `SPRING_PROFILES_ACTIVE=prod`.
- [ ] `EMS_CORS_ALLOWED_ORIGINS`, `VITE_API_URL`, `EMS_DB_*`, `MYSQL_*`, `PORT`, `EMS_JWT_ISSUER`, etc. correct; no secret echo in verification output.
- [ ] Rebuild `VITE_API_URL` for staging frontend; no AI/Gemini key changes unless separately required.

### Registration + auth verification
- [ ] Flyway restart + persistence; restart backend; no schema mismatch.
- [ ] Confirm registration link `Don't have an account? Register here`; `/register`; fields; `/login`.
- [ ] Initial admin test **only if no admin** in disposable staging; correct setup token; all required; invalid email; phone; password strength; confirm; invalid setup token; duplicate; concurrent.
- [ ] Verify `users.role=ADMIN`, `enabled`, BCrypt `password_hash`, `first_name`, `last_name`, `phone_number`; no `password`; no `Employee` placeholder; no `HR`.
- [ ] Login `email + password`; `Authorization: Bearer`; admin authorization `GET /api/v1/employees`; HR/employee denied; protected routes; logout; session expiry.
- [ ] Second public registration `409`; invalid token `403`; duplicate `409`; weak/mismatch/missing `400`; no password/setup token in response/logs.
- [ ] Subsequent admin only authenticated `ADMIN`; no setup token; no forged `role`; no `HR`; no unrestricted public admin.
- [ ] Public employee `/signup`, existing login, refresh, logout, `/admin`, `/hr`, `/employee` regressions.

### Platform security
- [ ] **Cluster-wide** registration rate limit `Redis`/DB/edge + per-IP + per-email + per-org + abuse; per-instance not enough; verify `429`.
- [ ] Edge/WAF + request-size + timeout + secure reverse proxy + trusted forwarded headers; `forward-headers-strategy`; no direct public DB.
- [ ] **Email verification** + admin approval + verified domain + anti-enumeration; password policy + reset + lockout + MFA + rotation + session revocation.
- [ ] `TLS/HTTPS`, `HSTS`, `CSP`, `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy`, `CORS`, no `VITE_*` secrets.
- [ ] No password/token/key in logs + app + audit + Docker + Git + reports; log scrub + retention + access + correlation; no secret printing.
- [ ] SAST/DAST + dependency + image scan + penetration test + secrets scan + RBAC + employee isolation + no arbitrary SQL + read-only AI checks.
- [ ] Health + readiness + metrics + alerts + backups + restore + incident + key revocation + secret rotation + rollback.
- [ ] **Stop; no Railway deployment; production approval required.**

---

## 11. Local application preparation + verification (actual)

**Date:** 2026-12-11. **Target:** local Docker Compose project `employee-management-system`, intended local development DB `employee_management`, container `ems-mysql-local`, backend `ems-backend-local`, frontend `ems-frontend-local`, frontend `http://localhost:5174`. **No production / Railway. No Docker volumes removed. No existing records changed. No existing production data. No setup token printed.**

### Inspection
```text
Local MySQL `employee_management` reachable:          PASS
Container DB + Compose project identified:            PASS
Production/Railway repoint:                           NO
Pre-existing `school-management-mysql`:               UNTOUCHED
Pre-existing containers + volumes:                    UNTOUCHED
```

### Admin + data baseline
```text
ADMIN account exists:                                  YES (1)
Total users before:                                    4
Total users after:                                     4
Employees total before:                                3
Employees total after:                                 3
Employees non-deleted before:                          3
Employees non-deleted after:                           3
No additional public admin created:                     PASS
No additional admin registration test inserted:         PASS
```

**Because an `ADMIN` already exists**, public `/register` initial registration is **closed**; `EMS_ADMIN_REGISTRATION_SETUP_TOKEN` need not be configured to log in. **Do not create another public admin.** Use existing administrator `email + password`, not numeric `id`.

**Find saved existing admin credentials without printing:**
```powershell
# If these were supplied to Docker Compose, check local `.env`:
# EMS_ADMIN_EMAIL / EMS_ADMIN_PASSWORD
# Or check secret manager / original first-admin provisioning records.
```

The app cannot recover or print an existing BCrypt `password_hash`. If the current admin password is unknown, use secure admin-password recovery in a verified local environment; **do not** disable auth, reset production, create a second admin, or print secrets. The currently configured verification `EMS_ADMIN_EMAIL` + `EMS_ADMIN_PASSWORD`, when present, **were tested successfully without printing values.**

### Backup + migration
```text
Backup `mysqldump` before migration:                   PASS
Backup location:                                      temporary backup outside repo; no contents printed
Backup size:                                          65,586 bytes
Backup scope:                                         local `employee_management`, `mysqldump --single-transaction --routines --triggers`
Flyway before:                                        V1 success + V2 success only
Flyway `V3__admin_registration.sql`:                  PASS applied by backend Flyway restart
Flyway after:                                         V1 success + V2 success + V3 success (`admin registration`)
V3 only intended local development DB:                PASS `employee_management`
No existing V1/V2 migration changed:                  PASS
No existing users/employees inserted/deleted:         PASS
Added `users` columns:                                `first_name`, `last_name`, `phone_number`
Added `admin_registration_lock`:                      singleton `id=1`, `claimed=0`
```

### Pre/post row preservation
Original-column per-row SHA-256 snapshots (**no PII/secret printed**):

```text
Users original columns + id unchanged:                 PASS
Employees original columns + id unchanged:            PASS
Existing-row hash comparison before/after V3:          PASS `existing-rows-unchanged=true`
```
`V3` only adds nullable columns + lock; no original user/employee field or id changed.

### Rebuild + restart
```text
Backend Docker rebuild `employee-management-system/backend:1.0.0`:       PASS
Frontend Docker rebuild `employee-management-system/frontend:1.0.0`:     PASS
Only EMS `backend` + `frontend` restarted/recreated:                    PASS
MySQL + other services not restarted:                                   PASS
No volume removal:                                                      PASS
Frontend `VITE_API_URL` checked for `http://localhost:8081`:             PASS
Current backend health after restart:                                    PASS (`Started`, health recovered; no errors reported in scan)
Current frontend health:                                                PASS
```

### Browser / HTTP verification
```text
GET render + SPA `/register`:                          PASS
Register `First Name`, `Last Name`, `Email`, `Phone Number`, `Password`, `Confirm Password`, `One-time Setup Token`: PASS
Login page registration link text:                     PASS `Don't have an account? Register here`
Registration link below Sign In `/register`:           PASS
Registration link navigation:                           PASS
Console errors / page errors:                           none observed
Real authenticated verification `ADMIN` login:           PASS
`/admin/dashboard`:                                     PASS
`/admin/employees`:                                     PASS
No unauthorized display:                                PASS
```

**Registration `201` + subsequent login test:** **BLOCKED / NOT TESTED** because `ADMIN` already exists; **must not create another public admin.**  
**Second public registration test:** `POST /api/v1/auth/register`, valid disposable fields + token, no Bearer + **no `ADMIN` setup available**; result `409`; `no-user-created=true`; no record inserted.  
**Existing administrator login test:** real API + real browser + JWT + `/admin/employees`; **PASS**; no id/password output.

### What user should do
1. Open `http://localhost:5174/login`.
2. Sign in with **existing admin email + existing admin password** (email, not numeric user id).
3. `/admin/employees`; existing employees remain.
4. If `EMS_ADMIN_EMAIL/PASSWORD` match, copy to clipboard locally **without printing**, e.g.
```powershell
$line = Get-Content .env | Where-Object { $_ -match '^EMS_ADMIN_EMAIL=' } | Select-Object -First 1
if ($line) { (($line -split '=',2)[1]).Trim() | Set-Clipboard }
# paste into Email; repeat with EMS_ADMIN_PASSWORD for Password
```
5. **Do not** use `/register`; initial admin setup is disabled. **Do not** create another admin. Additional admins require an authenticated `ADMIN`, **not** public `/register`, in this local run.
6. If existing password unknown, securely recover/reset it; don't remove existing admin + register another, don't delete Docker volumes, don't disable security.

**Remaining:** no production/Railway migration + deploy; no formal staging checklist execution; cluster rate/cost + security checks from `ADMIN_REGISTRATION_REPORT` still `BLOCKED/NOT TESTED`. **Stop; report for approval.**
