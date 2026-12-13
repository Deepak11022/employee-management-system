# Production Deployment

## Pre-flight checklist
- [ ] **Approval obtained** for production deployment (ask before deploying; no destructive ops without confirmation).
- [ ] Secrets in a secret manager / env, **not** in git: `EMS_JWT_SECRET` (32+ byte random), `MYSQL_ROOT_PASSWORD`, `MYSQL_PASSWORD`, optional `EMS_ADMIN_PASSWORD`, `SPRING_AI_GOOGLE_GENAI_API_KEY`.
- [ ] `EMS_JWT_SECRET` generated e.g. `openssl rand -base64 48`; not shared across environments.
- [ ] MySQL 8, `employee_management` database + user with least privilege; `MYSQL_ROOT_PASSWORD` only for DB admin; DB not publicly exposed (`docker-compose.prod` `ports: []`).
- [ ] `EMS_CORS_ALLOWED_ORIGINS` = exact frontend origin(s); HTTPS.
- [ ] `VITE_API_URL` = public backend origin (or reverse-proxy path); rebuild frontend when changed (build-time env).
- [ ] Reverse proxy (Caddy / nginx / Traefik / cloud LB) terminating TLS; `server.forward-headers-strategy=framework`; `httpOnly` cookie refresh variant recommended for hardened browser auth (reference uses localStorage).
- [ ] `SPRING_PROFILES_ACTIVE=prod`.
- [ ] **Flyway** migrations verified on a staging copy; `ddl-auto=validate`; backups + restore tested; no `baseline` on populated prod DB without review. **No destructive down-migrations.**
- [ ] Health checks on `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`; backend `depends_on` DB healthy; container restart `unless-stopped`.
- [ ] Resource limits; `-XX:MaxRAMPercentage=75`; logging + correlation ids; metrics; alerting; log retention; `AuditLog`.
- [ ] Rate limiting at proxy (login + API); request size limits; IP allow-listing if applicable.
- [ ] Backup schedule for `ems_mysql_data`; test restore.
- [ ] First admin bootstrap `EMS_ADMIN_EMAIL` + `EMS_ADMIN_PASSWORD`, then rotate password.
- [ ] HR permissions `EMS_HR_PERMISSIONS` reviewed; `EMS_AI_PROVIDER`; AI key scope minimized; read-only confirmed.

## Compose
```bash
cp .env.example .env
# fill secrets
docker compose -f docker-compose.yml -f docker-compose.prod.yml pull
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
docker compose logs -f backend
```
Note: frontend `VITE_API_URL` is baked at image **build** time.

## Bare metal
```bash
# backend
cd backend && mvn -DskipTests package
EMS_DB_URL=... EMS_DB_USERNAME=... EMS_DB_PASSWORD=... EMS_JWT_SECRET=... \
  java -Xmx1g -jar target/employee-management-system-1.0.0.jar
# frontend
cd frontend && npm ci && VITE_API_URL=https://api.example.com npm run build
# serve frontend/dist behind reverse proxy with SPA fallback
```

## Rolling back
- App rollback: redeploy previous image; **Flyway migrations are forward-only**; use additive (expand/contract) migrations; restore DB from backup only after approval.
- Confirm `/actuator/health`; smoke test login + employee + attendance + leave + reports.

## Known deployment considerations
- MySQL `serverTimezone=UTC`, `TZ=UTC`, Hibernate `hibernate.jdbc.time_zone=UTC`.
- `EMS_DB_URL` inside Docker Compose points at `mysql:3306`, not `localhost`.
- Don't commit `.env`. 
