# Architecture

## Style
**Modular monolith** (no microservices). Single Spring Boot 3.x deployable; modules are independent packages under `com.ems`. Frontend SPA + backend API + MySQL 8. Flyway-owned schema.

## Backend layers per module
```
Controller (REST, validation, auth annotations; DTO only)
   → Service (@Transactional business rules; orchestrates)
      → Repository (Spring Data JPA; entities stay internal)
         → MySQL 8
```
Entities: `User`, `Employee`, `Department`, `Attendance`, `LeaveType`, `LeaveRequest`, `RefreshToken`, `Notification`, `AuditLog`. Shared: `common.exception`, `common.response`, `common.util`, `common.audit`. Config: `SecurityConfig`, `CorsConfig`, `OpenApiConfig`, `AdminBootstrap`. Security: `JwtService`, `JwtAuthenticationFilter`, `CustomUserDetails`, `CustomUserDetailsService`, `CurrentUserService`, `PermissionService`, `Role`.

## Request flow
1. CORS → `JwtAuthenticationFilter` (verifies JWT signature/expiry/issuer; loads enabled user; sets `CustomUserDetails` + `ROLE_x`) → Spring Security authorization (`@PreAuthorize`, path rules, `PermissionService`) → controller (`@Valid`) → service (ownership checks, business invariants, transactions) → repository.
2. All responses are DTOs. `GlobalExceptionHandler` maps `ResourceNotFoundException→404`, `ConflictException→409`, `BusinessRuleException→422`, `ForbiddenOperationException→403`, `UnauthorizedException→401`, `AccessDeniedException→403`, `MethodArgumentNotValidException→400 + field details`, `DataIntegrityViolationException→409`, `ConcurrencyFailureException→409`, `TransactionException→500`, unknown→500 (no internals). `ApiError{timestamp,status,error,message,path,correlationId,details}`.
3. `@PreAuthorize` checks coarse role; services re-check object ownership (employee=self, leave owner, attendance owner, approver≠requester).

## Authorization model
- `ADMIN`: everything. `HR`: HR operations only, gated per permission `ems.security.hr-permissions` (subset; empty=all HR operations; only keys in `PermissionService.HR_OPERATIONS`; admin-only endpoints require `ROLE_ADMIN`). `EMPLOYEE`: own profile/attendance/leave/notifications/dashboard; cancel own pending leave; cannot read others; cannot approve/reject; cannot list org-wide.
- Employee listing/search/edit/deactivate: ADMIN/HR(EMPLOYEE_READ/WRITE). Department write: DEPARTMENT_WRITE. Attendance read/write: ATTENDANCE_READ/WRITE (employee own). Leave read/approve: LEAVE_READ/LEAVE_APPROVE (employee own; no self-approval). Reports: REPORTS_VIEW. Dashboard hr: REPORTS_VIEW; admin dashboard ADMIN; employee dashboard self.

## AuthN/AuthZ details
- Passwords BCrypt(12). Employee creation creates EMPLOYEE login; email shared & unique; user disabled on inactive/deactivate; sessions revoked on delete.
- JWT HS256 access token 15 min (claims sub=email, userId, role, jti, iat, exp, iss). Secret `EMS_JWT_SECRET` env, ≥32 bytes, no default. 
- Refresh tokens: opaque 32-byte random; only SHA-256 hash persisted; expiry `EMS_JWT_REFRESH_EXPIRATION_DAYS`; rotation on `/auth/refresh` (old revoked + new issued); `/auth/logout` revokes; `/auth/me`.
- Frontend stores tokens (localStorage in this reference; httpOnly-cookie deployment possible); Axios adds Bearer; one silent refresh on 401; then login redirect; protected routes; role navigation.

## Business rules
**Attendance**: UNIQUE(employee_id, attendance_date); check-in creates PRESENT; check-out requires check-in, rejects already checked-out, `check_out_at > check_in_at`, computes `working_hours` (2dp); admin PRESENT/ABSENT/HALF_DAY/LEAVE with optional times; check-out after check-in; no-times statuses (ABSENT/LEAVE) clear time fields; `@Transactional`; duplicate checks + DB unique backstop; monthly summary; department-wise; ownership.
**Leave**: start ≤ end; number_of_days = inclusive days; overlap check (PENDING + APPROVED excluding self; shared boundary days count); `@Transactional(REQUIRED)`; **re-check overlap + balance at approval**; approver = ADMIN/HR `approved_by`; no self-approval; `PENDING→APPROVED/REJECTED/CANCELLED`; cancel only pending; cancel own (or privileged); rejected/cancelled don't block overlap; paid type quota per calendar year `annual_quota`; already-approved + requested ≤ quota; Unpaid (`paid=false` / quota null) unlimited; approval syncs LEAVE attendance for each date; doesn't overwrite PRESENT/HALF_DAY; notifications.
**Employee**: unique email (case-insensitive) + unique employee_code; generated `EMP-%06d`; required fields + Jakarta validation + service checks; joining date; enums; manager ≠ self; manager exists; department exists; soft delete (`deleted_at`, INACTIVE); release dept-head/manager references; timestamps.
**Department**: unique name + code (case-insensitive); head employee exists + active; delete blocked while active employees assigned unless reassigned (`reassignToDepartmentId`); inactive references cleared; stats.
**Notifications**: persisted in-app; `NotificationSender` SPI; failure isolation.
**Audit**: login success/fail, token refresh, logout, employee CRUD/deactivate, department CRUD/assignment, attendance check-in/out/marked, leave applied/approved/rejected/cancelled. No secrets logged; details truncated.

## Database
MySQL 8 InnoDB UTF-8MB4. Flyway `V1__initial_schema.sql`, `V2__seed_leave_types.sql`. See `docs/ER_DIAGRAM.md`. Surrogate PKs; FKs + `ON DELETE` rules; unique constraints; indexes; `created_at`/`updated_at`; `@PrePersist/@PreUpdate`. `spring.jpa.hibernate.ddl-auto=validate`. H2 only in repository tests.

## AI extensibility
`AiService` SPI. `DisabledAiService` (`none`), `InternalAiService` (`internal`), optional `GeminiAiService` (`gemini`, `src/gemini`, Maven `gemini` profile, Spring AI Google GenAI). Read-only. Ask runs as authenticated user. Context aggregated + sanitized. `AiSanitizer`. RBAC + employee scope first. No secrets/PII. No write tools.

## Frontend structure
`app` router · `auth` context + guards · `api` services (never call backend from components) · `components` (layout, tables, forms, feedback, dashboard) · `pages/{public,admin,hr,employee}` · `hooks` · `theme` · `types` · `utils`. Business logic lives in backend services; frontend forms validate UX + server re-validates. Print + CSV + Excel + JSON exports. Responsive MUI. 

## DevOps
Multi-stage backend + frontend images; Compose base + `-dev` + `-prod`; MySQL volume; healthchecks; `service_healthy`; internal network; env; restart; no committed secrets; `.env.example`. 
```
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```

## Known simplifications (not hidden)
- Refresh tokens stored in browser localStorage (documented; httpOnly cookie variant possible).
- Leave `number_of_days` counts calendar days, not business-day exclusions; half-day leave not modeled.
- Leave balance keyed to calendar year of `start_date`; leave spanning years counts against start-year.
- Employee `profileImage` stores a URL/path; binary upload endpoint not included.
- `@PreAuthorize` + in-service checks; no field-level `@PreAuthorize` on every getter.
- AI `internal` provider matches documented examples + personal questions; no vector search / LLM unless `gemini` profile built + configured.
- See `DEVELOPMENT_PROGRESS.md` for verification honesty.
