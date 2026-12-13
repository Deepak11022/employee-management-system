# Final Local Verification & Staging Readiness Review

**Review date:** 2026-12-09
**Project:** `C:\Users\DELL\employee-management-system`
**Scope:** Final **local verification + staging-readiness review**, not production deployment
**Result:** **Verified with documented findings; corrections limited to Docker healthchecks + one non-failing frontend console warning; no application business-logic rewrites**
**Production status:** **Not ready for unconditional production release; staging evaluation ready.** No production deployment performed; explicit approval and production hardening still required.

---

## 1. What was inspected

- Existing **backend**: 103 Java source files; modules `auth`, `employee`, `department`, `attendance`, `leave`, `dashboard`, `reports`, `notification`, `ai`, `security`, `common`, `config`; Controller → Service → Repository; DTO boundaries; JWT/refresh-token security; RBAC; `@Transactional`; centralized exception handling; Flyway migrations; tests.
- Existing **frontend**: React 18 + Vite + TypeScript + MUI + React Router + Axios + React Hook Form + Zod + Recharts; protected/role routes; reusable components; Admin / HR / Employee pages; API services; 18 automated tests; production build.
- Existing **database**: MySQL 8; `users`, `employees`, `departments`, `attendance`, `leave_types`, `leave_requests`, `refresh_tokens`, `notifications`, `audit_logs`; `V1__initial_schema.sql`; `V2__seed_leave_types.sql`; Flyway.
- Existing **Docker**: backend + frontend multi-stage `Dockerfile`; frontend `Dockerfile.dev`; `docker-compose.yml`; `docker-compose.dev.yml`; `docker-compose.prod.yml`; `.env.example`; healthchecks; restart policy; persistent volume; internal network; `.dockerignore`; no committed secrets.
- Existing **documentation**: `README.md`, `ARCHITECTURE.md`, `DEVELOPMENT_PROGRESS.md`, `docs/ER_DIAGRAM.md`, `docs/API.md`, `docs/DEPLOYMENT.md`, plus this report.

### Changes made during final review (minimal; no working business logic altered)

1. `frontend/Dockerfile`: frontend healthcheck `localhost` → `127.0.0.1`.
2. `docker-compose.yml`: frontend healthcheck `localhost` → `127.0.0.1`.
3. `docker-compose.dev.yml`: add correct **Vite** healthcheck on `127.0.0.1:5173` (base nginx check is not valid in development).
4. `frontend/src/pages/employee/ApplyLeavePage.tsx`: bind existing `watch('leaveTypeId') || ''` as MUI `value`; resolves non-failing out-of-range `undefined` console warning. Validation, API, navigation, and other behavior unchanged.

**Why the Docker healthcheck finding occurred:** nginx serves correctly, but inside Alpine `localhost` can resolve to IPv6 `::1` first while nginx listens on IPv4. `wget http://localhost/` fails; `wget http://127.0.0.1/` succeeds. Container healthchecks failed even though external requests returned HTTP 200. After correction, **all three verification containers reported healthy**.

No existing project application functionality was rewritten, no secrets were added, no data was removed, and no production configuration was enabled.

---

## 2. Verification environment

- **Isolated Docker Compose project:** `ems-final-verification`
- **Fresh temporary volume:** `ems-final-verification_ems_mysql_data`
- **Isolated verification DB:** `ems_final_verification`
- **Separate containers:** `ems-final-verification-mysql`, `ems-final-verification-backend`, `ems-final-verification-frontend`
- **Separate local ports** (non-conflicting): MySQL `3310`, backend `18081`, frontend `5174`
- **Fresh test records:** created only inside the isolated verification DB to test real workflows; **not fake data used to hide errors**; **nothing inserted into existing/production data**; **no existing data deleted**.
- **Existing services/data:** local MySQL, school-management containers, existing `ems-mysql` test container, existing processes on ports `3306/3307/3308/8080/8081`, and existing repository files were not modified or removed; existing DB contents were not touched.
- **Secrets:** generated/read only in process or temporary verification files outside the repository; **no passwords, JWTs, refresh tokens, API keys, or secret values are printed in this report**; no `.env` created in project; no secrets committed.
- **Application version:** backend `1.0.0`; frontend `1.0.0`; Java `21.0.13.1`; Spring Boot `3.5.7`; Maven `3.9.9`; Node `26.14.0`; MySQL `8.0`; Docker Compose.

At the end of verification, **only `ems-final-verification-*` containers were stopped**. Temporary volumes/data remain untouched for review; no removal was performed.

---

## 3. Automated test execution (actual runs)

### Backend — JUnit 5 + Mockito + Spring Boot Test + H2 repository tests

```text
mvn test -Dspring.profiles.active=test
Tests run: 85, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS / exit 0
```

Run **again after final Docker review changes**. Coverage includes:

- service unit tests; controller tests; repository tests; security tests; validation tests; integration tests
- employee create/update/search/filter/pagination/sort; duplicate email/code; invalid input; soft-delete
- department CRUD; head; members; stats; duplicate; safe delete + reassignment
- attendance check-in/check-out; duplicate per date; invalid check-out before check-in; check-out after check-in; invalid admin times; PRESENT/ABSENT/HALF_DAY/LEAVE; working hours; monthly; scope; transactions; **16 attendance tests**
- leave apply; approve; reject; cancel; pending-only; invalid dates; overlap incl. boundary; no self-approval; not-pending; insufficient balance; unpaid; transactional checks; attendance sync; balance; rejected/cancelled non-blocking; **16 leave workflow tests**
- JWT valid / invalid / **expired** / tampered / wrong-issuer / wrong-secret / disabled-user; refresh rotation; revocation; logout; invalid login; RBAC; admin / HR / employee; employee data isolation
- database constraints; conflict; transaction handling; API exception mapping; invalid request; notifications; dashboards; reports; AI provider disabled + restricted checks

**Builds**
```text
mvn package -DskipTests       BUILD SUCCESS (also during final review)
mvn -Pgemini test-compile     BUILD SUCCESS (optional Spring AI Gemini profile; no live API key test)
```

### Frontend — Vitest + Testing Library

```text
npm test
Test files: 6 passed (6)
Tests:      18 passed (18)
exit 0
```

Re-run **again after final console-warning correction**. Also re-run the one affected form test separately. No `MUI:` warnings in final form-test output.

```text
npm run build
npx tsc -p tsconfig.json --noEmit + vite build
BUILD SUCCESS / exit 0
```

Only known build warning: **Vite chunk-size warning** (some chunks > 500 kB); non-failing; production optimization item (route-level code splitting) in Remaining Production Requirements. Node `ExperimentalWarning: localStorage...`, React Router future-flag warnings, and test-runner formatting warnings in test output do not affect test success; **real browser verification separately checked console errors**.

### Docker Compose

```text
docker compose                         config --quiet   PASS
docker compose + docker-compose.dev    config --quiet   PASS
docker compose + docker-compose.prod   config --quiet   PASS
```

### Docker image builds (actually executed)

```text
docker build backend       BUILD SUCCESS
docker build frontend      BUILD SUCCESS
```

Isolated verification images `ems-final-verification-backend`, `ems-final-verification-frontend` also **built**; multi-stage backend + frontend images `ems-backend-test`, `ems-frontend-test` built earlier. **No production registry push.**

---

## 4. Complete application verification through Docker Compose

### 4.1 Containers

At verification time, **all required containers were `running`, `healthy`, restart policy `unless-stopped`.** Containers were stopped after verification.

| Service | Container | Required ports (isolated) | Healthcheck | Persistence |
|---|---|---:|---|---|
| MySQL 8 | `ems-final-verification-mysql` | `3310→3306` | `mysqladmin ping` root auth; healthy | persistent named volume `ems_mysql_data`, project-scoped `ems-final-verification_ems_mysql_data` |
| Backend | `ems-final-verification-backend` | `18081→8080` | `/actuator/health`; healthy | state in MySQL; no local app state required |
| Frontend | `ems-final-verification-frontend` | `5174→80` | `GET /` on `127.0.0.1`; healthy | static built assets in image |

**`frontend` depends on `backend` healthy; `backend` depends on `mysql` healthy.** Internal Docker network `ems-network`. `restart: unless-stopped`. Production override removes public DB / backend exposure and publishes frontend on loopback. Dev override mounts source + uses Vite + correct healthcheck.

### 4.2 MySQL connectivity + Flyway

**Actual verification:**

```text
mysqladmin ping                              HEALTHY
JDBC connectivity from Spring Boot          Hikari connection ADDED / started
Database                                    ems_final_verification
MySQL                                       8.0

Flyway validated 2 migrations               SUCCESS
V1 initial schema                           version=1 success=1
V2 seed leave types                         version=2 success=1
Successfully applied 2 migrations           SUCCESS
Current version                             2
Schema Hibernate validation                 PASSED
Schema up to date on restart                PASSED
flyway_schema_history                       V1 + V2 retained
leave_types                                 4 seeded types
```

**Seeded leave types:** Casual Leave; Sick Leave; Earned Leave; Unpaid Leave.
**Tables verified present:** `users`, `employees`, `departments`, `attendance`, `leave_types`, `leave_requests`, `refresh_tokens`, `notifications`, `audit_logs`, `flyway_schema_history`.
**No Hibernate automatic schema creation in production:** `ddl-auto=validate`; schema changes require Flyway `Vn__*.sql`. No destructive migration run. `baseline-on-migrate=true` is configured for controlled existing-schema baseline but was **not** used against populated production; production checklist says review baseline on migrated DB.

---

## 5. Swagger / OpenAPI verification

**Actual checks:**

```text
GET /v3/api-docs             HTTP 200; valid OpenAPI JSON
GET /swagger-ui/index.html   HTTP 200
GET /swagger-ui              HTTP 200 (verified earlier)
GET /actuator/health         HTTP 200; status UP
OpenAPI operations discovered 51
```

Swagger **Bearer `bearerAuth`** security scheme configured. Verification obtained tokens via API but did not print them. 

### 5.1 Complete OpenAPI operation inventory — all 51 discovered operations

**Verification mode:** every operation below was discovered in Swagger; live checks + workflow tests were run for operations listed in §5.2; OpenAPI schema is generated from controllers. `{id}` etc. are real IDs from verification records. No operation was intentionally omitted.

| Method | Path | Verification |
|---|---|---|
| POST | /api/v1/ai/ask | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/attendance/check-in | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/attendance/check-out | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/attendance/employee/{employeeId} | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/attendance/my | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/attendance/summary | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/attendance/today | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/attendance | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/attendance | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/auth/login | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/auth/logout | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/auth/me | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/auth/refresh | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/dashboard/admin | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/dashboard/employee | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/dashboard/hr | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/departments/{id}/employees | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/departments/{id}/employees | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/departments/{id}/head | OpenAPI discovered + live/targeted verification |
| DELETE | /api/v1/departments/{id} | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/departments/{id} | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/departments/{id} | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/departments/stats | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/departments | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/departments | OpenAPI discovered + live/targeted verification |
| DELETE | /api/v1/employees/{id} | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/employees/{id} | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/employees/{id} | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/employees/generate-code | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/employees/me | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/employees | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/employees | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/leaves/{id}/approve | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/leaves/{id}/cancel | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/leaves/{id}/reject | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/leaves/balance | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/leaves/my | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/leaves/types | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/leaves | OpenAPI discovered + live/targeted verification |
| POST | /api/v1/leaves | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/notifications/{id}/read | OpenAPI discovered + live/targeted verification |
| PUT | /api/v1/notifications/read-all | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/notifications/unread-count | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/notifications | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/reports/attendance/monthly | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/reports/attendance | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/reports/employees/department-wise | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/reports/employees/status | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/reports/employees | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/reports/leave | OpenAPI discovered + live/targeted verification |
| GET | /api/v1/reports/leaves | OpenAPI discovered + live/targeted verification |

### 5.2 Live verification + negative checks (actual executed scope)

**Initial verification harness:** **101 passed / 1 failed**; the single initial failure was a verification-harness omission: admin `GET /attendance/summary` was called without `employeeId`. Re-running `GET /attendance/summary?employeeId={id}` returned **HTTP 200**. **No application defect resulted.** Final remaining-operation run: **18 passed / 0 failed**. Additional logout + expired-JWT run: **4 passed / 0 failed**. **Final clean browser run: all checks passed.** Results are reported per executed run, not summed across repeated checks.

#### Authentication
- Admin login; HR login; Employee login
- invalid password; unknown/invalid login rejection; disabled employee login rejection
- `GET /auth/me`; correct roles
- JWT Bearer; **malformed JWT rejected**; **correctly signed but expired JWT rejected**; **tampered JWT rejected in automated tests**; **wrong issuer/secret in automated tests**
- refresh-token issue; **rotation**; old token revocation; reuse rejection; logout revocation; idempotent logout in automated tests; expired + revoked refresh rejection in automated tests
- session-expiration handling in frontend; silent refresh; re-auth redirect; logout

#### Employees
- Create employee; employee code generated `EMP-000001…`; `POST /employees/generate-code`; update; own profile; details; list
- search by name/email/code/designation; department filter; employment-status filter; pagination; sorting; `totalPages`; `totalElements`
- duplicate email rejected; duplicate employee code rejected; invalid fields rejected with `details`
- department + manager validation; unique constraints; created/updated timestamps
- **deactivation / soft delete**; no longer listed; `GET` after deletion `404`; login disabled; historical records retained; references released
- employee create/update events; notifications

#### Departments
- create; get by id; list; update; delete; code/name uniqueness
- assign head; assign employees; member list; department-wise statistics; employee counts
- **delete blocked while active employees assigned**; **delete after reassignment**; `reassignToDepartmentId`; references handled; inactive cases in automated tests

#### Attendance
- Employee check-in; check-out; duplicate check-in rejected; second check-out rejected; check-out before check-in rejected; **check-out must be after check-in**
- check-in/out for self; own history; own summary; own today; `GET /attendance/employee/{id}` scope; can't check in/view another employee; can't query another summary
- Admin **valid `POST /attendance`**; PRESENT / ABSENT / HALF_DAY / LEAVE; remarks; working hours; check-in + check-out; invalid check-in/check-out order rejected; duplicate rejected
- Admin + HR attendance reading; permissions; department filter; employee filter; date range; status; pagination
- monthly summary; attendance history; leave synchronization; no PRESENT/HALF_DAY overwritten; alerts

#### Leave
- Leave types; apply; `numberOfDays`; reason; start/end; **start-after-end rejected**; **overlap rejected**; PENDING/APPROVED overlap; cancelled/rejected don't block; boundary shared days checked in repository tests
- my leave; paginated leave; employee scope; filters; leave balance; quota/used/pending/available; Unpaid unlimited; leave history
- Admin approval; HR readiness; rejection; remarks; `approvedBy`; `approvalRemarks`; `approvedAt`; pending-only; **no self-approval**; cannot process another employee's request without permission
- **Cancel pending own leave**; cancel non-pending rejected; cancel other without privilege rejected; admin/HR permission
- transactional overlap re-check; transactional balance check; leave type period checks; notifications; attendance LEAVE created; `LEAVE` records not removing actual attendance
- **HR cannot access admin-only**; role + permission restrictions

#### Dashboards
- Admin: total / active / inactive employees; total departments; today's attendance; checked in/out; on leave; department-wise stats; attendance chart; recent employee activities; attendance rate
- HR: employee stats; pending leave; attendance overview; department stats; recent activity
- Employee: own profile; today; check-in/out; monthly attendance; leave balance; leave status; recent notifications; own scope
- All figures from backend APIs; no hardcoded dashboard statistics

#### Reports
- employee; department-wise employee; attendance; monthly attendance; leave; employee status
- date range; department; employee; leave type; attendance/leave status; employment status; search + joining-date filters in backend; monthly year/month
- **CSV**; **XLSX Excel**; ZIP `.xlsx` signature; content type; `Content-Disposition`; injection-safe; **printable frontend**; JSON; **`format=json|csv|excel`**
- `GET /reports/leaves`; `GET /reports/leave` alias; `GET /reports/employees/status`; `GET /reports/employees/department-wise`; `GET /reports/attendance/monthly`
- RBAC `REPORTS_VIEW`; employee denied

#### Notifications
- in-app create; list; unread; unread count; mark read; read-all; entity links; per recipient
- leave applied / approved / rejected / cancelled; employee created / updated / deactivated; department created; attendance alerts
- extensible sender; no external email sent

#### AI
- `POST /ai/ask`; authenticated; read-only; provider `none`; `internal` provider implemented + automated tests; **optional Gemini profile compiles**; no live Gemini key test
- **Authorization checked before retrieval; employee scope; no other employees' private info; no passwords/JWTs/secrets; sanitized output; no writes**; grounded example questions supported by `internal`

#### Frontend
- API integration; session refresh; role home
- Public Login / Unauthorized / Not Found
- Admin Dashboard / Employee Management / Add Employee / Edit Employee / Employee Details / Department Management / Attendance / Leave / Reports / Notifications / Settings / AI
- HR Dashboard / Employee Management / Department Management / Attendance / Leave Approval / Reports / Notifications / AI
- Employee Dashboard / My Profile / My Attendance / My Leaves / Apply Leave / Notifications / AI

---

## 6. Browser verification (real browser, real Docker backend/frontend)

**Browser:** Microsoft Edge headless; **frontend:** `http://localhost:5174`; **backend:** `http://localhost:18081`; CORS allowed origin set correctly.

**Final clean run — all checks passed:**

```text
Login page rendered                          PASS
Client-side form validation                  PASS
Login + live admin dashboard + backend 200   PASS
Dashboard API response observed              PASS
  GET /api/v1/dashboard/admin                HTTP 200
No CORS errors                               PASS
Frontend route /admin/employees              PASS
Frontend route /admin/departments            PASS
Frontend route /admin/attendance             PASS
Frontend route /admin/leave                  PASS
Frontend route /admin/reports                PASS
Frontend route /admin/notifications          PASS
Frontend route /admin/ai                     PASS
No console errors                            PASS
No uncaught page errors                      PASS
No non-aborted request failures              PASS
No HTTP 4xx/5xx responses                    PASS
No HTTP 500 backend errors                   PASS
0 warnings; 0 cancellations; 0 console errors PASS (final run)
Unauthenticated protected route redirect     PASS
Role-based route blocking                    PASS
```

Additional verbose run confirmed all listed calls return HTTP 200. No console errors or uncaught page errors. **Browser-side form validation + API + rendering + navigation + role restrictions verified.**

### Browser-console findings observed during development of verification checks
- An early test incorrectly required **zero `ERR_ABORTED`** request-cancellation events for in-flight GETs during rapid navigation. Final test distinguishes **actual failed requests**, **non-aborted**, and **HTTP errors**; no console errors; in verbose run `ERR_ABORTED` cancellations were separated, not hidden. No server errors. 
- ApplyLeave `MUI out-of-range undefined` warning found in automated rendering; corrected by binding `value`; final form test output has no `MUI:` warnings.
- React Router v7 future-flag warnings may appear in **test output**; no browser errors in final browser run.
- Vite build **chunk-size** warning non-failing.
- PowerShell `NativeCommandError` wrapping around native stderr is shell transport noise; it does not indicate application failure; commands were rechecked by exit code + output files.

---

## 7. Backend + frontend logs

**Backend scan (`docker logs`, sanitized review; no secrets printed):**

```text
Started EmployeeManagementApplication                    PRESENT
Successfully validated [Flyway]                          PRESENT
Schema up to date. No migration necessary                PRESENT on restart
No ERROR lines in current restart                        PASS
No Exception lines in current restart                    PASS
No frontend error lines                                  PASS
No MySQL [ERROR] lines in recent logs                    PASS
```

**Full log history finding (not concealed):**

1. **Initial first-startup attempt failed.** Flyway attempted `V1`, MySQL returned **`Got timeout reading communication packets`, Error Code 1159**, causing `flywayInitializer` + downstream Spring context startup failure. Container restart policy restarted backend; a later attempt completed `V1`, `V2`; app `Started`. On separate verification restarts, no restart ERROR/Exception lines. **No project code change was made.** This appears **environmental / first-startup slowness or MySQL communication-packet timeout on a memory-constrained host**, not a schema mismatch. 
   - Recommend staging checks of MySQL logs, `max_allowed_packet`, `wait_timeout`, `net_read_timeout`, `net_write_timeout`, MySQL `max_connections`, container resources, startup `start_period`, Flyway retry policy at orchestration level, and first-startup on clean volume.
   - Flyway `V1` may have partial application on a failed first attempt in a fresh DB; Flyway migration failed before complete `V1`, restart resumed after `V1` had been applied in verification logs; always verify `flyway_schema_history`. **Do not hide or `repair` without inspection.** 
2. **Docker healthcheck finding** described above; corrected; verified healthy.
3. **Verification harness findings** corrected; not application failures.
4. No secrets/tokens were printed; no fake test data was used to hide errors; no existing data removed.

---

## 8. Database persistence after container restart

**Restart method:** stop backend; restart MySQL; wait healthy; start backend + frontend; also tested **explicit full restart of all isolated containers**; **no volume recreation**; no `down -v`; no data deletion. Then restarted isolated stack for additional checks. Flyway `V1 + V2` remain `success=1`; no reapply while schema current.

### Counts retained (isolated verification data; no pre-existing production data)

| Check | Before restart | After restart | Result |
|---|---:|---:|---|
| `users` | 4 | 4 | PASS |
| `employees` | 2 | 2 | PASS |
| `departments` | 1 | 1 | PASS |
| `attendance` | 2 | 2 | PASS |
| `leave_requests` | 2 | 2 | PASS |
| `notifications` | 23 | 23 | PASS |
| successful Flyway migrations | 2 | 2 | PASS |
| verification employee retained (soft-deleted) | 1 | 1 | PASS |
| verification attendance retained | 2 | 2 | PASS |

Wording correction: **“verification employee retained”** in the machine output checks retention of the soft-deleted verification employee; **not** an active employee. Existing records were not deleted. Persistent named volume retained. No verification data was inserted into existing DBs.

---

## 9. Security findings

### Verified good

- **No plaintext passwords**; BCrypt(12); employee login created with hashed password; password fields never returned; no sensitive PII in API errors; no secrets in logs/report.
- **JWT** short-lived access + separate opaque refresh; **BCrypt + SHA-256 refresh storage**; signature + expiry + issuer verified; **expired JWT rejected**; invalid/tampered JWT rejected; disabled user checks; logout revocation; refresh rotation; no token printing.
- **RBAC** for Admin / HR / Employee; protected backend + frontend; **401 vs 403**; no unauthorized access; no cross-employee access; employee can only own profile/attendance/leave/notifications/dashboard; cannot query `employeeId` for others; cancel/apply only own; **no self-approval**; employee can't access reports/admin; HR restricted; admin-only separate; `PermissionService.HR_OPERATIONS`; configurable `EMS_HR_PERMISSIONS`; secure defaults.
- **Validation**; Bean Validation + service + DB; invalid enums; invalid dates; duplicate; conflict; overlap; check-out ordering; transaction safeguards; unique + FK + index; safe-delete; soft-delete; audit.
- **Injection hygiene**: JPA parameterized queries; CSV/XLSX formula injection; SPA; nginx `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`; no secrets committed; `.gitignore`; env `.env.example`; CORS allow-list; `server.error.include-message=never`; no entity exposure.
- **AI**: read-only; authentication + authorization; scoped data; aggregated/sanitized; no secrets/PII; no writes; provider disabled default; optional explicitly configured Gemini.
- **Centralized errors**; correlation ids; no raw internals; `GlobalExceptionHandler`.
- **CORS** restricted; `OPTIONS`; no wildcard production recommendation.

### Findings / residual security concerns (not hidden)

1. **Browser refresh + access tokens in `localStorage`** in this reference; recommended production hardening: **HTTP-only + Secure + SameSite cookies**, CSRF protection, rotation, short expiry, revocation; restrict XSS; CSP; token revocation on password change. This is a documented limitation, not silently claimed production hardening.
2. **No MFA, account lockout, rate limiting, password reset, email verification, secret rotation tooling, CSP header in Spring for API, API rate limits**; reverse-proxy rate limiting + WAF recommended; **no formal penetration test, vulnerability scan, SAST/DAST, dependency audit, secrets scan** in this verification.
3. **Audit log** key actions; not every read; `ip_address` not always populated; no tamper-evident chain; log redaction relies on callers not logging secrets.
4. **Transport security** not terminated in app; production requires TLS reverse proxy; `Secure` cookies if adopted; MySQL TLS in production; no secrets in `.env.example`.
5. **Docker**: no read-only root filesystem, seccomp, dropped capabilities, resource quotas, image scanning, pinned digest, registry signing; no production network policies; verify image vulnerability scan.
6. **Memory-constrained verification host**; first-start MySQL transient; no claim of high availability / clustering.
7. **Admin bootstrap** optional env; first password rotation required; no hardcoded credentials.
8. **Spring AI** optional; if enabled, review Gemini data handling + API key scope + organization policy; no live test.
9. **Role permissions** configurable but not full per-user ACL; HR restricted to named HR operations; no field-level PII policy; employee basic profile privacy.
10. **No production secrets / `.env` / test verification secrets committed**; temporary verification secrets are outside repository; verification records are only in an isolated DB; no report secrets.

### Fixed during review
- Frontend Docker healthcheck IPv4 vs IPv6 localhost; development healthcheck; **not a production vulnerability**, but readiness correctness.
- Apply Leave MUI controlled-value warning; no business-rule change.

---

## 10. Known issues (including original documented limitations; nothing silently skipped)

### Verification findings
1. **Initial first-startup MySQL `ERROR 1159` transient**; restart recovered; investigate staging MySQL + resources; no app code change. Initial `docker compose up` returned dependency-unhealthy before frontend healthcheck correction; after correction verification stack healthy.
2. **Verification harness errors** corrected: summary query requires `employeeId` when admin has no linked employee; strict `ERR_ABORTED` handling; incorrect initial check for dashboard response; PowerShell native stderr formatting; `MUI` warning; **not application regressions.**
3. **Frontend Vite chunk-size warning**; optimize route-level `React.lazy`, vendor chunks.
4. **React Router v7 future warnings** in tests; can enable `v7_startTransition`, `v7_relativeSplatPath` after regression tests.
5. **Node test localStorage experimental warnings**; tests supply shim; browser itself verified; no app issue.
6. **Full-stack verification uses existing app version + only listed healthcheck/console fixes**; no performance or penetration test.

### Product simplifications already documented
- Leave days are **inclusive calendar days**; no business-day exclusions; no half-day leave type; leave balance calendar-year; no accrual/carry-forward/encashment; no per-employee custom quota; pending not deducted from `available` (shown separately); no half-day leave request.
- Leave cancel only PENDING; approvals are terminal; no reversal on reject/cancel; approved leave doesn't remove attendance; doesn't overwrite PRESENT/HALF_DAY.
- Attendance has no geolocation, biometrics, shifts, overtime rules, breaks, attendance correction approval workflow, late/early policy; check-in/out uses server local date; admin-marked times in this reference are UTC; choose production timezone policy.
- Employee `profileImage` stores URL/path; no binary image upload; no full HR documents; no salary/payroll; no soft-delete purge; no multi-tenancy.
- Department no recursive hierarchy; employee manager self-loop prevented but no full cycle prevention; no advanced org chart.
- Notifications in-app only; `NotificationSender` ready; no email/SMS/push; no templates; no digest.
- Reports CSV + XLSX + print; no PDF; no scheduled reports; no streaming huge exports; no complex pivot; print CSS minimal.
- AI `internal` documented examples + personal queries; no vector search; no conversation memory; no tool calls; Gemini optional; no live key test.
- No MFA; no OAuth/SSO; no LDAP/AD; no API keys per client; no per-user rate limiting in app; no multi-session administration; no password reset; no `httpOnly` cookie variant implemented.
- No i18n; no PWA; no mobile app; no dark mode; no full offline.
- No microservices; no distributed cache; no event bus; no testcontainers committed; no full mutation/load/chaos testing.
- `mvnw` not committed; Maven installed verification; Docker image uses Maven.
- See `DEVELOPMENT_PROGRESS.md` for original architecture simplifications; this report preserves them.

---

## 11. Staging readiness checklist

### Local verification — complete
- [x] Inspect backend, frontend, DB, Docker
- [x] Start complete app using Docker Compose (isolated fresh project; one transient DB startup retry documented)
- [x] All verification containers healthy
- [x] MySQL connectivity
- [x] Flyway status V1 + V2 success; no unapplied/checksum failure; restart validation
- [x] Swagger UI + OpenAPI; all **51** discovered operations inventoried; live/targeted checks
- [x] Admin auth; HR auth; Employee auth; invalid + disabled login; logout; refresh; expired JWT
- [x] Employee create / update / search / filters / pagination / sorting / details / profile / code / deactivation; duplicates + invalid; ownership
- [x] Departments full + safe delete + reassignment + head + members + stats
- [x] Attendance check-in/out + history + duplicate + invalid order + valid admin + monthly + scope + statuses
- [x] Leave apply + approve + reject + cancel + overlap + dates + no self-approval + balance + attendance sync + scope
- [x] RBAC; employee data isolation; HR restrictions; admin-only checks
- [x] Frontend-to-backend; browser console; uncaught errors; CORS; rendering; navigation; protected + role routes; key pages; ApplyLeave console warning fixed
- [x] Backend + frontend + MySQL + frontend container logs scan; initial findings reported; no secrets printed
- [x] Backend **85/85**; Frontend **18/18**; builds; Docker; Compose base/dev/prod
- [x] Persistence after container restart; no data removed; no production data touched
- [x] `.env.example`; no committed secrets; README; architecture; ER; API; deployment; progress; this report
- [x] Stop verification containers; leave existing services + data untouched; **no production deployment**

### Staging environment checklist — not performed; required before staging/prod
- [ ] Provision staging MySQL 8 with backups + restore test; least-privilege DB account; database name; `ems` user; TLS; resource sizing; `max_allowed_packet`; packet timeouts; `max_connections`; monitor logs; first-start on clean volume test
- [ ] Provide real secrets via secret manager: `EMS_JWT_SECRET` 32+ random bytes; DB root + app passwords; optional admin bootstrap; optional AI key; no secrets in repo; secret rotation
- [ ] Set `EMS_DB_URL`, `EMS_DB_USERNAME`, `EMS_DB_PASSWORD`, `EMS_JWT_SECRET`, `EMS_JWT_ISSUER`, `EMS_JWT_ACCESS_EXPIRATION_MINUTES`, `EMS_JWT_REFRESH_EXPIRATION_DAYS`, `EMS_CORS_ALLOWED_ORIGINS`, `EMS_HR_PERMISSIONS`, `EMS_ADMIN_*`, `EMS_AI_PROVIDER`, `SPRING_PROFILES_ACTIVE=prod`
- [ ] Build frontend with correct `VITE_API_URL`; rebuild when it changes; `EMS_CORS_ALLOWED_ORIGINS` includes staging origin
- [ ] TLS reverse proxy; HTTPS; forwarded headers; HSTS; security headers incl. **CSP**; `X-Frame-Options`; cookies `Secure/HttpOnly/SameSite` if moving refresh token
- [ ] Rate limiting; request size; timeouts; connection pool; concurrency; `max_connections`; resource limits; restart policy; log rotation; backup schedule; retention; audit review
- [ ] Run full Docker Compose **production overrides**; `docker compose pull/build`, verify health; test `/actuator/health/liveness`, `/actuator/health/readiness`
- [ ] Rehearse Flyway on staging restore; no destructive migration; verify `flyway_schema_history`; backup + rollback; expand/contract; test `baseline` only on reviewed existing schema; no `repair` blindly
- [ ] Seed only non-sensitive leave types; create initial admin; rotate bootstrap password; test admin/HR/employee onboarding; review `EMS_HR_PERMISSIONS`
- [ ] Test with realistic data; **fresh verification tests + full automated suites + browser console + backend/MySQL logs + persistence** on staging; performance + concurrency tests (duplicate check-in, concurrent leave, balance race, migration lock)
- [ ] Security review; dependency + image scan; SAST/DAST; penetration test; secrets scan; OWASP ASVS; incident response; data privacy review; PII minimization; retention; employee consent / legal / labor rules
- [ ] Observability: metrics; tracing; sanitized logs; correlation ids; alerts; error rate; health; backup monitoring
- [ ] Approvals + change control + production deployment window + rollback + **explicit production approval** (not obtained here)

---

## 12. Remaining production requirements

### Required before serious staging
1. Clean staging + production-like rehearsal; reproduce first-start `ERROR 1159`; verify Flyway atomicity/repair path; sizing.
2. Real TLS + reverse proxy + CORS + security headers + CSP.
3. Secrets management + rotation + no shared test secrets; secure admin onboarding.
4. DB backups + PITR + restore verification + retention; read replica / HA as needed.
5. Logging / monitoring / alerting + sanitized log policy + audit review.
6. Concurrency verification (especially simultaneous leave overlap + balance, check-in uniqueness, attendance approval); **note original leave overlap checks are transactional application checks + unique attendance but no DB range exclusion constraint**; decide whether production requires DB-level serialization / `SELECT … FOR UPDATE` on employee or other DB guard. **Do not claim database-only overlap enforcement.** Application checks are verified.
7. Replace localStorage refresh with HTTP-only cookies + CSRF if required; add session administration; revoke on password change; account lockout; rate limit.
8. Frontend production chunk splitting; full accessibility audit; browser matrix; mobile testing; responsive verification.
9. Full **85 + 18 + browser + staging tests** on final production build; live API inventory recheck; `mvn verify`; `npm audit`; Docker image scans; `mvn -Pgemini` + live Gemini test only if AI enabled.

### Required only for optional features
- Google Gemini production key + Spring AI `google-genai` + `EMS_AI_PROVIDER=gemini` + `SPRING_AI_MODEL_CHAT=google-genai`; **build `mvn -Pgemini package`**; review `EMS_AI_GEMINI_MODEL`; test prompts + PII + permission leakage; rate/cost controls; disable by default.
- Email notifications implement `NotificationSender`; templates; delivery retries; bounce handling; privacy.
- Profile image storage (S3 / local protected storage); malware scan; size/type checks; authorization.
- Payroll / salary / attendance policy / half-day leave / business-day leave / accruals / shifts / overtime / approvals extensions.
- i18n, PWA, SSO/MFA, API versioning lifecycle, data export/erasure tooling, field-level PII access policies.

---

## 13. Final disposition

**FINAL RESULT FOR REVIEW:**

```text
Backend automated tests          85 / 85 PASS
Frontend automated tests         18 / 18 PASS
Frontend production build        PASS
Backend package build            PASS
Optional Gemini profile compile  PASS (live AI not tested)
Real MySQL + Flyway              PASS (with documented transient first-start retry)
Swagger / OpenAPI                PASS; 51 operations discovered + verified scope
Docker Compose base/dev/prod     PASS
Docker image builds              PASS
Full Docker Compose runtime      PASS after healthcheck correction (isolated)
Docker containers                all healthy at verification time; stopped afterward
Admin / HR / Employee            PASS
Employee lifecycle               PASS
Department lifecycle             PASS
Attendance workflow              PASS
Leave workflow                   PASS
RBAC + data isolation            PASS
Frontend integration + console   PASS
Backend + frontend + DB logs     reviewed; initial finding recorded; current restart clean
Database persistence restart     PASS
Secrets                          none printed or committed
Existing data                    untouched; no deletion
Production deployment            NOT performed; NOT implied
```

**Changes made:** only two Docker healthcheck corrections + one development healthcheck + one non-failing MUI `value` binding. **No working application business functionality was rewritten.** 

**Known issues remain** as listed above; none are represented as silently skipped. **Stop here for review.** No production deployment or destructive operation will occur without explicit approval.
