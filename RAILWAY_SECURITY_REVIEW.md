# Railway Security Review

**Scope:** Static inspection of existing source + Docker + Compose + Flyway + docs + verified local test report; Railway-specific recommendations. **No Railway security settings were checked, no secrets printed, no secret scans requiring external upload, no production access, no live Railway test.**  
**Final verdict:** Baseline application has strong local verification, but **production Railway release requires explicit production approval + remaining hardening + actual staging security checks.** 

---

## 1. Secrets review

### Verified in repository/config
- `.gitignore` protects `.env`, `.env.local`, `*.env`, `.env.local`, `backend` test outputs, build output; `!.env.example`, `!frontend/.env.example`. **Only `.env.example` placeholders**; no committed `.env`. 
- `application.yml`, `application-prod.yml`, `application-dev.yml`, Compose, Dockerfiles don't hardcode real secrets. 
- Backend `EMS_JWT_SECRET`, `EMS_DB_USERNAME`, `EMS_DB_PASSWORD`, `EMS_ADMIN_PASSWORD`, optional AI key; DB `MYSQLPASSWORD`, `MYSQL_ROOT_PASSWORD`, `MYSQL_PASSWORD`, `EMS_DB_PASSWORD`. 
- `EMS_DB_URL` can contain credentials? App uses separate username/password; keep connection URL query params secret-free. 
- `.env.example` values are explicitly `change-me`, `test-only`, `ems_password`, etc. for local, **not real secrets**; don't copy to Railway. 
- No real secrets in `FINAL_VERIFICATION_REPORT.md`, verification reports, test output; verification generated secrets were process/temp outside repo. 
- No `VITE_*` secrets; frontend receives only `VITE_API_URL`. 

### Railway secret handling
- Put secrets in Railway **service Variables** / secret storage, not GitHub, docs, Docker build args unless public. 
- `VITE_API_URL`, `EMS_DB_URL` references, `EMS_DB_USERNAME`, `EMS_DB_PASSWORD`, `EMS_JWT_SECRET`, `MYSQLPASSWORD`, `MYSQL_ROOT_PASSWORD`, `MYSQL_PASSWORD`, `EMS_ADMIN_PASSWORD`, `SPRING_AI_GOOGLE_GENAI_API_KEY`, other API keys are sensitive. 
- `EMS_DB_URL` itself shouldn't contain `user:password@`; app uses `EMS_DB_USERNAME` + `EMS_DB_PASSWORD`. 
- Generate `EMS_JWT_SECRET` random **32+ bytes**, recommend 48 bytes; `openssl rand -base64 48` in trusted shell; don't execute / print in report. 
- Generate DB passwords + root passwords + admin password; least privilege; separate staging / production. 
- Never name a secret `VITE_*`, `NEXT_PUBLIC_*`, `PUBLIC_*`. 
- Never print `docker inspect`, rendered `docker compose config`, Railway env, `mysqldump`, login response, JWT, refresh token, `Authorization`, password hash. 
- Secrets committed accidentally must be rotated + history scrubbed + audit; don't just delete line. 

### Scan checklist
- [ ] `git grep -nEi 'password|secret|token|api.?key'` results inspected; only placeholders / code references. 
- [ ] `git log -S` + secret scanner. 
- [ ] `find . -name '.env*'`, `hs_err`, test dumps; `.env.example` only. 
- [ ] Build output `dist` scan `grep -R` for actual secret + `VITE_API_URL` value + localhost. 
- [ ] Image scan. 
- [ ] Railway logs scan. 
- [ ] No verification test credentials reused. 

---

## 2. JWT + session security

### Existing verified controls
- **BCrypt** passwords cost **12**; no plaintext; `PasswordEncoder`. 
- JWT **HS256** `SecretKey`; secret externalized + no default; `secret.getBytes(UTF_8)`; **minimum 32 bytes**; `EMS_JWT_SECRET` required; fail startup if blank/short. 
- Claims `sub=email`, `userId`, `role`, `email`, `jti`, `iat`, `exp`, `iss`. 
- Signature + expiry + issuer verified; invalid/expired/tampered/wrong-secret/wrong-issuer rejected. 
- `JwtAuthenticationFilter` clears stale context; rejects no token? No token leaves empty context; protected paths return `401`; doesn't reject public. 
- Enabled user reloaded from DB; disabled employee rejected; unknown user rejected. 
- Access token `15m`. 
- Refresh tokens opaque **256-bit**; **SHA-256 stored**, raw token returned once; expiry `7d`; **rotation**; old revoked; reuse rejected; logout revoked; revocation on employee deactivation. 
- Stateless; `@PreAuthorize`, `Role` `ADMIN/HR/EMPLOYEE`, `PermissionService`. 
- CSRF disabled because Bearer + no server session + no cookies. 
- Correlation + safe `ApiError`; `server.error.include-message=never`, `include-stacktrace=never`. 

### Railway verification
- [ ] `EMS_JWT_SECRET` strong random; not reused; no output. 
- [ ] `EMS_JWT_ISSUER=ems`; expiration reviewed. 
- [ ] HTTPS only; token transit protected. 
- [ ] CORS restricted. 
- [ ] `Secure`, `HttpOnly`, `SameSite` cookie migration if moving from `localStorage`. 
- [ ] CSP to reduce XSS. 
- [ ] Refresh token revocation / session admin incident procedure. 
- [ ] Rotate `EMS_JWT_SECRET` plan; all access tokens invalid; refresh review + revocation; redeploy. 

### Remaining gap: browser token storage
Currently `frontend/src/api/client.ts` stores **access + refresh tokens in `localStorage`.** This was verified, not silently upgraded. XSS could read tokens. Because CORS credentials are false, it's Bearer not cookie auth. **Production hardening recommendation:** backend issues `HttpOnly + Secure + SameSite=Strict/Lax` refresh cookie; CSRF + `Origin` checks + `__Host-` cookie + rotation + `SameSite`; keep access token in memory; CSP; short expiry; logout revocation. If accepted localStorage for staging, document risk + XSS controls. No production claim. 

---

## 3. HTTPS + network boundary

### Railway target
- Public `ems-frontend` + `ems-backend` **HTTPS** generated/custom; Railway edge TLS; `https://` `VITE_API_URL`; no `http`. 
- `EMS_CORS_ALLOWED_ORIGINS` `https://frontend-domain`; exact; no `*`. 
- `server.forward-headers-strategy=framework`. 
- Frontend + backend + MySQL one Railway project. 
- **MySQL private only**; no public TCP proxy; `MYSQL_PUBLIC_URL` unused. 
- `MYSQLHOST` private; not `localhost`. 
- No hardcoded localhost in production `VITE_API_URL`; currently `API_BASE_URL` has development fallback `http://localhost:8080`, but Railway **must set** `VITE_API_URL`. We are not introducing a production hardcoded localhost. 
- No production debug `EMS_SHOW_SQL`. 
- Frontend `Content-Security-Policy`, `Strict-Transport-Security`, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cross-Origin-Opener-Policy`, `Cross-Origin-Resource-Policy`. 
- Nginx currently has `nosniff`, `SAMEORIGIN`, `Referrer-Policy`; HSTS + CSP not in-app; Railway edge HSTS + CSP required. 
- Rate limit `/api/v1/auth/login`, `/api/v1/auth/refresh`, reports/export + AI. 
- Request size + timeouts + proxy buffer. 
- `X-Correlation-Id`, sanitized logs. 

---

## 4. CORS verification

- `CorsConfig.allowedOrigins`, comma-trim, `setAllowedOrigins`, no wildcard. 
- `setAllowCredentials(false)`. 
- Methods `GET POST PUT PATCH DELETE OPTIONS`. 
- Request headers `Authorization`, `Content-Type`, `X-Correlation-Id`, `X-Requested-With`. 
- Exposed `Content-Disposition`, `X-Correlation-Id`. 
- `OPTIONS` permitAll. 
- `/api/**`, Swagger. 
- Set `EMS_CORS_ALLOWED_ORIGINS=https://${{ems-frontend.RAILWAY_PUBLIC_DOMAIN}}`, plus custom `https://app.example.com`. 
- No trailing slash, no `/api`. 
- `VITE_API_URL=https://${{ems-backend.RAILWAY_PUBLIC_DOMAIN}}`, no trailing slash. 
- Redeploy appropriate service. 
- Verify preflight + actual request + `OPTIONS`, no mixed content. 

---

## 5. Authorization + data isolation

### Verified local
- Admin all modules. 
- HR restricted HR operations; `PermissionService.HR_OPERATIONS`, `EMS_HR_PERMISSIONS`; cannot access admin-only `@PreAuthorize hasRole('ADMIN')` / required routes. 
- HR permissions configurable; don't set wildcard. 
- Employee self `GET /employees/me`, own id, own attendance, own leave, own balance, own dashboard, own notifications; cancel own pending; apply own; cannot read other `employeeId`, `attendance`, `leave`, `summary`, `reports`, `admin`; no org list. 
- Employee cannot self-approve / reject; `approvedBy != owner`. 
- Approver ADMIN/HR checks controller; no self; employee can't elevate `role` in payload. 
- Employee create payload doesn't accept `role`; employee update doesn't accept `userId`, `employeeCode`? employeeCode update restricted admin/HR. 
- Disabled + soft-deleted; references; `audit`. 
- Unique employee + attendance + leave + auth; conflict + validation + safe error. 
- Attendance + leave + employee + department transactions. 
- Attendance + leave validation. 
- No AI bypass; read-only. 

### Railway verification
- [ ] Recreate Admin / HR / Employee in **isolated staging**; test cross-tenant-like cross-employee isolation; no production test data. 
- [ ] Test HR permission subset. 
- [ ] Test `employeeId`, `departmentId`, `managerId`, `approvedBy`, `userId`, `role` injection. 
- [ ] Test disabled user + revoked session. 
- [ ] Test logout + expired + invalid JWT + `OPTIONS`. 
- [ ] Review DB least privilege + no public MySQL. 
- [ ] Review any Swagger exposure. 

---

## 6. Flyway + data safety
- No migration edits. 
- `V1 + V2`; unique + FK + index; `V2` only leave type seeds; no secrets. 
- `baseline-on-migrate=true` **risk**: don't baseline populated DB without inspection. 
- `Flyway repair`, `Flyway baseline`, `DROP`, `TRUNCATE`, `DELETE`, `DROP COLUMN`, data restore require backup + approval + rollback. 
- No deletion / modification existing records in this task. 
- Backup + restore separate + protected + encrypted. 
- Production migration scheduled after backup + tested + approval. 

---

## 7. Error + log hygiene

### Verified app
- `GlobalExceptionHandler`, `ApiError`, `Conflict`, `BusinessRule`, `ResourceNotFound`, `Forbidden`, `Unauthorized`, `AccessDenied`, `Validation`, `DataIntegrity`, `Concurrency`, `Transaction`, safe catch-all. 
- Unknown exceptions return generic `An unexpected error occurred`, no internals. 
- No `include-message`, `include-stacktrace`. 
- Validation rejected values filtered for password / token / secret fields. 
- `server.error.include-message=never`. 
- `AuditService` truncates + callers must not log secrets; no secret log in verification. 
- AI `AiSanitizer` emails / phones / tokens / labeled secrets; aggregated + authorized. 

### Railway logging
- `LOG_LEVEL_ROOT=INFO`, `LOG_LEVEL_EMS=INFO`, `EMS_SHOW_SQL=false`; no SQL dump. 
- No `Authorization`, JWT, refresh token, `EMS_JWT_SECRET`, DB password, AI key, password hash, `MYSQL_URL`, rendered env. 
- No `docker logs` output in public reports if it contains secrets. 
- Confirm `Aborted connection` logs don't echo credentials. 
- Retention + access + redaction. 

---

## 8. AI security
- `EMS_AI_PROVIDER=none` baseline. 
- `internal` read-only. 
- `gemini` optional; **current Dockerfile doesn't compile `-Pgemini`**; if enabled requires explicitly built image + Spring AI + key + `SPRING_AI_MODEL_CHAT=google-genai`. 
- Runs as authenticated user; no privilege elevation; authorization checked before data retrieval. 
- Context aggregated + sanitized; no individual sensitive PII; no passwords / tokens. 
- No writes. 
- If enabled, verify Gemini data processing agreement + org policy + key scope + rate / cost + output sanitization + prompt injection + logs + region. 

---

## 9. Public Swagger finding

Currently `/v3/api-docs`, `/v3/api-docs/**`, `/swagger-ui`, `/swagger-ui.html`, `/swagger-ui/index.html`, `/swagger-ui/**` are `permitAll`. **OpenAPI schema is publicly readable on a public backend.** Swagger UI can authenticate for operations, but discovery itself isn't blocked. 

**Recommendation:** 
- Staging can leave enabled if intended. 
- **Production:** block `/swagger-ui*` + `/v3/api-docs*` at Railway reverse proxy or edge, or make Spring Security conditional `@ConditionalOnProperty`, IP-restrict, require ADMIN, or expose only internal. 
- Review API examples / schema for sensitive fields; currently no secrets; employee PII schema but not data. 

---

## 10. Health + operations security
- `/actuator/health`, `/actuator/health/**`, `/actuator/info`, readiness/liveness public per Spring Security. 
- Health details only when authorized; DB health; no secrets in output. 
- `/actuator/info`, health public okay; don't expose `env`, `configprops`, `beans`, `mappings`, `heapdump`, `threaddump`, `logfile`, `metrics` without auth. 
- No production `DEBUG`. 
- Frontend `/health` target `/`. 
- No backend `/actuator/health` accidental conflict with SPA. 
- Container health doesn't require public auth but actual Railway check does need reachable path. 

---

## 11. Railway verification checklist
- [ ] No secrets in GitHub + history + `.env.example` + Docker + Compose + docs + logs. 
- [ ] Railway secrets separate; generated random + not printed. 
- [ ] HTTPS generated + custom; no mixed content. 
- [ ] CORS exact + references correct service names. 
- [ ] Private MySQL + persistent volume + backups + restore + PITR if production. 
- [ ] `SPRING_PROFILES_ACTIVE=prod`. 
- [ ] `EMS_SHOW_SQL=false`. 
- [ ] No `Flyway repair`, `baseline`, `DROP`, `TRUNCATE`, `DELETE`. 
- [ ] No volume removal. 
- [ ] No `MYSQL_PUBLIC_URL`. 
- [ ] `EMS_JWT_SECRET` 32+ random + rotation. 
- [ ] `EMS_ADMIN_PASSWORD` rotation. 
- [ ] HR permission review. 
- [ ] Error + log test. 
- [ ] Swagger policy. 
- [ ] CSP + HSTS. 
- [ ] Rate limiting + MFA + lockout review. 
- [ ] Security test + penetration + dependency + image + secret scan. 

---

## 12. Remaining production security gaps
1. `localStorage` refresh + access token; recommended `HttpOnly Secure SameSite` + CSRF + in-memory access. 
2. No app MFA, account lockout, rate limiting, password reset verified; add at edge / app. 
3. No CSP + HSTS committed; configure Railway edge + verify. 
4. Public Swagger unless restricted. 
5. No formal pen test / SAST / DAST / dependency scan / image scan / secret scan run for Railway. 
6. No actual Railway secret scope / team permissions / production approvals verified. 
7. No DB TLS verified; private Railway `useSSL=false`, recommend verified TLS per policy. 
8. No production backup restore verified on Railway. 
9. No `HttpOnly` etc. 
10. No CSP `@` / XSS restrictions beyond framework. 
11. No `@PreAuthorize` field-level PII policy. 
12. No incident runbook testing. 
13. **No production readiness claim based only on local verification.** 

**No changes made** to working app security; this document identifies preparation + remaining production hardening. 
