# Railway Deployment Plan — Employee Management System

**Status:** Preparation only. **No Railway project/service has been created, no GitHub repository has been connected, no deployment has been run, no secrets have been committed, and no production database has been accessed or modified.**  
**Approval gate:** Obtain explicit approval before creating Railway resources, connecting GitHub, deploying, exposing services, changing production data, or changing production environment variables.

## 1. Target architecture

```mermaid
flowchart LR
    Browser[HTTPS browser] --> Frontend[ems-frontend\nReact + Vite + Nginx\nPublic HTTPS]
    Frontend --> Backend[ems-backend\nJava 21 + Spring Boot\nPublic HTTPS]
    Backend --> Database[(ems-mysql\nMySQL 8\nPrivate networking + persistent volume)]
    Backend -. Flyway on startup .-> Database
```

One **Railway project**, three services:

| Service name | Source / build | Public exposure | Networking | Persistence |
|---|---|---|---|---|
| `ems-frontend` | Repository directory `frontend/`; existing `Dockerfile`; build `npm run build`; serve `dist` with Nginx | Public HTTPS generated + optional custom domain | Calls `ems-backend` public HTTPS; no backend secrets in browser | None required for app; assets baked into image |
| `ems-backend` | Repository directory `backend/`; existing `Dockerfile`; Java 21 + Spring Boot | Public HTTPS generated + optional custom domain | Connects to `ems-mysql` over Railway **private networking**; receives `PORT`; private DNS `${{ems-mysql.MYSQLHOST}}` | No required local disk; state in MySQL |
| `ems-mysql` | Railway **MySQL 8** service / official MySQL Docker image | **Private only**; no `MYSQL_PUBLIC_URL` / public TCP proxy | `MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE`, `MYSQL_URL` supplied by Railway; private hostname `ems-mysql.railway.internal` or injected `MYSQLHOST` | Persistent volume mounted at `/var/lib/mysql`; retain volume across redeploys; never remove |

**Do not** rename services inconsistently; reference variables below assume exactly `ems-frontend`, `ems-backend`, `ems-mysql`.  
**Do not** use Railway `MYSQL_PUBLIC_URL`; it exposes public access unnecessarily.  
**Do not** route frontend API calls to `localhost`; production `VITE_API_URL` must be `https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}` or the custom backend HTTPS domain.

## 2. What was inspected (no values assumed)

| Area | Finding in existing project |
|---|---|
| Backend `backend/Dockerfile` | Multi-stage `maven:3.9.9-eclipse-temurin-21` → `eclipse-temurin:21-jre-alpine`; Java **21**; non-root `ems`; jar `app.jar`; `ENTRYPOINT java -XX:MaxRAMPercentage=75.0 -jar app.jar`; `EXPOSE 8080` (Railway uses injected `PORT`, not hardcoded `8080`, at runtime); built locally. `mvn -DskipTests package` used in image; CI/staging should run tests before image. |
| Frontend `frontend/Dockerfile` | Multi-stage Node 22 Alpine + `npm ci` (fallback `npm install`) + `npm run build`; `ARG VITE_API_URL`, `ENV VITE_API_URL`; copies `dist`; Nginx; SPA `try_files ... /index.html`; static cache; `EXPOSE 80`; health `GET /`; built locally. |
| Frontend API | `frontend/src/api/client.ts`; `API_BASE_URL = import.meta.env.VITE_API_URL ?? http://localhost:8080`; `API_V1 = API_BASE_URL... + /api/v1`; Bearer access token; `/auth/refresh`; `Content-Type`. **Vite env is inlined at build time.** Railway service variables are available during build; changing `VITE_API_URL` triggers rebuild/redeploy; it is not read at container runtime. Production **must** set nonempty HTTPS backend origin. |
| Nginx | Container listens `listen 80`, `server_name _`, SPA fallback, `/assets` immutable cache; security `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`. Railway terminates public HTTPS. **Current unmodified image target port = `80`.** It does not require `$PORT`; set Railway public-domain target port to `80`. (Railway’s alternate `$PORT` Nginx template is not necessary.) |
| Backend `application.yml` | `server.port=${PORT:8080}`; no `server.address` restriction (Spring Boot default listens on `0.0.0.0`; verified in Docker); `spring.datasource.url=${EMS_DB_URL...}`; `spring.datasource.username=${EMS_DB_USERNAME}`; `spring.datasource.password=${EMS_DB_PASSWORD}`; `EMS_DB_POOL_SIZE`; `spring.jpa.hibernate.ddl-auto=validate`; `spring.jpa.open-in-view=false`; UTC; Hikari `maximum-pool-size`, `connection-timeout=20s`. |
| Production `application-prod.yml` | Activated with `SPRING_PROFILES_ACTIVE=prod`; `server.forward-headers-strategy=framework`; SQL output disabled; otherwise inherits production-required env; no secrets. |
| CORS | `ems.cors.allowed-origins=${EMS_CORS_ALLOWED_ORIGINS...}`; comma-separated exact origins; `GET POST PUT PATCH DELETE OPTIONS`; `Authorization`, `Content-Type`, `X-Correlation-Id`, `X-Requested-With`; exposed `Content-Disposition`, `X-Correlation-Id`; **credentials disabled** (JWT Bearer, no browser cookies); `/api/**`, Swagger paths. **No trailing slash**; include generated + custom frontend origins. |
| JWT | `EMS_JWT_SECRET`, minimum **32 bytes**, no committed/default secret; HS256; `EMS_JWT_ISSUER=ems`; `EMS_JWT_ACCESS_EXPIRATION_MINUTES=15`; `EMS_JWT_REFRESH_EXPIRATION_DAYS=7`; stateless; BCrypt; refresh tokens persisted as SHA-256 hashes; protected paths; no secret printed. |
| Health | Actuator `health,info`; `/actuator/health`; `/actuator/health/liveness`; `/actuator/health/readiness`; `/actuator/info`; DB health; probes enabled; health details only when authorized; health + probes public at Spring Security; Docker health `wget`. Railway health check recommended `/actuator/health/readiness`, timeout + retries set in Railway; verify actual Railway checks **container port + public target port**. Frontend `/`. |
| Flyway | `EMS_FLYWAY_ENABLED=true`; `spring.flyway.locations=classpath:db/migration`; `validate-on-migrate=true`; `baseline-on-migrate=true`; `V1__initial_schema.sql`; `V2__seed_leave_types.sql`; no repeatable schema auto-create; no secrets in migrations; MySQL 8 InnoDB UTF-8MB4. `V1` + `V2` previously applied + restart-verified on isolated MySQL 8, not on Railway. |
| Database | `employees`, `departments`, `users`, `attendance`, `leave_types`, `leave_requests`, `refresh_tokens`, `notifications`, `audit_logs`, Flyway history; unique + FK + check + index; `/var/lib/mysql` in local production-style Compose; no DB password hardcoded. |
| Existing local Compose | `docker-compose.yml`, `docker-compose.prod.yml`, `docker-compose.dev.yml`, `.env.example`, `.gitignore`. **Railway preparation does not alter local Compose.** Local prod removes DB/backend public ports, but frontend intentionally loopback; Railway uses its own generated public HTTPS domains instead. |

## 3. Railway-compatibility findings

### Compatible as-is
- Java 21 + Spring Boot 3.5 Dockerfile; no Java version change.
- Dockerfile builds on Railway Linux `amd64`; no host-specific volumes or privileged commands.
- `PORT` backend; `0.0.0.0`; production profile; private MySQL; Flyway; `ddl-auto=validate`.
- Frontend Vite production build; Nginx SPA; correct IPv4 `127.0.0.1` container healthcheck; generated HTTPS + CORS + `VITE_API_URL`.
- Frontend container port `80`; backend container port Railway `PORT`, normally `8080`, mapped by Railway to generated domain; **match actual Railway domain target port**.
- Externalized secrets; no `.env` required in repo; `.gitignore` protects local secrets; safe `.env.example`.
- Restart on failure can recover transient startup failures; backend does not need to be on same network namespace as MySQL if private DNS + `MYSQLHOST/PORT` are correct.

### Requires explicit Railway configuration (not a code defect)
1. `VITE_API_URL` must be set **before frontend build**, to public backend HTTPS origin (no `/api`, no `/api/v1`, no trailing slash). Current source fallback `http://localhost:8080` would otherwise build a production bundle pointing to localhost. **No hardcoded localhost production value will be introduced.**
2. `EMS_CORS_ALLOWED_ORIGINS` must contain exact public frontend HTTPS origin(s); generated domain + custom domain. Redeploy backend after change if needed.
3. `EMS_DB_URL` must be **JDBC MySQL**, not Railway `MYSQL_URL` (`mysql://...`). Build `jdbc:mysql://MYSQLHOST:MYSQLPORT/MYSQLDATABASE?...`; references in §Railway env. `MYSQL_URL` cannot be passed unchanged.
4. `EMS_DB_USERNAME` / `EMS_DB_PASSWORD` map from Railway MySQL generated `MYSQLUSER` / `MYSQLPASSWORD`, not from a committed `.env`. Use actual injected names on `ems-mysql`; verify Railway template.
5. Database name / user / password: actual injected `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`. If custom MySQL service is used instead of Railway template, separately supply `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` **on that DB service only**. Do not rotate a generated app password after MySQL volume initialization unless you also update the MySQL user in a controlled admin procedure.
6. Persistent volume on `ems-mysql`, mount `/var/lib/mysql`, `RAILWAY_VOLUME_MOUNT_PATH=/var/lib/mysql` if required by template. Volume is independent of app redeploys; **do not delete**. Railway MySQL env vars only initialize a fresh empty volume; existing volumes are not reconfigured merely by changing env.
7. MySQL `ems-mysql` must run **MySQL 8**, not MySQL 8.4 / MariaDB / MySQL 9; verify `SELECT VERSION();`. Keep `serverTimezone=UTC`, `characterEncoding=UTF-8`, `allowPublicKeyRetrieval=true`, `useSSL=false` for **private** Railway network, or enable verified TLS instead if security policy requires. No public DB.
8. Railway domain target ports: frontend `80`, backend `8080` unless Railway injects a different `PORT`; inspect actual `PORT` log + domain settings. `EXPOSE` alone does not guarantee mapping. No `FRONTEND_PORT`, `BACKEND_PORT`, `MYSQL_PORT` local Compose variables needed on Railway unless explicitly documented.
9. `EMS_ADMIN_EMAIL` + `EMS_ADMIN_PASSWORD` optional. AdminBootstrap creates first `ADMIN` **only if no admin exists**, password minimum 8; generate strong secret; rotate after first login. If an admin already exists it does nothing. No `HR` is auto-created; create HR in application/DB only through approved admin procedures, not hardcode.
10. `EMS_HR_PERMISSIONS` optional comma-separated subset; empty = all HR operations; admin-only remains closed. No unrestricted HR default at security layer beyond app’s documented permission logic.
11. `EMS_AI_PROVIDER=none` recommended for baseline. Optional `internal` needs no external key. **Gemini is not active in current Dockerfile**; optional `-Pgemini` build + `SPRING_AI_MODEL_CHAT=google-genai` + `EMS_AI_PROVIDER=gemini` + `SPRING_AI_GOOGLE_GENAI_API_KEY` + model only after separate review. No AI key needed for target baseline.

### Gaps / staging checks (not silently claimed solved)
- **No in-app Flyway retry loop.** Current app uses Flyway at startup and process restart; Railway `restartPolicyType=ON_FAILURE` (+ max retries) is recommended. Flyway Spring properties `spring.flyway.connect-retries`, `connect-retries-interval`, `lock-retry-count` exist in dependency but are **not enabled in `application.yml`**. Hikari initial fail-fast can also fail before Flyway. Do not claim built-in retry. 
- Previously observed **`ERROR 1159` `Got timeout reading communication packets`** on one constrained first-start attempt; restart completed `V1 + V2`, separate restarts clean. **Root cause not proven.** See `RAILWAY_DATABASE_GUIDE.md` §5. 
- `spring.flyway.baseline-on-migrate=true` must not be used to silently baseline a populated DB without inspection; Railway **fresh** DB is target, existing DB requires preflight.
- Public Swagger + `/v3/api-docs` + `/swagger-ui/**` are currently `permitAll`. Keep for staging only if intended; **restrict at reverse proxy / harden app for production**. 
- Browser refresh + access tokens are stored in `localStorage`, not HTTP-only cookies; accepted existing design but production review recommends hardening; CSP must reduce XSS impact. 
- No in-app rate limiting / account lockout / MFA / HSTS app config; Railway edge TLS + reverse proxy policies can add controls; public API rate limits recommended. 
- No production backup/restore rehearsal on Railway yet; volume backups + tested restore required. 
- No live Railway staging verification; local Docker + real MySQL verification is not evidence of Railway networking, region, memory, disk, MySQL version, or first-start behavior.

## 4. Service-by-service preparation

### `ems-frontend`
- Source directory `frontend`, Dockerfile `Dockerfile`, no Railway Compose override.
- Build args / service variable `VITE_API_URL=https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}`; replace with custom backend domain if used; ensure `https://`, no trailing slash.
- `PORT` injected but current Nginx listens `80`; set generated/custom domain target `80`. Public HTTPS on Railway. `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy`, SPA fallback; add CSP + HSTS at edge after testing.
- No `VITE_*` secrets; only public backend URL. `VITE_API_URL` is not server secret but controls browser destination. 
- Generated domain creation + custom domain DNS (`CNAME`, Railway-provided target; apex per instructions) only after approval. 
- Health `/`; verify login + deep-link reload + API `OPTIONS` + browser console + no mixed content.

### `ems-backend`
- Source directory `backend`, Dockerfile `Dockerfile`, `SPRING_PROFILES_ACTIVE=prod`, `PORT` Railway injected.
- `EMS_DB_URL`, `EMS_DB_USERNAME`, `EMS_DB_PASSWORD`, `EMS_JWT_SECRET`, CORS, JWT issuer/expiry, admin bootstrap, optional HR/AI. 
- `EMS_DB_URL` host = `${{ems-mysql.MYSQLHOST}}`, port = `${{ems-mysql.MYSQLPORT}}`, db = `${{ems-mysql.MYSQLDATABASE}}`. Private, not `MYSQL_PUBLIC_URL`. 
- Public HTTPS generated + custom; match `EMS_CORS_ALLOWED_ORIGINS`. 
- Health check `/actuator/health/readiness`; `/actuator/health/liveness`; `/actuator/health`. 
- `restartPolicyType=ON_FAILURE`, `restartPolicyMaxRetries`; `numReplicas=1` initially (Flyway + in-memory none; app itself can scale after migration strategy review; avoid concurrent first migration). `sleepApplication=false` not recommended. 
- Logs sanitized; don't print env; don't enable `EMS_SHOW_SQL=true` production. 
- Build tests in CI/staging before deploy; `mvn test -Dspring.profiles.active=test`; `mvn package`.

### `ems-mysql`
- Railway MySQL 8; private; persistent `/var/lib/mysql`; no public proxy; name `ems-mysql`; retain volume; no DB volume deletion; backup before changes. 
- Actual `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLHOST`, `MYSQLPORT`, `MYSQL_URL`; `MYSQLROOTPASSWORD` only if custom service uses it; verify injected names. 
- Recommended `TZ=UTC`; `MYSQLDATABASE=employee_management` if template permits on a **fresh** volume; if template already created `railway`, map `MYSQLDATABASE` actual value rather than rename.
- `RAILWAY_VOLUME_MOUNT_PATH=/var/lib/mysql`; volume size; `max_connections`, memory/disk sizing; backups + PITR if available; monitoring. 
- `MYSQL_ROOT_PASSWORD`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_DATABASE` are Docker-official-image names only for custom service; do not confuse with Railway-injected `MYSQL*`. 

## 5. Environment mapping

Complete variable inventory, references, secrets, optional variables: **`RAILWAY_ENVIRONMENT_VARIABLES.md`.**

Recommended backend core (names are exact app keys; values are references, not real secrets):

```text
EMS_DB_URL=jdbc:mysql://${{ems-mysql.MYSQLHOST}}:${{ems-mysql.MYSQLPORT}}/${{ems-mysql.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8
EMS_DB_USERNAME=${{ems-mysql.MYSQLUSER}}
EMS_DB_PASSWORD=${{ems-mysql.MYSQLPASSWORD}}
EMS_JWT_SECRET=<secret-manager generated 32+ byte random value>
SPRING_PROFILES_ACTIVE=prod
EMS_CORS_ALLOWED_ORIGINS=https://${{ems-frontend.RAILWAY_PUBLIC_DOMAIN}}
```

Recommended frontend:

```text
VITE_API_URL=https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}
```

Recommended restart + health (Railway service settings; syntax name verified in UI at deployment time):

```text
restartPolicyType=ON_FAILURE
restartPolicyMaxRetries=5
healthcheckPath=/actuator/health/readiness   # backend
healthcheckPath=/                            # frontend
```

**No real secret values in repository, shell transcripts, reports, logs, or `.env.example`.**

## 6. Flyway + Hibernate migration sequence

1. Confirm repository `backend/src/main/resources/db/migration/V1...`, `V2...`; no schema edits outside Flyway; run tests; inspect migration checksums. 
2. Backup + verify restore on **separate** DB if existing; for fresh staging no backup restore test still required. 
3. On **fresh empty** `ems-mysql`, backend startup runs Flyway `V1`, `V2`; `V1` creates tables + FKs + indexes + constraints, `V2` seeds 4 leave types; `flyway_schema_history`. `V1 + V2` locally verified. 
4. Verify `SELECT version,success,description FROM flyway_schema_history ORDER BY installed_rank;`; `V1=1 V2=1`, no failed `success=0`, current version `2`. 
5. Verify required tables + columns + FK + unique + index; Hibernate `validate` passes; app `/actuator/health/readiness`; no pending migration. 
6. On restart, Flyway `Successfully validated`, `up to date`, no reapply; data counts + verification records retained (only test in isolated staging, not production). 
7. Future schema changes add **new `Vn__name.sql`**, never edit applied migration; expand/contract; forward-only; no `down`; no `Flyway repair` / `baseline` without inspection + backup. 
8. **Existing DB preflight:** inventory `flyway_schema_history`, tables, `flyway_schema_history.schema_name`, applied checksums, actual MySQL version, backup. Do not point at production; no `baseline` blindly. 
9. **No Hibernate `ddl-auto=update`; no data deletion.**

## 7. Staging plan

See `RAILWAY_STAGING_CHECKLIST.md`. Recommended sequence:
1. Prepare GitHub repo + `.gitignore` + `.env.example` + CI tests; no secrets. 
2. Create isolated Railway staging project only after approval. 
3. Add MySQL 8 `ems-mysql` + volume + backups; no public. 
4. Add backend + frontend Dockerfile services + private networking + generated HTTPS + health. 
5. Set env references + generated secrets in Railway secret storage; verify nothing in logs. 
6. Set `VITE_API_URL` + CORS matching generated domains; redeploy frontend after changing `VITE_API_URL`. 
7. Deploy **staging** only after explicit approval; capture first-start MySQL + Flyway logs; resolve `ERROR 1159` without `Flyway repair`. 
8. Verify migrations + schema + health + Swagger + Admin/HR/Employee + employee/department/attendance/leave + reports + notifications + RBAC + isolation + persistence + backup restore + console + logs. 
9. Repeat on custom domains + production hardening. 
10. Separate explicit approval for production; no commands run by this document.

## 8. Rollback + incident rules

- App rollback redeploys previous known-good image; Flyway migrations are forward-only; **schema + data rollback requires backup/PITR or a new corrective migration + approval.** 
- Never `docker compose down -v`, `railway volume delete`, `docker volume rm`, `DROP`, `TRUNCATE`, `Flyway repair`, `Flyway baseline`, or `DELETE` existing data. 
- Never stop existing containers as part of this preparation. 
- Keep `VITE_API_URL`, CORS, DB URL, JWT secret, admin credentials correctly scoped; don't rotate JWT secret without planning invalidation; don't overwrite `MYSQLPASSWORD` on initialized volume. 
- On suspected secret exposure, rotate secret + revoke sessions + inspect logs + redeploy; don't print old secret. 
- On `ERROR 1159`, stop guessing; inspect DB logs + `SHOW VARIABLES` + `SHOW GLOBAL STATUS` + `flyway_schema_history`; test on isolated fresh staging; don't alter existing DB. 

## 9. Final changes for this preparation task

Only new documentation created:

1. `RAILWAY_DEPLOYMENT_PLAN.md`
2. `RAILWAY_ENVIRONMENT_VARIABLES.md`
3. `RAILWAY_STAGING_CHECKLIST.md`
4. `RAILWAY_DATABASE_GUIDE.md`
5. `RAILWAY_SECURITY_REVIEW.md`

No backend/frontend business logic, API contracts, Dockerfiles, Compose files, Spring config, Flyway migrations, application data, volumes, containers, remote repository, or production environment was changed. No Railway CLI action or deployment command was run.
