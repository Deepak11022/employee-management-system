# Signup Implementation Report

## Scope
Add **public employee self-registration** while preserving existing admin/HR employee creation and authentication.

**No existing production data, Docker volumes, unrelated business modules, or working APIs were removed/rewritten. No secrets printed/committed. No production deployment.**

---

## Backend changes

### New DTOs
- `com.ems.auth.dto.SignupRequest`
  - `firstName`, `lastName`, `email`, `password`, `designation`, `joiningDate`, `employmentType`
  - `@NotBlank`, `@NotNull`, `@Email`, `@Size`, `@FourDigitDate`
  - **No** `role`, `employeeCode`, `departmentId`, `managerId`, `employmentStatus`, permissions, organization fields
  - password `8-100`, matching existing employee login password policy; never returned
- `com.ems.auth.dto.SignupResponse`
  - safe `{ "message": "Account created. You can now sign in." }`; no token/password/PII echo

### `SignupService`
- Public service reusing **`EmployeeService.create`** (no duplicate account logic)
- Constructs `EmployeeCreateRequest`
  - `employeeCode=null` → generated `EMP-%06d`
  - `employmentStatus=ACTIVE`
  - `employmentType`, `joiningDate`, `designation`, real name/email/password
  - no phone/DOB/gender/address/profile image; no department/manager injection
- `EmployeeService` creates **BCrypt** `User`, `Role.EMPLOYEE`, `enabled=true`, `Employee` profile, notifications + audit; no plaintext password; no password in response. **Role is server-fixed `EMPLOYEE`, never client-selected `ADMIN`/`HR`.**
- duplicate email `ConflictException`; `checkEmailAvailableForNew`, `userRepository`, `employeeRepository`
- no password printed/logged by `SignupService`; no token issued automatically (user signs in afterward)

### `SignupRateLimiter`
- per-client-IP fixed-window **5 per 300s per application instance**, configurable `EMS_SIGNUP_RATE_LIMIT_MAX_REQUESTS`, `EMS_SIGNUP_RATE_LIMIT_WINDOW_SECONDS`, `0` explicitly disables
- no request content stored; bounded stale-window pruning; per-IP; **not cluster-wide**
- returns `429` + safe message; valid registration attempts count; invalid `@Valid` rejected before controller rate check
- **Railway** `forward-headers-strategy=framework` in `application-prod`; reverse proxy + cluster shared rate limiting recommended
- note `remember me` irrelevant

### `AuthController`
- `POST /api/v1/auth/signup`, `@Valid`, `201`, `429`, safe `ConflictException` `409`, `BusinessRule`/validation `400`
- uses remote address (trusted forwarded headers in production); no printing
- `SecurityConfig.PUBLIC_PATHS += /api/v1/auth/signup`
- no change to `POST /api/v1/auth/login`, refresh, logout, me; no breaking existing APIs; no public admin/employee reads

### Configuration
- `application.yml ems.auth.signup-rate-limit`
- `.env`, `.env.example`
- `docker-compose.yml`
- no new secrets; no new dependencies; no changes to existing migrations; additive `V3__admin_registration.sql` added separately for admin registration; no hardcoded accounts/passwords; no test employees in production

---

## Frontend changes

### `SignupPage` `/signup`
- first/last name, email, password, confirm password, designation, joining date, employment type
- `zod` + React Hook Form validation: required, max lengths, valid email, `password>=8`, `password==confirmPassword`
- default `employmentType=FULL_TIME`, `joiningDate=today`; user can edit actual values
- **no `role`, `employeeCode`, `department`, `manager`, `employmentStatus`, permissions** fields
- submit `authApi.signup`, safe backend errors via `toApiError`, loading, success + error, responsive MUI, `Creating account…`
- **no password echoed back**; no `confirmPassword` sent; no secrets in output
- buttons to go to `/login`; success returns to sign in
- `LoginPage` **Create an account** link
- `authApi.signup(payload)` `POST /auth/signup`; no tokens set on registration; login remains separate
- `router` public `/signup`; no privileged routes opened

---

## Tests

### Backend `SignupIntegrationTest`
Real test DB + MockMvc + real `EmployeeService` + BCrypt:
- public `POST /signup` `201`; safe response fields only
- creates real `User` + `Employee`; `Role.EMPLOYEE`, enabled, BCrypt, generated code, correct name/designation, no department/manager; `ACTIVE`, `FULL_TIME`
- rejects `role=ADMIN`, `employeeCode`, `managerId`, `departmentId`, `employmentStatus` injection; no role elevation; no `EMP-HACK`
- login after signup `POST /auth/login` `200`
- duplicate `409`; invalid `400`; password min; no anonymous employee reads
- test-created records removed in `@AfterEach`; no test records in production

### Backend `SignupRateLimiterTest`
- per-key `429` condition; per-key isolation; explicit `0`; no content

### Frontend `SignupPage.test`
- required fields + validation + password match + weak + invalid + blank; no privileged fields; `confirmPassword` not sent; no secret echo; safe error; loading; success

### Full verification executed
```text
Backend default + test profile:   133 / 133 PASS
Frontend:                         75 / 75 PASS
Frontend production build:        PASS
Backend production package:       PASS
Backend Docker image:             PASS
Frontend Docker image:            PASS
```
The full backend run initially caught test pollution from my test; `@AfterEach` cleanup added; **re-run `133/133 PASS`.** 

---

## Security review
- `Role.EMPLOYEE` server-fixed; no privilege escalation
- Public registration intentionally allows anyone meeting validation to create an employee profile; **production should replace with admin-approval / HR invitation or disable public signup**
- No unauthorized disclosure; registration response safe; existing authz unchanged
- BCrypt; no plaintext password; no secrets; no logging of passwords/keys/tokens; `.gitignore`, `.dockerignore`; no key/token output
- Input validation; duplicate conflict; safe errors; per-instance rate limiting
- No arbitrary SQL; no writes beyond normal `EmployeeService` employee + login + notifications + audit; no SQL injection
- Real employee fields collected, no fake records; no invented department/manager; optional organizational assignment by HR/admin

## Remaining production requirements
- **Email verification** + anti-enumeration review (duplicate `409` currently reveals email exists)
- **Admin/HR approval** + email domain restrictions + verified employee identity; consider **pending-approval** model
- **Cluster-wide** rate limit `Redis`/DB + edge/WAF + per-email/per-org limits; currently per instance
- **Password policy** stronger complexity + reset + lockout + MFA + session management; min 8 inherited from existing EMS
- **Production** TLS/CORS/CSP + secret manager + secret rotation + audit review + log scrubbing + formal pen test
- Real staging verification of signup + login + employee pages + HR assignment + persistence + restart + production build + Docker + Railway (not performed); no production deployment
- `GET /employees/me` + employee dashboard require linked `Employee`; this signup creates one, but organizational fields/attendance/leave require HR setup
