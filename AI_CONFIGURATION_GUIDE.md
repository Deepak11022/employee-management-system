# AI Assistant — Configuration Guide

Read-only AI Assistant for `/admin/ai`. Providers: **`internal`** (built-in, real DB, no API key), **`gemini`** (Google Gemini, server-side key), **`none`** (safe disabled).

**Secrets:** set `GEMINI_API_KEY` in environment / secret manager only. Never commit keys; never `VITE_*`; nothing AI-related is sent to React except answers. `.env` is git-ignored; `.dockerignore` excludes it.

---

## 1. Provider selection

```bash
EMS_AI_PROVIDER=internal      # default; read-only answers from authorized MySQL data
# EMS_AI_PROVIDER=gemini     # Google Gemini; requires GEMINI_API_KEY + Gemini build
# EMS_AI_PROVIDER=none       # disabled; safe configuration message; no fake answers
```

- `ems.ai.provider=${EMS_AI_PROVIDER:internal}`
- Unknown/missing provider → safe `none` fallback; **app still starts**.
- `provider=gemini` in a build **without** `-Pgemini` → safe *not ready*; **app still starts**; no `ChatClient` injection failure.
- `provider=gemini` with `-Pgemini` but **no key** → app starts; Gemini reports configuration message. No Gemini calls without key.
- `provider=internal` needs no Gemini key; answers are real DB reads scoped to caller.

## 2. Internal provider

```bash
EMS_AI_PROVIDER=internal
```
No Maven profile; no API key. Supported read-only questions (ADMIN org-wide; HR per `EMS_HR_PERMISSIONS`; EMPLOYEE personal):

- How many employees are currently active?
- How many employees joined this month? / joined in November 2025?
- Show active employees.
- Which department has the most employees? / highest headcount?
- How many employees work in the IT department?
- How many employees are absent today? / Who is absent today?
- Show pending leave requests. / How many leave requests are pending?
- Give me a monthly attendance summary. / Summarize this month's attendance. / monthly attendance for November 2025
- Compare attendance across departments. / attendance by department
- (Employee) my pending leave, my leave balance, my attendance, my monthly attendance summary

**Unsupported** → “not currently supported.” Empty DB → zeros/none. No fake data. `EMS_AI_MAX_CONTEXT_RECORDS` (default `50`, cap) limits listing size.

**HR permissions** (`EMS_HR_PERMISSIONS`, comma-separated; empty = all HR operations; `PermissionService`):
`EMPLOYEE_READ,EMPLOYEE_WRITE,DEPARTMENT_READ,DEPARTMENT_WRITE,ATTENDANCE_READ,ATTENDANCE_WRITE,LEAVE_READ,LEAVE_APPROVE,REPORTS_VIEW,NOTIFICATIONS_READ`
AI uses `EMPLOYEE_READ`, `ATTENDANCE_READ`, `LEAVE_READ`. ADMIN always full.

## 3. Gemini provider

### 3.1 Build with Gemini (Maven profile)

```bash
mvn -Pgemini package                 # backend; production Dockerfile already uses -Pgemini
mvn -Pgemini test -Dspring.profiles.active=test
```
Profile `gemini` adds `org.springframework.ai:spring-ai-starter-model-google-genai:1.1.8` + `src/gemini`. **Default `mvn package` still builds.**

### 3.2 Environment

```bash
EMS_AI_PROVIDER=gemini
GEMINI_API_KEY=<configured-secret>          # server-side secret only
# EMS_AI_GEMINI_MODEL=gemini-2.5-flash     # currently supported; verified in bundled Spring AI
# EMS_AI_GEMINI_CONNECT_TIMEOUT=10s
# EMS_AI_GEMINI_RESPONSE_TIMEOUT=30s
# EMS_AI_GEMINI_MAX_ATTEMPTS=4
# EMS_AI_GEMINI_RETRY_INITIAL_INTERVAL=1s
# EMS_AI_GEMINI_RETRY_MAX_INTERVAL=30s
# EMS_AI_MAX_CONTEXT_RECORDS=50
# SPRING_AI_GOOGLE_GENAI_API_KEY=          # legacy alias if GEMINI_API_KEY unset/blank
```
Do **not** create `VITE_GEMINI_API_KEY`. The Gemini key is read only by Spring Boot; React receives no key. `/status` returns `provider/model/ready`, never key.

### 3.3 Spring AI binding (this app)

```yaml
ems:
  ai:
    provider: ${EMS_AI_PROVIDER:internal}   # none | internal | gemini
    max-context-records: ${EMS_AI_MAX_CONTEXT_RECORDS:50}
    gemini:
      connect-timeout: ${EMS_AI_GEMINI_CONNECT_TIMEOUT:10s}
      response-timeout: ${EMS_AI_GEMINI_RESPONSE_TIMEOUT:30s}

spring:
  ai:
    model:
      chat: ${SPRING_AI_MODEL_CHAT:none}    # app registers ChatModel for provider=gemini
    retry:
      max-attempts: ${EMS_AI_GEMINI_MAX_ATTEMPTS:4}
      backoff:
        initial-interval: ${EMS_AI_GEMINI_RETRY_INITIAL_INTERVAL:1s}
        max-interval: ${EMS_AI_GEMINI_RETRY_MAX_INTERVAL:30s}
    google:
      genai:
        api-key: ${GEMINI_API_KEY:${SPRING_AI_GOOGLE_GENAI_API_KEY:}}   # env, never hardcoded
        chat:
          options:
            model: ${EMS_AI_GEMINI_MODEL:gemini-2.5-flash}
```
Property names verified against `spring-ai-autoconfigure-model-google-genai` 1.1.8 (`spring.ai.model.chat=google-genai`, `spring.ai.google.genai.*`); this app uses its own conditional `GoogleGenAiChatModel`, so `SPRING_AI_MODEL_CHAT=none` is fine. `SPRING_AI_MODEL_CHAT=google-genai` conflicts only if a `ChatModel` already exists; `@ConditionalOnMissingBean` backs off.

### 3.4 Timeouts & retries

- `EMS_AI_GEMINI_CONNECT_TIMEOUT` — connection budget; SDK `callTimeout`, per-phase `connectTimeout` where SDK exposes/reflectable; combined budget `connect+response`.
- `EMS_AI_GEMINI_RESPONSE_TIMEOUT` — per-request response; SDK read/call + `CompletableFuture.orTimeout`.
- Retries `{408,429,500,502,503,504}` + `429` rate-limit; bounded attempts + backoff; **invalid key (`401/403`) not retried harmlessly; safe user message.** Gemini `orTimeout` cancels local waiting; retries still honor SDK budgets.
- Frontend axios timeout `30s`; backend Gemini `response-timeout` default `30s`; align client/proxy timeouts above backend when increasing.

## 4. Docker

**Backend** `backend/Dockerfile`:
```dockerfile
RUN mvn -q -Pgemini dependency:go-offline || true
RUN mvn -q -Pgemini -DskipTests package
```
No `GEMINI_API_KEY` at build time; **no key in image**. `.dockerignore` excludes `.env`, `.env.*`, `*.key`, `*.pem`, `*.secrets`. Build:
```bash
docker build -t ems-backend ./backend
```
Runtime:
```bash
docker run -e EMS_AI_PROVIDER=gemini -e GEMINI_API_KEY="$GEMINI_API_KEY" \
  -e EMS_DB_URL=... -e EMS_DB_USERNAME=... -e EMS_DB_PASSWORD=... -e EMS_JWT_SECRET=... ems-backend
```
**Compose** `docker-compose.yml` passes `GEMINI_API_KEY`, `EMS_AI_PROVIDER`, `EMS_AI_GEMINI_MODEL`, timeouts, legacy `SPRING_AI_GOOGLE_GENAI_API_KEY`. `.env` (git-ignored) only for local. `EMS_AI_PROVIDER` default `internal`; explicitly choose. **No real key committed.**

## 5. Railway / production

- Build uses production `Dockerfile` (Gemini included). No `mvnw`; Docker uses Maven image.
- Set `EMS_AI_PROVIDER=internal` **or** `gemini`. For Gemini set `GEMINI_API_KEY` secret + optional `EMS_AI_GEMINI_MODEL`, `EMS_AI_GEMINI_CONNECT_TIMEOUT`, `EMS_AI_GEMINI_RESPONSE_TIMEOUT`, `EMS_AI_MAX_CONTEXT_RECORDS`, `EMS_HR_PERMISSIONS`.
- Keep existing `EMS_JWT_SECRET`, `EMS_DB_*`, `MYSQL_*`, `PORT`, `SPRING_PROFILES_ACTIVE=prod`, `EMS_CORS_ALLOWED_ORIGINS`. No new required variables for `none|internal`.
- `provider=gemini` does **not** require `SPRING_AI_MODEL_CHAT=google-genai` in this app; leave unset/`none` unless you deliberately use Spring AI autoconfig.
- Frontend `VITE_API_URL` points to backend `/api/v1` base host; **no AI key.**
- Rebuild + redeploy after changing `VITE_API_URL`; runtime provider changes restart backend.

## 6. Troubleshooting

| Symptom | Check |
|---|---|
| `provider: none` | `EMS_AI_PROVIDER`; app restarted; no provider bean; `/admin/ai` `/status` message |
| `provider=gemini`, `ready=false` | `GEMINI_API_KEY`, `-Pgemini`, `EMS_AI_PROVIDER=gemini`, server logs (no key in logs); provider built? |
| invalid API key | key correctness, restrictions, quota; server `GEMINI_API_KEY`; `401/403`; never paste key into chat/commits |
| rate limit | `429`, quota, billing; bounded retries; backoff; `EMS_AI_GEMINI_MAX_ATTEMPTS`; slow down |
| timeout | `EMS_AI_GEMINI_RESPONSE_TIMEOUT`, `EMS_AI_GEMINI_CONNECT_TIMEOUT`, network egress to Gemini, model availability; frontend/proxy timeouts |
| restricted | caller role + `EMS_HR_PERMISSIONS`; EMPLOYEE personal only; backend authorization cannot be bypassed from React |
| not supported | supported question list; `EMS_AI_PROVIDER=internal`; check phrasing; no arbitrary SQL/tool requests |
| provider error `500/503` | Gemini availability; retry; fall back `EMS_AI_PROVIDER=internal`; check safe server logs |
| empty answers | real DB contents; caller scope; department spelling; month; attendance/leave records; empty DB returns zeros |

## 7. Rate, cost, output, timeout, repeated-request controls

**Per-user rate limiting** (`AiController`, backend-enforced; authenticated user; per application instance; in-memory fixed window; no prompt/answer/secret storage):
```bash
EMS_AI_RATE_LIMIT_MAX_REQUESTS=20    # per user per window; default 20; 0 explicitly disables (not recommended)
EMS_AI_RATE_LIMIT_WINDOW_SECONDS=60  # default 60
```
Exceeding returns **HTTP 429** + safe `AiAskResponse`, **without** calling AI/data retrieval. Frontend displays server `answer`. Per-user isolation tested. `/status` is not throttled. Rejected requests do not add count; stale windows pruned. **Multi-instance production needs shared Redis/DB + edge rate limiting; per-instance limits are a baseline, not a cluster-wide cap.**

**Output-token limit:** `EMS_AI_GEMINI_MAX_RESPONSE_TOKENS=800` (Google GenAI `maxOutputTokens`, default `800`; `0` uses provider default / removes this app cap). **Input limit:** existing `AiAskRequest @Size(max=2000)`, UI `maxLength=2000`, nonblank; over-limit `400`, no provider call. No arbitrary pricing/cost cap invented.

**Usage + cost logging:** Gemini logs only `model`, duration, `promptTokens`, `completionTokens`, `totalTokens`, safe `outcome`, `estimatedCost=not-configured`; **never** prompts/answers/keys/PII/employee data; provider error logs print exception *class* only. Monetary cost is **not** calculated without verified provider pricing; check Google billing/quota. **Provider-side hard spend limits + organizational Gemini quota remain required for production.**

**Retry + timeout bounding:** per-user rate limit counts user requests, not internal provider attempts. SDK `{408,429,500,502,503,504}` retry attempts `EMS_AI_GEMINI_MAX_ATTEMPTS=4` + backoff; `EMS_AI_GEMINI_CONNECT_TIMEOUT`, `EMS_AI_GEMINI_RESPONSE_TIMEOUT`, `EMS_AI_GEMINI_MAX_RESPONSE_TOKENS`; SDK `callTimeout`, per-phase + service `orTimeout`; no unbounded retry. **Invalid key (`400 API key not valid`, `401`, `403`) returns safe message; provider `429` + quota safe; no secrets in logs.** Repeated safe retry still subject to per-user rate limit.

## 8. Railway staging: securely configure a valid Gemini API key (not performed here)

**Never paste a real key into chat, source, commits, Docker, logs, screenshots, `.env` committed to Git, or `VITE_*`.** This task did **not** deploy Railway or use a real key.

### 8.1 Create/obtain key safely
1. Create a **new key in Google AI Studio / Google GenAI console**, restrict it to the Gemini Developer API if supported, and scope billing/quota. **Never reuse a production key**; rotate any key that was ever pasted into chat/logs.
2. Store it in **Railway backend service secrets** as `GEMINI_API_KEY`. It is read only by Spring Boot server. **Not** frontend service `VITE_*`, **not** `GITHUB` commits, **not** Docker build `ARG`, **not** `EMS_AI_GEMINI_*`. 
3. Confirm `GEMINI_API_KEY` is blank locally or set only in local shell / untracked `.env`; `.gitignore` excludes `.env`. `.dockerignore` excludes `.env`, `.env.*`, `*.key`, `*.pem`, `*.secrets`. No key at image build time. 
4. Keep `EMS_AI_PROVIDER=internal` until checks pass; then set `EMS_AI_PROVIDER=gemini`. `mvn -Pgemini` is already in production `Dockerfile`; no `SPRING_AI_MODEL_CHAT=google-genai` needed in this app. `SPRING_AI_GOOGLE_GENAI_API_KEY` only if legacy + `GEMINI_API_KEY` absent. 
5. Optional `EMS_AI_GEMINI_MODEL=gemini-2.5-flash`; verify currently supported model + pricing; `EMS_AI_GEMINI_CONNECT_TIMEOUT`, `EMS_AI_GEMINI_RESPONSE_TIMEOUT`, `EMS_AI_GEMINI_MAX_RESPONSE_TOKENS`, `EMS_AI_GEMINI_MAX_ATTEMPTS`, `EMS_AI_RATE_LIMIT_MAX_REQUESTS`, `EMS_AI_RATE_LIMIT_WINDOW_SECONDS`. 

### 8.2 Railway staging checklist
- [ ] Key only in backend secrets; no key in frontend; no key in repo/image; secret rotation + access review.
- [ ] `EMS_AI_PROVIDER=gemini`; `GEMINI_API_KEY` present; `EMS_AI_GEMINI_MODEL=gemini-2.5-flash`; timeouts + output + retry + rate limits; `SPRING_PROFILES_ACTIVE=prod`.
- [ ] Keep DB + JWT + admin secrets separate; least privilege; no production DB; no existing volumes removed; no production data.
- [ ] Redeploy staging; `GET /api/v1/ai/status` authenticated `provider=gemini`, `ready=true`; **`ready` isn't live key validity.** 
- [ ] Safe real test `How many employees are currently active?`; compare read-only DB `COUNT`; no writes. 
- [ ] Real invalid-key + `429` + timeout checks only on disposable key/staging quota. 
- [ ] Review logs **without printing key**; check no prompts/answers/PII leakage. 
- [ ] Switch `EMS_AI_PROVIDER=internal` to verify fallback; `none` to verify disabled. 
- [ ] Do **not** deploy production.

## 9. Real verification (optional, explicitly gated)

Only with a **valid key provided in environment** (never in repo/chat/report logs):
```bash
EMS_AI_PROVIDER=gemini GEMINI_API_KEY="$GEMINI_API_KEY" mvn -Pgemini package   # then start app + ask test Q
```
No real **valid-key / successful** Gemini API test was run in this session. Real invalid-key provider shape (`400 API key not valid`) + safe classification, local timeout, mocked provider responses, and unit/integration tests were run; live key validity/quota/model availability are BLOCKED without a valid key.
