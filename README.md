# Enterprise Employee Management System

A **production-ready, modular-monolithic** Employee Management System.

**Backend:** Java 21 · Spring Boot 3.5 · Spring Security · Spring Data JPA (Hibernate) · JWT (access + rotated refresh tokens) · BCrypt · Flyway · MySQL 8 · Bean Validation · REST · Swagger/OpenAPI · JUnit 5 + Mockito
**Frontend:** React 18 · Vite · TypeScript · Material UI · React Router · Axios · React Hook Form · Zod · Recharts · Vitest + Testing Library
**DevOps:** Docker · Docker Compose (dev + prod) · Git · env-based secrets · health checks · restart policies · persistent volume

Roles: **ADMIN · HR · EMPLOYEE** with role-based access control throughout (backend `@PreAuthorize` + service checks; frontend protected routes + role navigation; employees restricted to own data; HR restricted to HR operations with configurable permissions `ems.security.hr-permissions`).

---

## 1. Modules

`auth` · `employee` · `department` · `attendance` · `leave` · `dashboard` · `reports` · `notification` · `ai` · `security` · `common` (+ `config`). Each module is independent; layering per module: **controller → service → repository → database**. **DTOs** for every API in/out; **JPA entities are never exposed**. Centralized `GlobalExceptionHandler` → `ApiError`. `@Transactional` on important business operations. Audit logging. Soft-delete for employees. See `ARCHITECTURE.md`.

### Feature coverage
- **Employees**: full CRUD (soft-delete/deactivate), unique email + employee code, required + format + range validation, search, department + status filters, pagination, sorting, employee profile, **employee-code generation** (`EMP-000001…`), manager, department, designation, employment type/status, profile image, timestamps, login account creation (BCrypt), created/updated timestamps.
- **Departments**: create/update/delete (blocked while active employees assigned unless reassigned `reassignToDepartmentId`), head, assign employees, member list, department-wise stats, unique name + code.
- **Attendance**: check-in/check-out, admin/HR marking, **PRESENT / ABSENT / HALF_DAY / LEAVE**, no duplicate per employee per date, check-out strictly after check-in, working hours, remarks, history, monthly summary, department-wise + range reports, employees only own, transactional.
- **Leave**: Casual / Sick / Earned / Unpaid; apply; my leave; paginated leave list + filters; approve; reject; cancel pending; leave balance (quota − approved; pending shown; unpaid unlimited); no overlapping PENDING/APPROVED requests; start ≤ end; **no self-approval**; transactional balance checks; **approved leave synced to attendance** (never overwrites actual PRESENT/HALF_DAY); reports.
- **Dashboards** (all data from backend APIs; nothing hardcoded): **ADMIN** (total/active/inactive, departments, today's attendance, on-leave, department-wise, attendance trend, recent employee activity); **HR** (employee stats, pending leave, attendance overview, departments, recent activity); **EMPLOYEE** (own profile, today, check-in/out, monthly, leave balance, request status, recent notifications).
- **Reports**: employee; department-wise employee; attendance; monthly attendance; leave; employee status; date range + department + employee + type + status filters; **CSV export** (injection-safe, UTF-8 BOM); **Excel (XLSX)** export (Apache POI; injection-safe); printable (frontend print + print CSS); pagination where applicable.
- **Notifications**: in-app; leave applied/approved/rejected/cancelled; employee created/updated/deactivated; attendance alerts; unread count; mark read; mark all; per-recipient; extensible `NotificationSender` SPI (email-ready).
- **AI assistant** (optional, read-only, independent `ai` module): providers `none` (default) · `internal` (grounded answers to employee/department/attendance/leave questions) · `gemini` (Google Gemini via Spring AI, optional Maven profile `gemini`); answers the documented examples; **runs strictly as the authenticated user; RBAC + employee scoping enforced before data retrieval; aggregated + sanitized context; no passwords, JWTs, secrets, or sensitive PII; no writes**. `POST /api/v1/ai/ask`.

---

## 2. Backend setup

Requirements: **JDK 21**, **Maven 3.9+**, **MySQL 8**, (Docker optional). No Maven wrapper is committed; use system `mvn`, e.g. `mvn -version`.

```bash
cd backend
export EMS_DB_URL='jdbc:mysql://localhost:3306/employee_management?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8'
export EMS_DB_USERNAME='ems'
export EMS_DB_PASSWORD='ems_password'
export EMS_JWT_SECRET="$(openssl rand -base64 48)"   # 32+ bytes; NEVER hardcode/commit
export EMS_ADMIN_EMAIL='admin@example.com'           # optional first-admin bootstrap
export EMS_ADMIN_PASSWORD='choose-a-strong-password' # optional; min 8
mvn spring-boot:run -Dspring-boot.run.profiles=dev   # or: mvn package && java -jar target/employee-management-system-1.0.0.jar
```

Create database + user first:
```sql
CREATE DATABASE employee_management CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'ems'@'%' IDENTIFIED BY 'ems_password';
GRANT ALL PRIVILEGES ON employee_management.* TO 'ems'@'%';
```

- **Flyway** applies `src/main/resources/db/migration/V1__initial_schema.sql`, `V2__seed_leave_types.sql`. `spring.jpa.hibernate.ddl-auto=validate`. **Every schema change ships a new `Vn__*.sql`.** No Hibernate auto-DDL.
- `application.yml`, `application-dev.yml`, `application-prod.yml`. Secrets come only from environment. Nothing sensitive committed.
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html` · OpenAPI JSON: `http://localhost:8080/v3/api-docs`. Click **Authorize**, paste `Bearer <accessToken>` (scheme "bearerAuth"; paste just the JWT after `Bearer ` or the full header per Swagger). Login first via `POST /api/v1/auth/login`.
- **Health:** `GET /actuator/health`.

### Tests
```bash
mvn test -Dspring.profiles.active=test
```
**85 backend tests** (unit + Mockito + controller + repository + security + validation + integration; attendance business rules; leave workflow; duplicate; overlap; invalid check-in/out; expired JWT; unauthorized; invalid input; transaction rollback coverage in `GlobalExceptionHandler` + `@Transactional` services; H2 in-memory for repository tests). *Results reported reflect actual runs; nothing is claimed that wasn't executed.* Separately verified **real MySQL 8 + Flyway** boot + endpoint smoke test.

---

## 3. Frontend setup

```bash
cd frontend
cp .env.example .env            # VITE_API_URL=http://localhost:8080
npm ci                          # or npm install
npm run dev                     # http://localhost:5173
npm run build                   # typecheck + production build
npm test                        # vitest + testing-library
```

**18 frontend tests** (components, login form validation, API, auth, role-based routing). **Role-based navigation + protected routes**; session-expiration handling (Axios 401 → silent refresh-token rotation → re-auth; `sessionExpired` notice); loading / error / empty states; confirmation dialogs; modals; responsive layout; cards; data tables; charts; search/filtering; print + CSV + Excel export.

### Frontend pages
- **Public:** Login · Unauthorized · Not Found
- **ADMIN:** Dashboard · Employee Management · Add Employee · Edit Employee · Employee Details · Departments · Attendance · Leave · Reports · Notifications · Settings · (+ AI Assistant)
- **HR:** Dashboard · Employee Management · Departments · Attendance · Leave Approval · Reports · Notifications · (+ AI Assistant); shared pages check backend permissions
- **EMPLOYEE:** Dashboard · My Profile · My Attendance · My Leaves · Apply Leave · Notifications · (+ AI Assistant)

---

## 4. API inventory (base `/api/v1`, pagination `page,size,sort,direction`, errors `ApiError`)

**Auth**
```
POST /auth/login            POST /auth/refresh        POST /auth/logout        GET /auth/me
```
**Employees**
```
GET    /employees?search&departmentId&employmentStatus&page&size&sort&direction
GET    /employees/me       GET /employees/{id}
POST   /employees          PUT /employees/{id}       DELETE /employees/{id}
POST   /employees/generate-code
```
**Departments**
```
GET /departments   GET /departments/{id}   POST /departments   PUT /departments/{id}
DELETE /departments/{id}?reassignToDepartmentId=
GET /departments/{id}/employees   PUT /departments/{id}/employees   PUT /departments/{id}/head
GET /departments/stats
```
**Attendance**
```
GET  /attendance?employeeId&departmentId&from&to&status&page&size
POST /attendance                       (admin/HR marking)
POST /attendance/check-in   POST /attendance/check-out
GET  /attendance/my?from&to   GET /attendance/today
GET  /attendance/employee/{employeeId}?from&to
GET  /attendance/summary?employeeId&year&month
```
**Leave**
```
POST /leaves    GET /leaves?employeeId&leaveTypeId&status&departmentId&from&to&page&size
GET  /leaves/my   GET /leaves/types   GET /leaves/balance?employeeId&year
PUT  /leaves/{id}/approve   PUT /leaves/{id}/reject   PUT /leaves/{id}/cancel
```
**Dashboard** `GET /dashboard/admin` · `GET /dashboard/hr` · `GET /dashboard/employee`
**Reports** (`format=json|csv|excel`, printable in UI; filters)
```
GET /reports/employees?search&departmentId&employmentStatus&joiningDateFrom&joiningDateTo
GET /reports/employees/department-wise   GET /reports/employees/status
GET /reports/attendance?from&to&departmentId&employeeId&status
GET /reports/attendance/monthly?year&month&departmentId
GET /reports/leaves?from&to&departmentId&employeeId&leaveTypeId&status
```
**Notifications** `GET /notifications?unreadOnly&page&size` · `GET /notifications/unread-count` · `PUT /notifications/{id}/read` · `PUT /notifications/read-all`
**AI** `POST /ai/ask { question }`

Full machine-readable inventory: Swagger `/v3/api-docs`. See `docs/API.md` + `docs/ER_DIAGRAM.md` + `docs/DEPLOYMENT.md`.

---

## 5. Docker

```bash
cp .env.example .env          # fill secrets (never commit)
docker compose up -d --build                          # production-style
# development:
docker compose -f docker-compose.yml -f docker-compose.dev.yml up --build
# hardened production overrides:
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```

- `mysql` (MySQL 8, **persistent `ems_mysql_data` volume**, healthcheck; `mysqladmin ping`; no public DB port in prod override), `backend`, `frontend` on internal `ems-network`; `restart: unless-stopped`; healthchecks; `backend depends_on mysql: service_healthy`; `frontend depends_on backend: service_healthy`.
- Backend **waits for database health**; Flyway runs on startup; `EMS_JWT_SECRET`, DB passwords, admin bootstrap, AI key read from env; **nothing secret committed**.
- Frontend `VITE_API_URL` (browser-facing backend URL, default `http://localhost:8080`); SPA nginx + TLS termination at reverse proxy in production; `EMS_CORS_ALLOWED_ORIGINS` must include your frontend origin.
- Backend + frontend + separate `Dockerfile`s; `.dockerignore`. Frontend `Dockerfile.dev`. 

---

## 6. Security notes

- BCrypt (cost 12); **no plaintext passwords**; refresh tokens are opaque 256-bit, **stored SHA-256-hashed**, **rotated** on refresh, revocable on logout, expirable, disabled-user checks; short-lived JWT access tokens; `EMS_JWT_SECRET` from env (32+ bytes; startup fails if missing/weak); no hardcoded secrets; issuer + expiry + signature verification; 401 vs 403; CORS allow-list; validation; SQL injection prevented by JPA parameterization; CSV/Excel formula-injection escaping; no sensitive PII in API errors / logs / AI; audit log; content-security headers on frontend (nginx); production profile. **Ask approval before destructive operations / production deployment.**

---

## 7. Optional AI: Google Gemini (Spring AI)

```bash
# backend build
mvn -Pgemini package          # pulls org.springframework.ai:spring-ai-starter-model-google-genai
# runtime env
EMS_AI_PROVIDER=gemini
SPRING_AI_MODEL_CHAT=google-genai
SPRING_AI_GOOGLE_GENAI_API_KEY=...    # never commit
# optional model
EMS_AI_GEMINI_MODEL=gemini-2.0-flash
```
Runs only when `ems.ai.provider=gemini`; requires API key; read-only; authorization checked first; sanitized aggregated context; never exposes secrets/PII; provider failures degrade gracefully. Without Spring AI on the classpath, `gemini` requires building `-Pgemini`; `internal` needs no external key. *Gemini compilation against Spring AI is provided under the optional profile; verification status is recorded in `DEVELOPMENT_PROGRESS.md`.*

---

## 8. Development progress & docs

- `DEVELOPMENT_PROGRESS.md` — phases, what's implemented, **actual test results**, known limitations, verification performed vs not performed.
- `ARCHITECTURE.md` — module structure, layering, security, transactions, data model, AI extensibility, deployment.
- `docs/ER_DIAGRAM.md` — ER diagram + relationships.
- `docs/API.md` — API conventions + inventory.
- `docs/DEPLOYMENT.md` — production deployment checklist.
