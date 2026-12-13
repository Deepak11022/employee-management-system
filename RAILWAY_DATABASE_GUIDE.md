# Railway MySQL 8 Database Guide

**Preparation only. No Railway MySQL service or volume has been created; no existing/production data has been accessed, modified, deleted, backed up, restored, or migrated. No volume has been removed. No container has been stopped.**  
**Approval gate:** create service / volume / backups / run migrations / restore / tune / expose anything only on explicit approval, preferably first in isolated staging.

## 1. Service

| Setting | Recommendation |
|---|---|
| Service name | `ems-mysql` |
| Engine | **MySQL 8**; verify `SELECT VERSION();`; don't substitute MariaDB; verify 8.0 vs 8.4 compatibility required by ops; app targets MySQL 8 Flyway `flyway-mysql` + JDBC Connector/J. |
| Image | Railway MySQL template official `mysql` or custom `mysql:8.0` pinned according to org policy; test exact pinned tag. |
| Project | Same Railway project as `ems-backend`, `ems-frontend`. |
| Environment | Separate staging / production; no shared volume / secrets. |
| Networking | **Private only**; no `MYSQL_PUBLIC_URL`; no public TCP proxy; don't expose `3306`. |
| Host | `${{ems-mysql.MYSQLHOST}}`, commonly `ems-mysql.railway.internal`; private DNS. Not `localhost`, not `mysql`, not public domain. |
| Port | `${{ems-mysql.MYSQLPORT}}`, usually `3306`. Private container port = `3306`. |
| `RAILWAY_VOLUME_MOUNT_PATH` | `/var/lib/mysql`. |
| Volume | Persistent; mount `/var/lib/mysql`; attach to `ems-mysql`; retain across restarts/redeploys; backup; don't `down -v`; don't `railway volume delete`. |
| `TZ` | `UTC`. |
| Root password | generated secret; only `MYSQL_ROOT_PASSWORD` for custom service; Railway template generated name verified. Not backend password. Never print. |
| App username | injected `${{ems-mysql.MYSQLUSER}}`, or generated `MYSQL_USER` for custom. Backend uses actual injected user. Not `root`. |
| App password | injected `${{ems-mysql.MYSQLPASSWORD}}`, or generated `MYSQL_PASSWORD`; secret; backend maps actual injected name. Not print. |
| Database | injected `${{ems-mysql.MYSQLDATABASE}}`. Fresh permitted value `employee_management`; otherwise use template value. |
| `MYSQL_URL` | available but **not** passed unchanged; `mysql://` ≠ `jdbc:mysql://`. Extract `MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE`. |
| `MYSQL_PUBLIC_URL` | don't use. |

### Backend `EMS_DB_URL`

```text
jdbc:mysql://${{ems-mysql.MYSQLHOST}}:${{ems-mysql.MYSQLPORT}}/${{ems-mysql.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8
```

- `EMS_DB_USERNAME=${{ems-mysql.MYSQLUSER}}`. 
- `EMS_DB_PASSWORD=${{ems-mysql.MYSQLPASSWORD}}`. 
- **Private Railway network** often doesn't require DB TLS, hence `useSSL=false`. But production security policy may require **verified TLS**; then use connector-appropriate `sslMode`, CA cert, hostname verification, remove `allowPublicKeyRetrieval` unless TLS key retrieval appropriate. Never fall back to public DB. 
- `serverTimezone=UTC`, Hibernate `hibernate.jdbc.time_zone=UTC`, app `TZ=UTC`. 
- Keep database name / user / password environment-only. 
- App datasource user needs only app DB privileges `SELECT INSERT UPDATE DELETE CREATE ALTER INDEX REFERENCES` as needed for Flyway; app runtime often `SELECT INSERT UPDATE DELETE` + Flyway separate role. Least privilege review. Currently backend Flyway uses same `EMS_DB_USERNAME` + password. 
- No hardcoded `ems`, `root`, `railway`, `employee_management`, password. 

**Custom MySQL service** (not Railway template):
```text
MYSQL_ROOT_PASSWORD=<generated-root-secret>
MYSQL_DATABASE=employee_management     # only fresh volume
MYSQL_USER=ems_app                     # only fresh volume
MYSQL_PASSWORD=<generated-app-secret>
```
Names `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`; aliases `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLHOST`, `MYSQLPORT` are injected by Railway template. Verify actual service; don't set conflicting duplicates. 

**Fresh volume only:** MySQL official image creates `MYSQL_DATABASE` + user on first initialization. Environment changes on an **existing** `/var/lib/mysql` don't create/rename DB/user or reset password. On pre-populated volume, omit init vars and use existing actual credentials. Password changes require controlled `ALTER USER` + matching `MYSQLPASSWORD` / app env + rollback. 

---

## 2. Hibernate + Flyway contract

Existing Spring config:

```yaml
spring:
  datasource:
    url: ${EMS_DB_URL}
    username: ${EMS_DB_USERNAME}
    password: ${EMS_DB_PASSWORD}
    hikari:
      maximum-pool-size: ${EMS_DB_POOL_SIZE:10}
      connection-timeout: 20000
  jpa:
    hibernate:
      ddl-auto: validate
  flyway:
    enabled: ${EMS_FLYWAY_ENABLED:true}
    baseline-on-migrate: true
    locations: classpath:db/migration
    validate-on-migrate: true
```

- `spring.jpa.hibernate.ddl-auto=validate`; Hibernate **does not create / alter / drop** schema. 
- Flyway runs before Hibernate `EntityManagerFactory`. 
- Flyway **owns schema**. 
- `V1__initial_schema.sql`, `V2__seed_leave_types.sql`. 
- App startup requires DB reachable + migrations successful + schema match. 
- No `ddl-auto=update`, `create`, `create-drop`. 

### `V1__initial_schema.sql`
- `users`, `employees`, `departments`, `attendance`, `leave_types`, `leave_requests`, `refresh_tokens`, `notifications`, `audit_logs`. 
- InnoDB; `utf8mb4`; `utf8mb4_unicode_ci`; `DATETIME(6)`; `DATE`; `DECIMAL`; `BOOLEAN`; `BIGINT`. 
- `users.email UK`, `employees.email UK`, `employee_code UK`, `user_id UK`, `manager_id`, `department_id`, `head_employee_id`; `attendance UK(employee_id,attendance_date)`; `leave_requests` indexes; `refresh_tokens.token_hash UK`. 
- FK rules; checks e.g. roles, attendance statuses, leave statuses, leave `end_date >= start_date`, `number_of_days > 0`, employment type/status; **not** full production policy. 
- `created_at`, `updated_at`; `deleted_at`. 

### `V2__seed_leave_types.sql`
- Casual Leave 12 paid; Sick Leave 12 paid; Earned Leave 15 paid; Unpaid Leave null unlimited + `paid=false`. 
- Only leave type seeds; **no passwords, admins, secrets, test employees**. 

### Flyway status queries (read-only on staging; not run here)
```sql
SELECT VERSION();
SELECT version, success, description, installed_rank
FROM flyway_schema_history ORDER BY installed_rank;
SELECT success, COUNT(*) FROM flyway_schema_history GROUP BY success;
SELECT COUNT(*) AS leave_types FROM leave_types;
SHOW TABLES;
SHOW CREATE TABLE employees;
SHOW INDEX FROM attendance;
```
Verify `V1 success=1`, `V2 success=1`, no `success=0`, current version `2`, no checksum mismatch. 

### Restart verification
```text
Successfully validated N migrations
Current version ...
Schema ... up to date. No migration necessary.
```
No `V1` reapply; data retained; Hibernate validation passed. 

### Future migrations
- Add `V3__...`, `V4__...`; never edit `V1` / `V2` applied checksums. 
- Additive expand/contract; forward-only; test on backup restore; backup first. 
- `Flyway repair`, `Flyway baseline`, `DROP`, `TRUNCATE`, `ALTER ... DROP`, `DELETE`, volume reset require explicit incident approval + backup + recovery plan; not normal deployment. 

### `baseline-on-migrate` warning
- Safe on **fresh empty** DB. 
- On populated DB without `flyway_schema_history`, `baseline-on-migrate=true` can baseline at Flyway default `1`, potentially skipping `V1`. **Do not** point at existing schema blindly. 
- Check existing tables + history + backup; if schema already created without Flyway, recover by inspection + controlled baseline at correct version + `repair` only with approval; don't rerun `V1`. 
- Keep `validate-on-migrate=true`. 
- On Railway target for a **new** `ems-mysql`, verify empty schema first. 

---

## 3. Connection pool + database sizing

Existing settings + recommendations; verify not claimed Railway-tuned.

| Setting | Current | Railway check |
|---|---|---|
| `EMS_DB_POOL_SIZE` → Hikari `maximum-pool-size` | `10` | `max_connections` minus admin + other services; app replicas multiply; start `5` + measure. |
| Hikari `connection-timeout` | `20000` ms | Match network + DB readiness + staging; no change without test. |
| `idle-timeout`, `max-lifetime`, `keepalive` | app doesn't map env; defaults | Review MySQL `wait_timeout`, `interactive_timeout`, `connect_timeout`, proxies / NAT idle timeouts. Hikari `maxLifetime` should be shorter than server idle timeout; verify. No undocumented env name. |
| `leak-detection-threshold` | unset | Staging diagnostic; no production guess. |
| `minimum-idle` | unset | Defaults; tune measured. |
| MySQL `max_connections` | server-managed | `sum(pool size per replica)` + admin + migration headroom. |
| MySQL `max_allowed_packet` | server default `64M` on MySQL 8 references, verify actual `SHOW VARIABLES` | Flyway `V1` is many DDL statements; verify no oversized statement. Raise only if measured packet too large. |
| MySQL `net_read_timeout` | server default `30`, verify | `ERROR 1159` investigation; test `SHOW VARIABLES`. Don't set blindly. |
| MySQL `net_write_timeout` | server default `60`, verify | Test slow result / network; match policy. |
| MySQL `wait_timeout` | server default `28800`, verify | Match Hikari `maxLifetime`; Hikari recycles idle connections. |
| `connect_timeout` | server default `10`, verify | Slow first-start / private network; test. |
| `net_retry_count` | server default `10`, verify | Server retry; not claimed app retry. |
| MySQL memory / disk | Railway resources | `innodb_buffer_pool_size`, tmp, redo, binlog, `innodb_flush_log_at_trx_commit`, disk I/O + slow query; staging benchmark. |

No connection-pool code changes in this task. 

---

## 4. Database startup retries

**Verified current app behavior:** no explicit retry wrapper in `EmployeeManagementApplication`; Flyway itself runs once at Spring startup. Container `restartPolicy` / process supervisor can restart app; Spring Boot `restartPolicyType=ON_FAILURE`. 

**Railway recommendations:**
- `restartPolicyType=ON_FAILURE`, `restartPolicyMaxRetries=5`, health checks. 
- Start `ems-backend` after `ems-mysql`, but don't rely on private-network timing; restart handles transient first-start. 
- Railway MySQL health check + no backend pre-check removes race, but app still must tolerate startup failure. 
- **Single replica** on first Flyway run; Flyway uses database lock; concurrent app instances can contend; Flyway `lock-retry-count`. 
- **No restart during an active `V1`**; inspect `flyway_schema_history` + partial schema on failed fresh DB. 
- **Spring properties available but not enabled here:** `spring.flyway.connect-retries`, `spring.flyway.connect-retries-interval`, `spring.flyway.lock-retry-count`. If chosen after staging evidence, add a **new verified configuration change + test**, don't pretend retry exists. 
- Hikari `initialization-fail-timeout` / `checkFailFast` retry consideration separate from Flyway retry; test. 
- No custom `Thread.sleep`, `@Retryable`, shell `until mysql` needed for baseline; orchestrator restart + verified first-start test. 
- App restart doesn't delete or recreate volume. 

---

## 5. Investigation of previously documented `ERROR 1159`

### What was verified locally
From `FINAL_VERIFICATION_REPORT.md` + `DEVELOPMENT_PROGRESS.md`:
- Constrained **first-start** isolated Docker test attempted `V1`. 
- Client error `Got timeout reading communication packets`, **MySQL Error Code `1159`**, caused Flyway `flywayInitializer` + Spring startup failure. 
- Container restart policy restarted backend. 
- Later attempt `V1`, `V2`, `Successfully applied 2 migrations`, `Started`. 
- `V1 + V2 success`, schema validation, separate restarts, persistence all passed. 
- Retained container logs were checked; **no server-side matching `ERROR 1159` line in retained logs**. 
- **Root cause not proven**; not reproducible in every startup; **not claimed fixed**; no app code change made. 
- No production MySQL checked. 

### Meaning of `ERROR 1159`
MySQL `ER_NET_READ_INTERRUPTED`, SQLSTATE `08S01`, message `Got timeout reading communication packets`. Server timed out waiting for **more packets from client**; a partial request was discarded. **This message doesn't imply invalid SQL.** `ERROR 1159` (`ER_NET_READ_INTERRUPTED`) differs from packet-too-large `ER_NET_PACKET_TOO_LARGE`, connection refused, auth failure, no DB, invalid schema, Flyway checksum. Exact client + server logs needed. 

### Possible contributors (hypotheses, not confirmed)
- App starts before MySQL finished first-time initialization / user + DB creation; port open ≠ ready. 
- Slow disk / memory / CPU pressure; container resource limits; host contention. 
- `net_read_timeout`, `net_write_timeout`, `wait_timeout`, `interactive_timeout`, `connect_timeout`, `net_retry_count`. 
- `max_allowed_packet`. 
- Network interruptions, proxy/NAT idle close, private-network flakiness; Docker / Railway saturation. 
- Hikari + Flyway sending too much in one statement / large packet; check Flyway `V1`. 
- Bad / stalled client; process killed mid-send; idle connection closure. 
- MySQL logs `Aborted_clients`, `Aborted_connects`; `Aborted_connects` + reading authorization packet suggests initial connection issue. 
- **Partial `V1` on failed fresh DB**: check actual objects; MySQL DDL can implicitly commit; can't assume whole `V1` rolled back. 

### Diagnostic runbook (staging only; not executed on Railway/production)
1. Capture full app + MySQL + Flyway logs; correlate timestamps + `requestId`; don't paste secrets. 
2. Confirm `ems-mysql` healthy + MySQL **ready**, not merely port `3306`. `mysqladmin ping`. `SELECT 1`. 
3. `SHOW VARIABLES LIKE 'max_allowed_packet';` `SHOW VARIABLES LIKE 'net_read_timeout';` `SHOW VARIABLES LIKE 'net_write_timeout';` `SHOW VARIABLES LIKE 'wait_timeout';` `SHOW VARIABLES LIKE 'interactive_timeout';` `SHOW VARIABLES LIKE 'connect_timeout';` `SHOW VARIABLES LIKE 'net_retry_count';` `SHOW VARIABLES`. 
4. `SHOW GLOBAL STATUS LIKE 'Aborted_clients';` `SHOW GLOBAL STATUS LIKE 'Aborted_connects';` `SHOW GLOBAL STATUS LIKE 'Connections';`. 
5. `SHOW PROCESSLIST;`. `SHOW ENGINE INNODB STATUS;`. 
6. Check disk space + `df` + `iostat` + MySQL `innodb` logs; memory + CPU; container quotas. 
7. Check Flyway `flyway_schema_history`, `success`, `version`, `checksum`, `installed_on`, `execution_time`. 
8. Check which `V1` tables/constraints/indexes actually exist. Compare `SHOW TABLES`, `SHOW CREATE TABLE`. 
9. Check DB name + user + host + port + private DNS + TLS + password match **without printing password**; verify `MYSQLDATABASE`, `MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, actual alias. 
10. Check app restart count; first start vs restart; was `ERROR 1159` only on first attempt? 
11. Try restart **without removing data**; verify whether restart recovers. 
12. If fresh **isolated** staging test needed, use separate new volume + backup discipline; **not** delete existing. 
13. Adjust one variable at a time (`net_read_timeout`, `net_write_timeout`, `max_allowed_packet`, `wait_timeout`, `connect_timeout`, disk, memory); verify `SHOW VARIABLES`; test. 
14. Consider app-level Flyway retry only after evidence + test; no `repair`. 
15. Recover partial `V1` on failed fresh DB after inspection + backup + approval. 

---

## 6. Backup + restoration

### Backup strategy
- **Before** schema migrations, env rewiring, volume changes, or DB admin; backup **existing** DB. 
- Railway **Volume Backups** if available + **native point-in-time recovery** if enabled; retention + encryption + access. 
- Logical backup `mysqldump`. 
- Snapshot volume only with consistent MySQL backup procedure. 

**Logical dump example for trusted staging shell; no secrets printed; not executed here:**
```bash
# Put password in MYSQL_PWD securely, or use MySQL login-path; don't print it.
MYSQL_PWD="$MYSQLPASSWORD" mysqldump \
  --single-transaction --routines --triggers \
  --host="$MYSQLHOST" --port="$MYSQLPORT" \
  --user="$MYSQLUSER" "$MYSQLDATABASE" > backup.sql
```
- `backup.sql` protected; not committed; includes employee/personal data; encrypt + restrict. 
- Avoid `-pSECRET` on command line. Don't `mysqldump --all-databases` unnecessarily. 
- `mysqldump` output to repo `.gitignore`, but safe storage required. 
- Root credentials only if backing up full server; least privilege. 

### Restore verification
- Create **separate empty verification database + volume + DB user**, not overwrite. 
- `MYSQL_PWD=... mysql -h... -P... -u... verify_db < backup.sql`. 
- Confirm schema + Flyway `V1 + V2`, leave type `4`, table counts + checksums + `SHOW CREATE`. 
- App `ddl-auto=validate` + health + safe read-only smoke first. 
- Test restore **into isolated staging**, not production. 
- Rehearse rollback + Flyway forward-only recovery. 
- Never `DELETE`, `DROP`, `TRUNCATE`, `down -v`, `railway volume delete`, restore-over-production. 
- Verify retention + restore runbook + incident approval. 

---

## 7. Schema + operational invariants
- No schema changes except Flyway. 
- No employee/user records seeded. 
- No production records touched in this Railway preparation. 
- No database backup/restore claims beyond local **isolated** verification; Railway backup still required. 
- No `ERROR 1159` claim of root cause; verified local recovery + hypotheses separated. 
- No claim of in-app retry. 
- No claim of public DB. 
- No claim production backup retention / HA / PITR configured. 
- **Stop; await explicit approval before any actual Railway database deployment or production migration.**
