# Railway Environment Variables

**Preparation only; no variables are set, no secrets are created, and nothing is deployed.** Set values in Railway **service-specific Variables**, preferably Railway secret storage / references. Do not put real secrets in GitHub, `.env.example`, reports, logs, or shell output. 

**Names verified against existing Spring `@Value`, `application*.yml`, Dockerfile, Vite source, Compose, and inspected local verification.** Verify Railway-provided MySQL variable names in the actual `ems-mysql` Variables tab before wiring references; Railway version/template can inject aliases. 

Reference syntax: `${{ServiceName.VARIABLE}}`, service name `ems-mysql`, `ems-backend`, `ems-frontend`. References are evaluated by Railway; don't use shell `$VAR`, don't quote references incorrectly, don't include real secret text. 

---

## 1. `ems-frontend`

### Required for production build

| Variable | Required? | Value / Railway reference | Notes |
|---|---|---|---|
| `VITE_API_URL` | **Required** | `https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}` | **Build-time** Vite value. Public backend HTTPS origin only. No `/api`, `/api/v1`, trailing slash, `localhost`, `http`, or backend private hostname. Custom backend domain: `https://api.example.com`. Add custom domain only after DNS + approval. Changing value requires rebuild + redeploy; runtime-only change is insufficient. |
| `PORT` | Railway-provided | injected `PORT` | **Not currently read by Nginx `listen 80`.** No need to set manually; instead match public-domain target port to **80**. If a Railway `$PORT` Nginx template is used, separate approved template would be required. |
| `RAILWAY_PUBLIC_DOMAIN` | Railway-provided | e.g. `${{ems-frontend.RAILWAY_PUBLIC_DOMAIN}}` | Generated public domain; use to derive CORS on backend; no scheme in domain itself. Add `https://`. |
| `RAILWAY_PRIVATE_DOMAIN` | Railway-provided | available but **not used** | Frontend calls backend public HTTPS, not private, in this reference. |

### Public Nginx
- Container `EXPOSE 80`; `listen 80`; SPA `/` fallback; static `/assets`. Public HTTPS at Railway edge. 
- No server-side secrets in Nginx. 
- `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`; add CSP/HSTS at Railway edge after testing. 

---

## 2. `ems-backend`

### Required application variables

| Variable | Required? | Value / Railway reference | Notes |
|---|---|---|---|
| `EMS_DB_URL` | **Required** | `jdbc:mysql://${{ems-mysql.MYSQLHOST}}:${{ems-mysql.MYSQLPORT}}/${{ems-mysql.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8` | **JDBC**, not `mysql://`; don't pass `${{ems-mysql.MYSQL_URL}}`. Private `MYSQLHOST` + `MYSQLPORT`, not `MYSQL_PUBLIC_URL`. `MYSQLDATABASE` actual injected name. MySQL 8. `serverTimezone=UTC`. For verified TLS replace `useSSL=false` + `allowPublicKeyRetrieval=true` with deployment-appropriate `sslMode`, `serverSslCert`, etc. verified against connector + DB policy. `allowPublicKeyRetrieval=true` is for private non-TLS; not use it with public unencrypted MySQL. |
| `EMS_DB_USERNAME` | **Required** | `${{ems-mysql.MYSQLUSER}}` | App DB username, not hardcode `ems`, `root`, `railway`. `root` not recommended; use least privilege app account. |
| `EMS_DB_PASSWORD` | **Required secret** | `${{ems-mysql.MYSQLPASSWORD}}` | App DB password; no committed value. Use actual Railway var name. `root` password unnecessary. |
| `EMS_JWT_SECRET` | **Required secret** | generated random value in Railway secret storage | **Minimum 32 UTF-8 bytes**; recommend 48 random bytes base64 / 32+ random characters. No default. Never reuse local test value, `.env.example`, password, or committed `change-me`. |
| `SPRING_PROFILES_ACTIVE` | **Required production** | `prod` | Activates `application-prod.yml`; SQL disabled; production settings. |
| `EMS_CORS_ALLOWED_ORIGINS` | **Required production** | `https://${{ems-frontend.RAILWAY_PUBLIC_DOMAIN}}` | Comma-separated exact origins. Include generated + custom frontend domains. No `*`, no trailing `/`, no `localhost`, `http`. Redeploy if changed. No path. CORS is origin `scheme + host + port`, not URL path. |
| `PORT` | Railway-provided | injected `PORT`, normally `8080` | Spring `server.port`. Don't hardcode `8080` in Railway vars; match public-domain target to actual `PORT`. No need to set `EXPOSE`. |
| `EMS_DB_POOL_SIZE` | Optional | e.g. `5` or `10`, measure | Hikari `maximum-pool-size`. Total connections across app replicas must not exceed MySQL `max_connections`. Default app `10`. |
| `EMS_JWT_ACCESS_EXPIRATION_MINUTES` | Optional | `15` | Short-lived access token; session refresh uses refresh token. |
| `EMS_JWT_REFRESH_EXPIRATION_DAYS` | Optional | `7` | Refresh token lifetime; rotated + revocable. Adjust per security policy. |
| `EMS_JWT_ISSUER` | Optional | `ems` | Must match token issuer; don't change casually. |
| `EMS_HR_PERMISSIONS` | Optional | comma-separated subset | Valid keys `EMPLOYEE_READ`, `EMPLOYEE_WRITE`, `DEPARTMENT_READ`, `DEPARTMENT_WRITE`, `ATTENDANCE_READ`, `ATTENDANCE_WRITE`, `LEAVE_READ`, `LEAVE_APPROVE`, `REPORTS_VIEW`, `NOTIFICATIONS_READ`; empty = all HR operations; no admin-only keys. |
| `EMS_ADMIN_EMAIL` | Optional first-admin bootstrap | approved admin email | Used only when **no ADMIN exists**; lowercased; no placeholder in production. Not required if admin already created. |
| `EMS_ADMIN_PASSWORD` | Optional secret first-admin bootstrap | generated strong password | Used only when no admin; minimum 8; recommend strong; rotate after first login; if matching non-admin user exists bootstrap skipped; not printed. |
| `EMS_FLYWAY_ENABLED` | Optional | `true` production | Flyway on startup; don't set `false` unless schema externally managed + reviewed. |
| `EMS_SHOW_SQL` | Optional | `false` | Keep false; don't leak SQL / personal data; `application-prod` false. |
| `EMS_CORS...` | naming reminder | exact `EMS_CORS_ALLOWED_ORIGINS`, not `CORS_ORIGINS` | App wouldn't read other names. |
| `LOG_LEVEL_ROOT` | Optional | `INFO` | No `DEBUG` secrets; don't log env. |
| `LOG_LEVEL_EMS` | Optional | `INFO` | App logging; no tokens/passwords. |
| `LOG_LEVEL_SECURITY` | Optional | `WARN` | Security framework verbosity. |
| `TZ` | Optional | `UTC` | Container TZ; JPA + DB UTC. |

### Optional AI (not baseline; do not set secrets unless approved)
| Variable | Required only for provider | Value |
|---|---|---|
| `EMS_AI_PROVIDER` | optional | `none` recommended; `internal` no external key; `gemini` requires explicitly built `-Pgemini` + runtime config. |
| `EMS_AI_MAX_CONTEXT_RECORDS` | optional `internal`/review | `50`. |
| `EMS_AI_GEMINI_MODEL` | optional `gemini` | verified Gemini model name. |
| `SPRING_AI_MODEL_CHAT` | optional `gemini` | `google-genai`. |
| `SPRING_AI_GOOGLE_GENAI_API_KEY` | **secret** optional `gemini` | generated Gemini API key in secret storage; no commit. Currently read from `SPRING_AI_GOOGLE_GENAI_API_KEY`, not `EMS_...`. |
| `EMS_AI...` reminder | no invented keys | Only app keys listed above; `ems.ai.gemini.api-key` exists in YAML mapped to `SPRING_AI_GOOGLE_GENAI_API_KEY`, but Spring AI itself reads `spring.ai.google.genai.api-key`. |

### Railway-provided backend variables (normally not manually set)
`RAILWAY_PUBLIC_DOMAIN`, `RAILWAY_PRIVATE_DOMAIN`, `RAILWAY_SERVICE_NAME`, `RAILWAY_PROJECT_ID`, `RAILWAY_ENVIRONMENT`, `RAILWAY_ENVIRONMENT_ID`, `RAILWAY_SERVICE_ID`, `RAILWAY_DEPLOYMENT_ID`, `RAILWAY_REGION`, `RAILWAY_GIT_COMMIT_SHA`. Only `RAILWAY_PUBLIC_DOMAIN` references are needed. 

---

## 3. `ems-mysql` — Railway MySQL 8 service

Railway’s MySQL template **generates** connection variables + app user/password; don't invent values if already injected. Do not modify generated `MYSQLPASSWORD` on an initialized volume unless also securely updating DB credentials. Verify actual names + defaults. 

### Variables injected by Railway MySQL template (reference from backend)
| Variable on `ems-mysql` | Backend reference | Purpose |
|---|---|---|
| `MYSQLHOST` | `${{ems-mysql.MYSQLHOST}}` | Private host; often `ems-mysql.railway.internal`; not public host. |
| `MYSQLPORT` | `${{ems-mysql.MYSQLPORT}}` | Internal port; usually `3306`. |
| `MYSQLUSER` | `${{ems-mysql.MYSQLUSER}}` | App username. |
| `MYSQLPASSWORD` | `${{ems-mysql.MYSQLPASSWORD}}` | App user password secret. |
| `MYSQLDATABASE` | `${{ems-mysql.MYSQLDATABASE}}` | Database name; verify actual, don't assume `employee_management`. |
| `MYSQL_URL` | **not passed directly** | `mysql://...` connection string; cannot replace `jdbc:mysql://...`. Extract injected `MYSQLHOST/PORT/USER/PASSWORD/DATABASE` references. |
| `MYSQL_PUBLIC_URL` | **do not use** | Public TCP proxy; unnecessary + public DB exposure; no public access. |

### Settings for custom MySQL service only (if not using Railway template)
These are **Docker official MySQL / custom service variables**, not Railway MySQL injected names. Never set both mappings blindly.
| Variable | Scope | Value rule |
|---|---|---|
| `MYSQL_ROOT_PASSWORD` | DB secret | generated root password; only initialize fresh volume; no commit. **Not `MYSQLROOTPASSWORD`.** |
| `MYSQL_USER` | DB | app username; fresh volume. Backend `EMS_DB_USERNAME` references actual app user. |
| `MYSQL_PASSWORD` | DB secret | app password; fresh volume; backend `EMS_DB_PASSWORD`. |
| `MYSQL_DATABASE` | DB | `employee_management` if permitted; backend `EMS_DB_URL` uses `${{ems-mysql.MYSQLDATABASE}}` only if that's injected alias, otherwise `${{ems-mysql.MYSQL_DATABASE}}`. |
| `MYSQLDATABASE` | Railway alias | actual injected name preferred over guessing `MYSQL_DATABASE`. |
| `MYSQL_ROOT_HOST`, `MYSQL_ALLOW_EMPTY_PASSWORD`, `MYSQL_RANDOM_ROOT_PASSWORD`, `MYSQL_ONETIME_PASSWORD` | custom | not recommended; `MYSQL_ALLOW_EMPTY_PASSWORD` especially never. |
| `MYSQL_INITDB_SKIP_TZINFO` | custom | optional; no app requirement. |
| `RAILWAY_VOLUME_MOUNT_PATH` | DB volume | `/var/lib/mysql`. |
| `TZ` | DB | `UTC`. |
| `MYSQL_EXTRA_ARGS` / `command` / `args` | custom | optional only if Railway allows; e.g. verified `net_read_timeout`, `net_write_timeout`, `max_allowed_packet`, `max_connections`, `wait_timeout`, `innodb_buffer_pool_size`; choose values from measurements, not blindly. Don't change DB args on existing production without backup + review. |

### Recommended fresh staging database name/user mapping
```text
Service name             ems-mysql
Database                 employee_management   (only on fresh volume / permitted; otherwise use injected MYSQLDATABASE)
App username             ems_app               (only custom; otherwise use injected MYSQLUSER)
App password             generated secret      (only custom; otherwise use injected MYSQLPASSWORD)
Root password            generated secret      (only custom; root not used by backend)
Private networking       enabled
Public networking        disabled
Persistent volume        enabled, mount /var/lib/mysql, retain
MySQL version            8.0 / MySQL 8 as required; verify SELECT VERSION()
```

---

## 4. Copy-paste reference mapping (no real secrets)

### `ems-frontend`
```text
VITE_API_URL=https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}
```
Custom domain:
```text
VITE_API_URL=https://api.example.com
```

### `ems-backend`
```text
EMS_DB_URL=jdbc:mysql://${{ems-mysql.MYSQLHOST}}:${{ems-mysql.MYSQLPORT}}/${{ems-mysql.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8
EMS_DB_USERNAME=${{ems-mysql.MYSQLUSER}}
EMS_DB_PASSWORD=${{ems-mysql.MYSQLPASSWORD}}
EMS_JWT_SECRET=<Railway-generated-random-secret-32-or-more-bytes>
SPRING_PROFILES_ACTIVE=prod
EMS_CORS_ALLOWED_ORIGINS=https://${{ems-frontend.RAILWAY_PUBLIC_DOMAIN}}
EMS_JWT_ISSUER=ems
EMS_JWT_ACCESS_EXPIRATION_MINUTES=15
EMS_JWT_REFRESH_EXPIRATION_DAYS=7
EMS_DB_POOL_SIZE=10
EMS_FLYWAY_ENABLED=true
EMS_SHOW_SQL=false
EMS_AI_PROVIDER=none
LOG_LEVEL_ROOT=INFO
LOG_LEVEL_EMS=INFO
```

With custom domains:
```text
VITE_API_URL=https://app.example.com                  # on ems-frontend; rebuild
EMS_CORS_ALLOWED_ORIGINS=https://app.example.com      # on ems-backend
# backend public domain is https://api.example.com; VITE_API_URL=https://api.example.com
```

### Secret generation (instructions only; not executed here)
```bash
# Generate a random JWT secret locally in a trusted shell, paste directly into Railway secret storage; don't print/commit it.
openssl rand -base64 48
```
Do not generate + paste real secrets in chat/report. Use Railway “Generate random secret” if available. 

---

## 5. Environment hygiene

- Repository has `.gitignore` entries for `.env`, `.env.local`, `*.env`, `.env.example` allowed; **only `.env.example` contains placeholders**, no real `.env`. 
- `.env.example` values such as `change-me...`, `test-only...`, `ems_password`, local hostnames are **local examples**, never copy to Railway production. 
- Backend `EMS_DB_URL`, `EMS_DB_USERNAME`, `EMS_DB_PASSWORD`, `EMS_JWT_SECRET`, `EMS_DB...`, DB `MYSQLPASSWORD`, `MYSQL_ROOT_PASSWORD`, `EMS_ADMIN_PASSWORD`, `SPRING_AI_GOOGLE_GENAI_API_KEY` are secrets or secret-bearing connection strings. 
- `VITE_API_URL` is public build config, but don't attach backend secrets. 
- No `VITE_JWT_SECRET`, `VITE_DB_PASSWORD`, `VITE_MYSQL...`, `VITE_API_KEY`; Vite-prefixed variables ship to browser. 
- Separate staging / production secrets; never reuse local verification secrets or session test credentials. 
- Don't print `docker inspect` environment, Railway variables, `docker compose config` rendered secrets, `mysqldump` output containing data, full JWTs, login responses, or password hashes in reports. 
- Never commit `FINAL_VERIFICATION_REPORT`-style test output containing real verification data; this repo reports only test status. 
- No secrets are included in this document; `<...>` placeholders are not real values. 
