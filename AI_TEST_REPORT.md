# AI Assistant   Test Report

**Date:** 2026-12-10   **Branch:** `main` (no prior commits)   **Java:** 21   **Spring Boot:** 3.5.7   **Spring AI:** 1.1.8 (`spring-ai-starter-model-google-genai`, `google-genai` 1.37.0)   **Maven:** 3.10.2 (wrapper dist)   **Node:** 26   **Vitest:** 2.1.9   **Frontend build:** Vite 5 + TS   **DB in automated backend tests:** H2 (Flyway disabled; `MODE=MySQL`); MySQL 8 supported in deployment. **Memory-constrained host (~4 GB); tests run in isolated chunks where needed; no parallel `mvn` instances.**

**Secrets:** no real `GEMINI_API_KEY`, DB passwords, JWTs, or tokens printed; test keys are fake; no secret in repo/report. **No live Gemini API test performed**   no valid key configured/explicitly available. **No claim Gemini works against live Google Gemini; only mocked + wiring + (real DB) verification.**

---

## A. Tests written

**Backend   `InternalAiServiceTest` (27)**: provider init; employee count; active count; absent NOT swallowed by generic count; department count; which department most; highest-headcount alias; joined-this-month; show active; absent count; who-absent list; monthly summary;  Summarize this month's attendance ; requested month (November 2025); compare across departments; pending leave; pending count; no leave `reason` disclosure; restricted EMPLOYEE; employee data isolation; no other pending leave; HR permission denied/allowed; empty DB; unsupported; output scrubbing. 

**Backend   `DisabledAiServiceTest` (2)**: `provider=none`; accurate config message; `ready=false`; no invented stats; `sources=[]`. 

**Backend   `AiControllerTest` (7)**: delegation + trim; no provider fallback; `/status`; `provider=none`; `provider=gemini` status; **no key fields**; per-user `429`, per-user isolation, explicit disable, `@NotBlank`, `@Size(max=2000)`. 

**Backend   `AiSecurityTest` (3, full Spring Boot + test H2)**: `POST /api/v1/ai/ask` unauthenticated `401`; `GET /api/v1/ai/status` unauthenticated `401`; invalid body unauthenticated `401`. Backend authorization tests in `InternalAiServiceTest`. 

**Gemini (`-Pgemini`, `src/gemini-test`, mocked Gemini; fake keys; no live API)   `GeminiAiServiceTest` (18)**:
provider init; unavailable; valid mocked Gemini response; minimum per-question context (no `TOTAL`/`PENDING`/`DEPARTMENTS` when only `ACTIVE_EMPLOYEES` needed); secrets scrubbed; **invalid key `401`**; **invalid key `403`**; **rate limit `429`**; **timeout**; `orTimeout` slow mocked response; API `500`; **unauthorized AI request rejected before Gemini call + before data retrieval**; **employee data isolation**; **empty DB**; **unsupported not sent to Gemini**; nothing leaks key. 

**Gemini `GeminiApiKeyConditionTest` (4)**; **`GeminiChatConfigurationTest` (2)**; **`GeminiProviderInitializationTest` (1)** full Spring wiring `provider=gemini`, test key, `ChatModel`, `ChatClient.Builder`, `GeminiAiService`, `ready`, `model=gemini-2.5-flash`; **`GeminiProviderUnavailableInitializationTest` (1)** `provider=gemini`, no key, app starts, safe no-op `ChatModel`, `ready=false`, configuration message. 

**Frontend `AiAssistantPage.test.tsx` (9)**: provider status; suggested questions; `provider none` config; `provider gemini/internal`; NOT `provider NONE` when working; input + Ask; suggested buttons; loading; error; history; clear; blank. **`aiApi.test.ts` (4)**: `POST /ai/ask`, `GET /ai/status`, Bearer + question-only payload, error. **Plus full frontend regression suite.**

---

## B. Commands actually executed + results

### Backend

```text
mvn test -Dspring.profiles.active=test                           BUILD SUCCESS   Tests run: 130, Failures: 0, Errors: 0, Skipped: 0
mvn -Pgemini test -Dspring.profiles.active=test                  BUILD SUCCESS   Tests run: 156, Failures: 0, Errors: 0, Skipped: 0
mvn package -DskipTests                                          BUILD SUCCESS (default; Gemini classes NOT compiled)
mvn -Pgemini package -DskipTests                                 BUILD SUCCESS (Gemini classes compiled; jar built)
mvn -Pgemini test-compile -Dspring.profiles.active=test          BUILD SUCCESS (also inside -Pgemini test runs)
```
(On PowerShell, `-D...` args are passed quoted; `mvn` = cached Maven wrapper distribution. `-DargLine=-Xmx512m`, `MAVEN_OPTS=-Xmx512m` used on constrained host.)

**Targeted re-runs** `InternalAiServiceTest`, `DisabledAiServiceTest`, `AiControllerTest`, `AiSecurityTest`, `GeminiAiServiceTest`, `GeminiApiKeyConditionTest`, `GeminiChatConfigurationTest`, `GeminiProviderInitializationTest`, `EmsIntegrationTest`: **PASS**.

**Repo test-count note:** pre-existing project recorded 85 tests; current checkout + this task's AI tests = **130** default; **156** with `-Pgemini`. **Full suites re-run after changes.** 

**Test-ordering issue found + fixed (test-only):** `EmployeeControllerTest` left `SecurityContextHolder` populated; `-Pgemini` test ordering exposed it; added `@AfterEach SecurityContextHolder.clearContext()`. Full `-Pgemini` then **150/150**. No production behavior changed. **Flaky earlier attempts in this memory-constrained session due to concurrent/stray JVMs + low RAM are not product failures; clean re-runs passed.** 

### Frontend

```text
npx vitest run          10 test files, 70 tests PASS   (re-run: npm test)
npx vitest run          full suite PASS after AI test additions; final full run output preserved
npm run build           tsc --noEmit + vite build PASS; exit 0
```
Final full run after removing unused props etc.: re-run listed under  Final verification . **Only pre-existing Vite chunk-size warning** (chunks > 500 kB); non-failing. Node `localStorage` test warnings (test shim) / PowerShell native-stderr wrapping are harness noise.

### Gemini-specific tests: checklist mapping

1. **Internal provider initialization** `InternalAiServiceTest#providerInitialization` PASS (also full context).
2. **Gemini provider initialization** `GeminiProviderInitializationTest` + `GeminiChatConfigurationTest` PASS; **no real key**.
3. **Provider NONE** `DisabledAiServiceTest`, `AiControllerTest`, `AiSecurityTest`, `GeminiAiServiceTest#providerUnavailable...`, frontend `provider NONE` PASS.
4. **Valid Gemini API key** *mocked* Gemini responses + wiring PASS; **real key test NOT run** (no valid key).
5. **Invalid Gemini API key** `invalidApiKeyHandledGracefullyWithoutLeakingKey`, `invalidApiKey403Handled` PASS (mocked `401/403`); no key value in output; no raw provider body.
6. **Gemini API timeout** `timeoutHandledGracefully`, `responseTimeoutConfigured` PASS (mocked `TimeoutException` + slow response + `orTimeout`); connection-phase real-network timeout not measured.
7. **Employee count query** `employeeCountQuery`, `activeQuestionIsNotSwallowed...`, `ACTIVE_EMPLOYEE_COUNT`, `EMPLOYEE_COUNT`, Gemini `EMPLOYEE_COUNT/ACTIVE` + minimum context PASS.
8. **Department employee count query** `departmentEmployeeCountQuery`, `whichDepartment...`, Gemini `departmentEmployeeCountQuery`, `DEPARTMENT_EMPLOYEE_COUNT` classification + retrieval + context PASS.
9. **Today's attendance query** `todaysAttendanceQuery`, `absent...`, `whoIsAbsentToday`, Gemini `ABSENT_TODAY_*` PASS.
10. **Pending leave query** `pendingLeaveQuery`, `pendingLeaveCountPhrasing`, `PENDING_LEAVE`, `PENDING_LEAVE_COUNT`, Gemini `PENDING_LEAVE*` PASS; no `reason`.
11. **Monthly attendance summary** `monthlyAttendanceSummary*`, requested month, `Summarize this month's attendance`, `compareAttendanceAcrossDepartments`, empty DB PASS.
12. **Unauthorized AI request** `unauthorizedEmployeeRequestRestricted`, `employeeCannotSeeOthersPendingLeave`, `AiSecurityTest`, Gemini `unauthorizedAiRequestRestrictedBeforeGeminiCall`, controller tests PASS.
13. **Employee data isolation** `employeeDataIsolation`, `employeeCannotSeeOthersPendingLeave`, `MY_*`, Gemini `employeeDataIsolation`, `PERSONAL_PENDING_LEAVE`, `MY_*`, PII minimization PASS.
14. **Empty database handling** `emptyDatabaseHandling`, Gemini `emptyDatabaseHandling`, `UNSUPPORTED`, empty departments/attendance/leave + zeros PASS.
15. **Frontend-to-backend integration** `AiAssistantPage.test`, `aiApi.test`, backend `AiControllerTest`, `AiSecurityTest` PASS; **real browser + real backend + MySQL + live Gemini NOT run**; existing `FINAL_VERIFICATION_REPORT` (pre-existing, incl. `/admin/ai` real Docker + real MySQL, provider `none`, no live key) not claimed as testing *this* change; real `/admin/ai` check with `EMS_AI_PROVIDER=internal` + real data recommended.

### Gemini rate-limit / invalid-key / timeout extras
- `rateLimitHandledGracefully` `429` `RESOURCE_EXHAUSTED` PASS (mocked); SDK `RetryInterceptor` `429` + Spring retry configured; **live `429` not tested.**
- **Gemini `429` safe message**; no secrets; bounded attempts; backoff. 
- **Invalid key `401/403` safe**; app starts without key; provider reports `ready=false`; ask returns configuration message (unavailable) or invalid-key message (call attempted with rejected key).
- **API error `500`, `503`, empty response, `CompletionException`** safe; logs print exception *class name* only. **Log scan**: no key values; no PII inserted by AI logging. `AiSanitizer` tested. 
- **Read-only**: no repository mutation methods; no SQL; no `@Tool`; no Gemini tool callbacks; `internalToolExecutionEnabled=false`. 
- **Provider `NONE`** `matchIfMissing`, `havingValue=none`, controller `ObjectProvider`, unknown provider safe. 

---

## C. What is NOT verified (honesty)

- **No real Gemini API key / no live Gemini call.** Valid-key test uses mocked `ChatClient`. Invalid key / `429` / timeout are mocked unit tests, not live Google error reproductions. No claim  Gemini works  in production.
- **No live MySQL `docker-compose` run** in this session for *this* change; backend automated tests use H2 test profile; production Flyway + MySQL verified in pre-existing project reports but not re-run. 
- **Real `/admin/ai` browser test with `EMS_AI_PROVIDER=internal` + real data not performed here**; frontend + backend + security + integration tests performed; recommend staging `docker-compose` smoke.
- **Docker image build** status below; **Docker runtime** inside container not run; no production push.
- **No formal penetration test**; security verification = code review + unit + security + integration tests. 
- **No performance/load test**; no verification of real Gemini `connect` vs `read` phase split beyond defensive reflection; total call timeout + response `orTimeout` verified.
- **Per-user rate limiting implemented + tested; bounded provider retries + timeouts; `maxOutputTokens` cap; safe token usage telemetry. No arbitrary monetary pricing/cap invented; provider billing/quota must be checked.**

## D. Security verification

- Authn `401`, authz `403`/`restricted`, **authorization checked before retrieval + before Gemini**, ADMIN/HR/EMPLOYEE scope, **`PermissionService` HR permissions**, personal isolation, no cross-employee data, no secrets/PII, `AiSanitizer`, no secret logging, no arbitrary SQL, no writes, read-only transactions, backend enforcement (not frontend-only), input validation `@NotBlank @Size`, safe error mapping, **no key in `.env` committed** (`.gitignore`, `.dockerignore`), **no key in Docker**, **no key in frontend bundle**, legacy env alias not required, Railway-compatible. 
- Fake test keys (`test-api-key`, `fake-secret-key-12345`, `leakedKey`) only in test source; test asserts output does **not** contain them. No key values in this report.

## E. Frontend verification

**70/70 Vitest**; production build; provider status; `provider none/internal/gemini`; provider NONE message; suggested; input; ask; loading; error; history; clear; responsive `xs/sm`; `maxWidth`; word-break; conversation rendering; sanitized React; `provider` chip; `restricted`; sources; `model`; `ready`. Broken `Thinking` label replaced `Thinking...`. No secrets. 

## F. Docker compatibility

Production backend `Dockerfile`: `mvn -Pgemini`; no key at build; runtime env; `.dockerignore`. Frontend `Dockerfile` unchanged; only `VITE_API_URL`. Compose updated. `.gitignore`. **Build result:** see section G. **Railway:** existing env preserved; new Gemini vars optional; `provider=none|internal` doesn't require them; image already `-Pgemini`. 

## G. Docker image build result

```text
docker build -t ems-backend-ai-test ./backend      BUILD SUCCESS; Gemini classes + Spring AI libs in JAR; no /app/.env; Gemini Maven profile `-Pgemini`; retry after one external Maven Central read timeout
docker build -t ems-frontend-ai-test ./frontend    BUILD SUCCESS; production nginx image; no secrets; VITE_API_URL build arg only
docker compose -f docker-compose.yml -f docker-compose.prod.yml config --quiet   PASS
```
**No API key provided; Docker build does not require one; no key in image; no key in frontend bundle.** Built images `ems-backend-ai-test`, `ems-frontend-ai-test`. **Docker build runtime not started; no production push.**

## H. Remaining issues

See `AI_IMPLEMENTATION_REPORT.md`  6 + `AI_CONFIGURATION_GUIDE.md`  6. In short: live Gemini verification pending a valid explicitly-configured key; key `ready`   key validity; per-phase OkHttp timeouts defensive/reflective; intent classifier not full tool-calling; session-only history; no auto-failover Gemini internal on provider errors (explicit `EMS_AI_PROVIDER=internal` fallback); real Docker/MySQL smoke + staging + rate/cost limits + permission testing recommended. Nothing is represented as silently skipped; **not claiming all tests pass beyond those listed.**


---

## I. Railway-staging pre-check verification phase

### Current test counts
- Backend default: **130 / 130 PASS**
- Backend -Pgemini: **156 / 156 PASS** (mocked Gemini + real invalid-key + wiring; no real valid key)
- Frontend: **70 / 70 PASS**
- Frontend production build **PASS**; backend default + -Pgemini **PASS**; backend + frontend Docker **PASS**; Compose prod config **PASS**
- No production deployment; no real valid Gemini key; no existing production data; no volumes removed

### Real isolated MySQL + Flyway + restart + persistence (this verification phase)
`	ext
Separate ems-ai-verify-* backend + frontend + temporary DB ems_ai_verify_staging
MySQL connectivity                         PASS
Flyway validate                            PASS   2 migrations
Flyway migrate V1 + V2                     PASS   successfully applied 2 migrations
flyway_schema_history                      PASS   version 1 success=1; version 2 success=1
Backend startup                            PASS   Started EmployeeManagementApplication; provider=internal
Restart backend                            PASS
Persistence across restart                 PASS   counts match (persistence-counts-match=true)
Before/after lyway_schema_history       PASS
Before/after verification users          PASS   1 verification admin only
Before/after employees                   PASS    ; no fake records
Before/after leave_requests              PASS    
Cleanup                                    PASS   verification containers removed; verification DB created by test dropped; temp secrets removed
No existing volumes removed                PASS
No existing production data touched        PASS
Pre-existing ems-*-local apps           PASS   restarted; verification-only stop
`
**Isolated verification source:** real Docker + real MySQL; not mocked AI; no real Gemini. 

### Real authenticated ADMIN browser session (/admin/ai, internal, empty verification DB)
`	ext
Protected route before login             PASS
Disposable verification admin login      PASS
Navigate /admin/ai                     PASS
Provider status provider=internal      PASS; provider=none not shown
Ask + real response                      PASS   no mocked AI; errorCount=0; hasRenderedAssistant=true
Conversation history                     PASS   user + assistant; multiple turns
Clear conversation                       PASS   clearedFirst + clearedSecond + emptyState
Loading + error states                   PASS   real loading + rendered checks + unit tests
Logout                                   PASS   logoutClicked + logoutToLogin
Protected routes after logout            PASS
No console errors / page errors / failed requests   PASS   observed lists empty
`
**Questions tested in real session:** How many employees are currently active? · Show pending leave requests. · How many employees are absent today? · Give me a monthly attendance summary. · Which department has the most employees? · Show pending leave requests. · Clear conversation.

**Accuracy:** enderedNumber=0, actual read-only COUNT(*)=0, ccuracy=true, enderedNumber==actual; **empty-DB accuracy PASS; non-empty accuracy NOT TESTED**; no invented employee/attendance/leave records. 

**Department + attendance + pending + monthly + pending** real rendered on empty verification DB + unit + real DB checks. **Not** non-empty real DB accuracy. 

### Real Gemini verification phase
- Valid key **BLOCKED** (GEMINI_API_KEY, legacy SPRING_AI_GOOGLE_GENAI_API_KEY, .env, process: non-empty checks alse; no value printed)
- Successful real Gemini **BLOCKED**
- Real quota + live model + currently supported model + billing **BLOCKED**
- Real invalid-key **PASS** real Google GenAI provider shape + safe classifyError; full app real invalid key **NOT TESTED**
- Real provider 429, quota exhaustion, slow Gemini, real cancellation **BLOCKED**; **PASS mocked + local + unit**
- No secrets printed; no Railway deployment; no production data

### Rate + cost + staging readiness review
- Per-user per-instance rate limiting **PASS**; cluster-wide **BLOCKED / NOT TESTED**
- Output + input + timeout + retry + response-token controls **PASS**
- Safe usage telemetry **PASS**; estimatedCost=not-configured; no invented pricing
- Provider hard spend cap + organizational quota **BLOCKED / NOT TESTED**
- Shared Redis/DB/edge rate limits **BLOCKED / NOT TESTED**
- Secure key instructions **PASS** AI_CONFIGURATION_GUIDE.md
- Staging checklist **PASS** AI_STAGING_SECURITY_CHECKLIST.md
- AI_PRODUCTION_READINESS.md updated **PASS**; AI_SECURITY_REVIEW.md, AI_IMPLEMENTATION_REPORT.md, AI_CONFIGURATION_GUIDE.md, AI_TEST_REPORT.md updated **PASS**
- Formal penetration + dependency + image scan + TLS + secret rotation + production approval **NOT TESTED / BLOCKED**
- **Stop for approval; no production deployment.**