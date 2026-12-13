# Railway Staging Checklist

**Preparation checklist only. No Railway project/service, GitHub connection, deployment, secret, production database, or container action has been performed.**  
**Target:** isolated Railway **staging** project named e.g. `employee-management-staging`; services `ems-frontend`, `ems-backend`, `ems-mysql`.  
**Do not** use production DB, production volume, production secrets, production domain, production admin credentials, or production `VITE_API_URL`.  
**Explicit approval required** before each external/resource-creating or deployment action. 

---

## Phase 0 — Local readiness (already completed locally; reconfirm on exact commit)

- [ ] `FINAL_VERIFICATION_REPORT.md`, `DEVELOPMENT_PROGRESS.md`, `README.md`, `docker-compose*.yml`, `.env.example`, `.gitignore`, migrations, Dockerfiles, `application*.yml`, frontend/ backend Docker + API + CORS + JWT + health inspected. 
- [ ] Working tree reviewed; no secrets; no generated logs/test outputs; no `.env`; no `hs_err`, `target`, `node_modules`, `dist`, `tsbuildinfo`, test DB dumps. 
- [ ] `mvn test -Dspring.profiles.active=test` — actual result **85 / 85 passed** locally; re-run on commit. 
- [ ] `mvn package -DskipTests` + full test on commit; `mvn -Pgemini test-compile` only if optional AI; no Gemini live key claimed. 
- [ ] `npm test`, `npm run build`, `npm ci`; actual result **18 / 18 passed** + build; re-run. 
- [ ] Backend + frontend Docker images built locally; local Docker Compose + real MySQL + Flyway + restart + persistence verified; no production. 
- [ ] API contracts preserved; no unnecessary business-logic changes; no Flyway applied-migration edits. 

---

## Phase 1 — GitHub repository preparation

- [ ] Push / review **only after explicit approval**; don't push secrets; don't connect Railway yet. 
- [ ] Repository root `employee-management-system/`; `backend/`, `frontend/`, docs, Compose for local, `.env.example`. 
- [ ] `.gitignore` protects `.env`, `.env.local`, `*.env`, secrets, `target`, `node_modules`, `dist`, test output; `.env.example` **not** ignored; `.dockerignore`. Confirm current `.gitignore` `!.env.example`, `!frontend/.env.example`. Recommended additional hardening (not required for Railway): `.env.*` + `!.env.example`.
- [ ] No real `EMS_JWT_SECRET`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `MYSQLPASSWORD`, `EMS_ADMIN_PASSWORD`, `EMS_DB_PASSWORD`, `SPRING_AI_GOOGLE_GENAI_API_KEY`, cloud keys in history. Run `git grep`, `git log -S` / secret scanner on committed + history. Rotate immediately if ever committed. 
- [ ] Confirm no `git push`, `railway up`, `railway deploy`, `railway` service creation, `docker compose down -v`, `docker volume rm`, production `mysqldump`, `DROP`, `TRUNCATE`, `DELETE`, `Flyway repair`, `Flyway baseline`. 
- [ ] `.env.example` placeholders only; no `.env`. 
- [ ] CI: checkout; Java 21; Maven tests; Node build + test; Docker image scans; Flyway migration check on disposable MySQL 8; no production secrets in CI unless scoped staging. 
- [ ] Approval record for staging + production separated. 

---

## Phase 2 — Railway project creation (approval required; not performed)

- [ ] Create **one Railway project**; choose region; name staging. 
- [ ] Keep production environment separate; do not reuse production secrets / volume. 
- [ ] Set project cost limits / resource quotas if available; sleep policy reviewed. 
- [ ] No accidental `railway link` / repo connection to production. 
- [ ] Record service names exactly `ems-frontend`, `ems-backend`, `ems-mysql`. 

---

## Phase 3 — `ems-mysql` service configuration

- [ ] Add **Railway MySQL 8** (official MySQL Docker image if custom); name `ems-mysql`. 
- [ ] Confirm `SELECT VERSION();` = MySQL **8** not MariaDB / MySQL 8.4 incompatible assumptions / MySQL 9; app requires MySQL 8. 
- [ ] Fresh volume for staging; no restoring production; no deleting existing volume. 
- [ ] **Private networking**; **no Public Access / TCP proxy**; no `MYSQL_PUBLIC_URL`. 
- [ ] Persistent volume; `RAILWAY_VOLUME_MOUNT_PATH=/var/lib/mysql`; mount `/var/lib/mysql`; volume name / size; persistent across redeploys; never `down -v`. 
- [ ] **Backups**: enable Railway volume backups or `mysqldump` + native backup if available; backup before migrations / changes; confirm retention. 
- [ ] Discover actual injected vars `MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE`, `MYSQL_URL`; verify names not assumed. 
- [ ] DB name: use injected `MYSQLDATABASE`; on fresh permitted template set `employee_management`; don't rename DB inside initialized volume. 
- [ ] Username / password: use generated `MYSQLUSER` / `MYSQLPASSWORD`, or generated custom `MYSQL_USER` / `MYSQL_PASSWORD`; least privilege; backend not `root`. 
- [ ] Root password: only `MYSQL_ROOT_PASSWORD` for custom; generated; not backend `EMS_DB_PASSWORD`; don't print. On Railway template root var name verify. 
- [ ] `TZ=UTC`. 
- [ ] Optional tuning after baseline test: `net_read_timeout`, `net_write_timeout`, `max_allowed_packet`, `max_connections`, `wait_timeout`, `connect_timeout`, `innodb_buffer_pool_size`, `innodb_flush_log_at_trx_commit`, disk; don't blindly raise values. 
- [ ] Monitoring / logs; no secrets in logs; slow query log review; `SHOW GLOBAL STATUS LIKE 'Aborted_%'`; `SHOW VARIABLES`. 
- [ ] `mysqladmin ping`, `SELECT 1`, `SHOW CREATE TABLE`, `SHOW INDEX`, `SELECT VERSION()`. 
- [ ] `ERROR 1159` checklist in `RAILWAY_DATABASE_GUIDE.md`. 

---

## Phase 4 — `ems-backend` service configuration

### Source/build
- [ ] Railway Dockerfile deployment; repository directory `backend/`; Dockerfile `Dockerfile`; no Railway Compose prod override required. 
- [ ] Railway `RAILWAY_DOCKERFILE_PATH` only if Dockerfile not at service root; confirm semantics. 
- [ ] Build `mvn -DskipTests package` in image after CI tests; runtime Java 21. 
- [ ] `PORT` Railway injected; Spring `server.port=${PORT}`; app listens `0.0.0.0`. 
- [ ] Public domain target = actual `PORT`, normally `8080`. 
- [ ] `SPRING_PROFILES_ACTIVE=prod`. 

### Required env
- [ ] `EMS_DB_URL` = `jdbc:mysql://${{ems-mysql.MYSQLHOST}}:${{ems-mysql.MYSQLPORT}}/${{ems-mysql.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8`. 
- [ ] `EMS_DB_URL` uses private `MYSQLHOST`; **not** `MYSQL_PUBLIC_URL`, **not** `mysql://`, **not** `localhost`, **not** `mysql`, unless private hostname actual. 
- [ ] `EMS_DB_USERNAME=${{ems-mysql.MYSQLUSER}}`. 
- [ ] `EMS_DB_PASSWORD=${{ems-mysql.MYSQLPASSWORD}}`. 
- [ ] `EMS_JWT_SECRET` generated 32+ byte random; secret; not `change-me`; no local test; rotation plan. 
- [ ] `EMS_JWT_ISSUER=ems`. 
- [ ] `EMS_JWT_ACCESS_EXPIRATION_MINUTES=15`. 
- [ ] `EMS_JWT_REFRESH_EXPIRATION_DAYS=7`. 
- [ ] `EMS_CORS_ALLOWED_ORIGINS=https://${{ems-frontend.RAILWAY_PUBLIC_DOMAIN}}`. 
- [ ] No `*`, `http`, `localhost`, trailing slash. 

### Optional env
- [ ] `EMS_DB_POOL_SIZE`, tuned. 
- [ ] `EMS_HR_PERMISSIONS`, least privilege; empty=all HR per app; review. 
- [ ] `EMS_ADMIN_EMAIL`, `EMS_ADMIN_PASSWORD`, only if no admin; generated strong; rotate. 
- [ ] `EMS_FLYWAY_ENABLED=true`. 
- [ ] `EMS_SHOW_SQL=false`. 
- [ ] `LOG_LEVEL_*=INFO` / `WARN`. 
- [ ] `EMS_AI_PROVIDER=none`; optional separate AI checklist; no secrets. 

### Health + restart
- [ ] Railway `healthcheckPath=/actuator/health/readiness`. 
- [ ] Verify `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`. 
- [ ] Health check timeout / retries; start period enough for Flyway `V1 + V2`; **single initial replica**. 
- [ ] `restartPolicyType=ON_FAILURE`; `restartPolicyMaxRetries`. 
- [ ] `numReplicas=1` initially; revisit Flyway concurrent migration + scaling. 
- [ ] `shutdown` grace; DB connections close. 
- [ ] Public HTTPS generated domain; target `PORT`; no `EMS_DB_URL` `localhost`. 

---

## Phase 5 — `ems-frontend` service configuration

- [ ] Railway Dockerfile deployment; repository directory `frontend/`; Dockerfile `Dockerfile`. 
- [ ] Build `npm run build`; Nginx serve `dist`; **SPA fallback**. 
- [ ] `VITE_API_URL=https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}`. 
- [ ] **Build-time** var set on `ems-frontend`, not just `ems-backend`; changing it triggers rebuild + redeploy; no `localhost`, no `http`, no `/api/v1`, no trailing slash. 
- [ ] Custom backend domain `VITE_API_URL=https://api.example.com`; custom frontend domain added + DNS; backend CORS includes `https://app.example.com`. 
- [ ] Container `listen 80`; public-domain target `80`. 
- [ ] Public HTTPS generated domain. 
- [ ] Railway `healthcheckPath=/`. 
- [ ] Health check + `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`; add CSP + HSTS after test. 
- [ ] No backend secrets in `VITE_*`. 
- [ ] `restartPolicy=ON_FAILURE`. 

---

## Phase 6 — Domain + CORS verification

- [ ] Generated backend domain `https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}`. 
- [ ] Generated frontend domain `https://${{ems-frontend.RAILWAY_PUBLIC_DOMAIN}}`. 
- [ ] `VITE_API_URL` backend origin; `EMS_CORS_ALLOWED_ORIGINS` frontend origin. 
- [ ] `VITE_API_URL` points to backend, not `https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}/api/v1`. 
- [ ] CORS `OPTIONS` preflight `Authorization`, `Content-Type`; `GET POST PUT PATCH DELETE`. 
- [ ] `Content-Disposition`, `X-Correlation-Id`. 
- [ ] No mixed content `http`. 
- [ ] No trailing slash in `VITE_API_URL`; no `*` in CORS. 
- [ ] Redeploy frontend after `VITE_API_URL` change; redeploy backend after CORS change. 
- [ ] Custom domain generated DNS target; TLS certificate; no temporary HTTP. 
- [ ] Correct `server.forward-headers-strategy=framework`. 

---

## Phase 7 — Database migration verification (Flyway + Hibernate)

- [ ] Backend logs `Flyway`; no secrets printed. 
- [ ] Query `flyway_schema_history`. 
- [ ] `V1__initial_schema.sql` version `1`, `success=1`. 
- [ ] `V2__seed_leave_types.sql` version `2`, `success=1`. 
- [ ] No `success=0`. 
- [ ] `V1 + V2`, current version `2`. 
- [ ] Required tables `users`, `employees`, `departments`, `attendance`, `leave_types`, `leave_requests`, `refresh_tokens`, `notifications`, `audit_logs`. 
- [ ] `flyway_schema_history`. 
- [ ] `leave_types` 4 seeded: Casual Leave, Sick Leave, Earned Leave, Unpaid Leave. 
- [ ] FK + UK + index + check + created/updated. 
- [ ] `spring.jpa.hibernate.ddl-auto=validate`. 
- [ ] No auto `update`; no `drop`; no `Flyway repair`; no `baseline` on non-empty DB. 
- [ ] No failed partial `V1` assumptions; on **fresh staging** verify; on **existing DB** preflight. 
- [ ] Restart backend; `Successfully validated`, `up to date`, no reapply. 
- [ ] No migration checksum mismatch; no applied migration edited. 
- [ ] Data counts + safe verification records in isolated staging only. 

---

## Phase 8 — Browser verification

- [ ] Frontend `/login`; generated + custom domain. 
- [ ] Login Admin / HR / Employee test accounts created securely in isolated staging; no test passwords printed in repo/report. 
- [ ] Public Login; Unauthorized; Not Found; role home. 
- [ ] **Admin pages:** Dashboard, Employee Management, Add, Edit, Details, Departments, Attendance, Leave, Reports, Notifications, Settings; AI optional. 
- [ ] **HR pages:** Dashboard, Employee Management, Departments, Attendance, Leave Approval, Reports, Notifications; AI optional. 
- [ ] **Employee pages:** Dashboard, My Profile, My Attendance, My Leaves, Apply Leave, Notifications; AI optional. 
- [ ] Deep-link reload + SPA route fallback. 
- [ ] Forms validation + server errors + loading + empty + confirmation. 
- [ ] **Browser console:** no CORS, mixed-content, failed API, uncaught, 4xx/5xx caused by app misconfig; MUI + router warnings triage. 
- [ ] Session expiry + silent refresh + logout + invalid JWT + expired JWT. 
- [ ] **No secrets in browser logs.** 
- [ ] Print + CSV + Excel + report filters. 

---

## Phase 9 — API smoke testing

Use real staging token held in memory / test runner secret; don't paste into report. 

### Auth
- [ ] `POST /api/v1/auth/login` Admin / HR / Employee. 
- [ ] `POST /api/v1/auth/refresh`. 
- [ ] `POST /api/v1/auth/logout`. 
- [ ] `GET /api/v1/auth/me`. 
- [ ] invalid password; invalid + expired + tampered JWT; disabled user; logout revocation; refresh rotation. 

### Employees
- [ ] `GET /api/v1/employees`, `GET /employees/me`, `GET /employees/{id}`. 
- [ ] `POST`, `PUT`, `DELETE`. 
- [ ] `POST /employees/generate-code`. 
- [ ] create test employee; update; search; department + status filters; pagination; sorting; own profile; duplicate email + code; invalid; deactivation retains history; no cross-employee. 

### Departments
- [ ] `GET /departments`, `GET /{id}`, `POST`, `PUT`, `DELETE`. 
- [ ] `GET /{id}/employees`, `PUT /{id}/employees`, `PUT /{id}/head`, `GET /departments/stats`. 
- [ ] safe delete + reassignment; active employee block. 

### Attendance
- [ ] `POST /attendance/check-in`, `POST /attendance/check-out`. 
- [ ] `GET /attendance`, `GET /attendance/my`, `GET /attendance/today`, `GET /attendance/employee/{employeeId}`, `GET /attendance/summary`. 
- [ ] `POST /attendance`. 
- [ ] PRESENT / ABSENT / HALF_DAY / LEAVE; check-out after check-in; duplicate; monthly; scope. 

### Leave
- [ ] `POST /leaves`, `GET /leaves`, `GET /leaves/my`, `GET /leaves/types`, `GET /leaves/balance`. 
- [ ] `PUT /{id}/approve`, `PUT /{id}/reject`, `PUT /{id}/cancel`. 
- [ ] apply; approval; rejection; cancellation; overlap; dates; no self-approval; balance; attendance sync. 

### Dashboards + reports + notifications + AI
- [ ] `GET /dashboard/admin`, `/dashboard/hr`, `/dashboard/employee`. 
- [ ] `GET /reports/employees`, `/employees/department-wise`, `/employees/status`, `/attendance`, `/attendance/monthly`, `/leaves`, `/leave`. 
- [ ] `format=json|csv|excel`; filters; `Content-Disposition`. 
- [ ] `GET /notifications`, `/unread-count`, `PUT /{id}/read`, `PUT /read-all`. 
- [ ] `POST /ai/ask`, provider `none`; no secrets. 
- [ ] `GET /v3/api-docs`, `/swagger-ui/index.html`. 
- [ ] **Swagger `bearerAuth`**; test every discovered operation per final verification; don't claim operations not run. 

### Logs
- [ ] Backend `ERROR`, `Exception`, `WARN`. 
- [ ] Flyway / Hikari / JPA startup. 
- [ ] MySQL `ERROR`, `Aborted`, `Got timeout reading communication packets`. 
- [ ] Nginx errors. 
- [ ] Frontend + browser. 
- [ ] Confirm logs don't contain `EMS_JWT_SECRET`, DB passwords, Bearer tokens, JWT, `Authorization`, refresh tokens, passwords, API keys, unnecessary PII. 
- [ ] `server.error.include-message=never`, stacktrace never. 

---

## Phase 10 — Restart + persistence verification

- [ ] Before restart record safe row counts + verification marker in **isolated staging**. 
- [ ] Redeploy app services **without removing volume**. 
- [ ] Restart `ems-backend` + `ems-frontend`. 
- [ ] Restart `ems-mysql`; wait `mysqladmin ping`; wait backend readiness. 
- [ ] Flyway `success=1`; `V1 + V2`; no reapply. 
- [ ] Verification records + counts retained. 
- [ ] No volume recreation; no `down -v`; no `docker volume rm`. 
- [ ] Re-login + API + frontend. 
- [ ] Container restart policy recovered `ERROR 1159` or finding documented. 

---

## Phase 11 — Backup + restoration

- [ ] Backup before any migration / configuration change. 
- [ ] `mysqldump --single-transaction --routines --triggers` or Railway native backup; output to protected location, not repo. 
- [ ] Verify backup file non-empty + checksum. 
- [ ] Restore into **separate empty verification DB / volume**, not existing; no overwrite. 
- [ ] Verify schema + Flyway + row counts + app against restored copy. 
- [ ] Confirm `mysqldump` invocation reads password from secure env / `MYSQL_PWD`, doesn't print it; password on CLI `-pVALUE` avoided. 
- [ ] Point-in-time recovery if enabled + tested. 
- [ ] Retention + encryption + access review. 
- [ ] Runbook + restore approval. 
- [ ] No existing records deleted. 

---

## Phase 12 — Security review

- [ ] Secret scan GitHub + repo + history + Railway vars + logs + Docker image. 
- [ ] `EMS_JWT_SECRET` random 32+ bytes; not shared local/prod; secret rotation. 
- [ ] DB passwords generated + scoped + not exposed; private DB; no public proxy. 
- [ ] HTTPS generated + custom; HSTS; CSP; `X-Frame-Options`; `X-Content-Type-Options`; Referrer-Policy. 
- [ ] CORS exact; no credentials wildcard. 
- [ ] `SPRING_PROFILES_ACTIVE=prod`. 
- [ ] Error responses + logs safe. 
- [ ] RBAC + employee scope + HR restrictions retest. 
- [ ] `localStorage` review + XSS + `HttpOnly Secure SameSite` recommendation + CSRF if migrating. 
- [ ] Public Swagger restricted for production if required. 
- [ ] Rate limiting + lockout + MFA + secret rotation + incident response. 
- [ ] No production deployment. 

---

## Phase 13 — Staging sign-off

- [ ] All local tests re-run on deployed commit. 
- [ ] All Railway health checks. 
- [ ] MySQL + Flyway + schema. 
- [ ] Admin / HR / Employee. 
- [ ] Core workflows. 
- [ ] CORS + HTTPS + console + logs. 
- [ ] Persistence. 
- [ ] Backup + restore. 
- [ ] Security. 
- [ ] Findings documented honestly in `FINAL_VERIFICATION_REPORT.md` or new staging report; no claims without execution. 
- [ ] Known issues + rollback + recovery. 
- [ ] Review production requirements in `RAILWAY_DEPLOYMENT_PLAN.md`. 
- [ ] **Explicit production approval obtained separately; not implied by staging readiness.** 

**Stop after staging preparation / verification.** No Railway CLI commands or deployment are part of this checklist unless separately approved.
