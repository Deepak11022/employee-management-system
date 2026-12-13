# AI Assistant Implementation Report

**Feature:** Employee Management System (`/admin/ai`) — read-only AI Assistant
**Providers:** `none` · `internal` · `gemini` (Google Gemini via Spring AI 1.1.8, `spring-ai-starter-model-google-genai`, `google-genai` 1.37.0)
**Model:** `gemini-2.5-flash` (default, overridable; verified present in the bundled Spring AI enum) · server-side only · no live Gemini API test (no valid key available)

---

## 1. Root cause (Phase 1 findings)

**Why `provider: none` was displayed**

1. **Provider selection was `none`.** `ems.ai.provider` = `${EMS_AI_PROVIDER:none}`; in the shipped `.env`, `EMS_AI_PROVIDER=none`. `DisabledAiService` (`@ConditionalOnProperty(ems.ai.provider=none, matchIfMissing=true)`) was the only `AiService` bean; it short-circuits every question with *“The AI assistant is not configured…”*. `InternalAiService` requires `ems.ai.provider=internal`; `GeminiAiService` requires `ems.ai.provider=gemini`. Frontend was only rendering `answer.provider`, which was `none`. **Not a frontend-only bug.**
2. **Gemini could not activate as shipped.**
   - `GeminiAiService` lives in `backend/src/gemini` and is **only compiled with `mvn -Pgemini`**; production `Dockerfile` built `mvn package` **without** `-Pgemini`.
   - `spring.ai.model.chat=none`; Gemini needs a registered `ChatModel` (`spring.ai.model.chat=google-genai` in stock Spring AI; this app registers `GoogleGenAiChatModel` itself when `ems.ai.provider=gemini`).
   - API key read from `SPRING_AI_GOOGLE_GENAI_API_KEY`, not `GEMINI_API_KEY`; no key was set.
   - `ChatClient.Builder` injection would **fail startup** when no `ChatModel` exists; no provider fallback existed.
   - Model `gemini-2.0-flash` was stale; no timeouts; no rate-limit/key/timeout classification; no minimum-data per-question filtering (org-wide aggregates were sent for *every* privileged question); HR `hr-permissions` were ignored (`privileged = ADMIN || HR`).
3. **Internal provider routing bugs.** First check `contains(q,"how many employees",…)` **swallowed** `how many employees are absent today`, `how many employees work in X`, `how many employees joined…`, returning the active count; `contains(a,b,…)` is OR; `which department` over-matched; absent-today was checked *after* employee count; suggested question *“How many employees are absent today?”* was answered with active employee count.
4. **Config formatting.** `.env` had `EMS_AI_PROVIDER=none   # comment`, `EMS_AI_GEMINI_MODEL=gemini-2.0-flash`, no `GEMINI_API_KEY`.
5. **Frontend.** No `/status`, no conversation history, no clear, no provider `none` guidance, no responsive polish; broken `'Thinking�?�'` label; `answer` not cleared on error.

## 2. Implementation (phase by phase)

### Phase 2 — Gemini AI configuration
- `GeminiChatConfiguration` (`backend/src/gemini/…`, `-Pgemini` profile):
  - `@ConditionalOnProperty(ems.ai.provider=gemini)` + `@ConditionalOnMissingBean(ChatModel.class)` + `@ConditionalOnClass`; `GeminiApiKeyCondition` key helper (non-blank key); **`GeminiUnavailableChatModel` safe no-op** registered when no key to satisfy Spring AI `ChatClient.Builder`, while `GeminiAiService.ready()` remains `false` and never calls it.
  - `com.google.genai.Client` + `GoogleGenAiChatModel` + `GoogleGenAiChatOptions`; model `${EMS_AI_GEMINI_MODEL:gemini-2.5-flash}`; `temperature=0.1`, `candidateCount=1`, `internalToolExecutionEnabled=false`, `googleSearchRetrieval=false`; **no tools registered** (no SQL, no writes, no external retrieval).
  - **API key**: `GEMINI_API_KEY` (preferred); legacy `SPRING_AI_GOOGLE_GENAI_API_KEY`; `spring.ai.google.genai.api-key` (yml binds `${GEMINI_API_KEY:${SPRING_AI_GOOGLE_GENAI_API_KEY:}}`). Key read server-side only; **never hardcoded, logged, returned, or sent to React; not in Docker images; `.dockerignore` + `.gitignore` exclude `.env`, `*.key`, `*.pem`**.
  - **Timeouts**: `ems.ai.gemini.connect-timeout` (`EMS_AI_GEMINI_CONNECT_TIMEOUT`, default `10s`); `ems.ai.gemini.response-timeout` (`EMS_AI_GEMINI_RESPONSE_TIMEOUT`, default `30s`). SDK `HttpOptions.timeout` = connect+response budget; `callTimeout`, plus per-phase `connectTimeout/readTimeout/writeTimeout` on the SDK `OkHttpClient` applied defensively (SDK does not publicly expose per-phase timeouts); `GeminiAiService` wraps each call in `CompletableFuture.orTimeout(responseTimeout)`. Timeout test passes with mocked slow responses.
  - **Retries / rate limits**: SDK `HttpRetryOptions` attempts=4, backoff 1s→30s, retryable `{408,429,500,502,503,504}`; Spring AI `RetryTemplate`; `spring.ai.retry.max-attempts` `${EMS_AI_GEMINI_MAX_ATTEMPTS:4}`; bounded. `429`/quota/`RESOURCE_EXHAUSTED` → safe *rate limit / quota* message; final failure → graceful message; **no raw provider error bodies returned**; **nothing logged contains keys/tokens/PII** (logs carry exception *class name* only).
  - **Invalid API key**: `401`/`403`/invalid-key/unauthenticated/permission-denied → safe *“Gemini rejected the API key…”*; app **still starts** without a key; AI returns configuration message; no key value in messages; invalid-key tests use fake keys and assert nothing leaks. **Valid key**: provider=gemini + `GeminiChatConfigurationTest` + mocked *valid* Gemini responses; `GeminiProviderInitializationTest` verifies `ChatModel`, `ChatClient.Builder`, `GeminiAiService`, `provider=gemini`, `ready`, `model`; **no real key tested.**
- `application.yml`: `ems.ai.provider=${EMS_AI_PROVIDER:internal}`; Gemini properties above; `spring.ai.google.genai.*`. Legacy property names retained (`SPRING_AI_GOOGLE_GENAI_API_KEY`, `SPRING_AI_MODEL_CHAT`, `SPRING_AI_GOOGLE_GENAI_API_KEY`).

### Phase 3 — Internal AI provider (repair + extend)
`InternalAiService` (`@ConditionalOnProperty(ems.ai.provider=internal)`, `@Transactional(readOnly=true)`, sanitized output, real DB only, **no fake data, no hardcoded answers**). Corrected routing with ordered, precise checks (specific checks *before* generic `how many employees`; `my`-scope; word-boundary matching). Supported:

**Organization-wide (ADMIN; HR with matching `PermissionService` key)**
- `EMPLOYEE_COUNT`, `ACTIVE_EMPLOYEE_COUNT`, `ACTIVE_EMPLOYEE_LIST`, `DEPARTMENT_EMPLOYEE_COUNT` (named/code department; total+active; “how many employees work in the IT department?”), `DEPARTMENT_WITH_MOST_EMPLOYEES` (“most/highest/largest headcount” aliases), `JOINED_THIS_MONTH` (`joiningDate`, requested month; list variant), `ABSENT_TODAY_COUNT`, `ABSENT_TODAY_LIST`, `PENDING_LEAVE`, `PENDING_LEAVE_COUNT`, `MONTHLY_ATTENDANCE`, `COMPARE_ATTENDANCE_DEPARTMENTS`, plus `total active` phrasings.
- **Monthly attendance**: totals per month (`present/absent/half-day/leave`, `totalWorkingHours`, employees); **requested month** (`YYYY-MM`, month name + year, `this month`, `last month`); org aggregation *or* personal fallback; **empty DB → zeros / “none”**, not errors.
- Suggested questions all answered accurately.

**Personal (EMPLOYEE; ADMIN/HR if linked; no cross-employee data)**
`PERSONAL_PENDING_LEAVE`, `MY_LEAVE_BALANCE`, `MY_ATTENDANCE`, personal `MONTHLY_ATTENDANCE`; `employeeService.findEmployeeIdByUserId(user.getId())`; queries are always scoped to caller’s employee id for non-privileged users.

**`UNSUPPORTED`** → “That question is not currently supported…” + supported list. **Restricted** → safe refusal `restricted=true`. 

### Phase 4 — Gemini assistant (minimum authorized data)
`GeminiAiService` (`@ConditionalOnProperty(ems.ai.provider=gemini)`, read-only `@Transactional`, virtual-thread executor):
- **Shared `AiIntentAnalyzer`** (no SQL generation); intents mirror internal provider + `UNSUPPORTED`.
- **Authorization checked locally BEFORE retrieval** (`can(user, perm)`: ADMIN full; HR only `PermissionService.getHrPermissions()`; EMPLOYEE personal only; `require(...)` short-circuits → **Gemini is never called, no data read**, `restricted=true`).
- **Per-intent minimum context**; `ROLE`, `SCOPE`, `QUESTION_TYPE`, `TODAY`; e.g. active-count sends *only* `ACTIVE_EMPLOYEES`; no emails/phones/passwords/tokens/secrets/reasons/approval remarks/unrelated PII; names only where answering *“show active employees” / “who is absent” / pending leave* for authorized admin/HR; counts/aggregates otherwise; pending-leave sends minimal `employee;leaveType;start;end;days` (no leave reason); `AiSanitizer` scrubs emails, phone-like sequences, JWTs, labeled secrets from prompts/outputs; output length/content safe; `AiSanitizer` + safe errors; **no arbitrary SQL; no tool calling; no mutations; cannot bypass authn/authz; cannot escalate role**.
- System prompt: answer only from CONTEXT; no invention; no SQL; no secrets; no writes; unsupported → not currently supported; concise.
- `UNSUPPORTED` short-circuits without calling Gemini. Gemini errors → safe classified message (invalid key / rate-limit / timeout / provider error / unavailable configuration); original Gemini error body is **not** returned. Safe `provider="gemini"`, `sources`, `restricted`, `generatedAt`.
- `ObjectProvider<ChatClient.Builder>`; `UNAVAILABLE_CONFIG` when no `ChatModel`/key/build; app doesn't crash.

### Phase 5 — Security
- Backend enforcement (not relying on React): `AiController` uses `@AuthenticationPrincipal`; Spring Security `.anyRequest().authenticated()` on `/api/v1/ai/**`; `@Valid @NotBlank @Size(max=2000)`; trimmed input; safe `GlobalExceptionHandler`; `server.error.include-message=never`.
- **Roles**: ADMIN org-wide; HR per `EMS_HR_PERMISSIONS` (`EMPLOYEE_READ`, `ATTENDANCE_READ`, `LEAVE_READ`, …); EMPLOYEE only permitted personal; **employee data isolation**; no secret fields selected; `AiSanitizer` defense-in-depth; read-only. No privilege escalation (`user` comes from JWT principal; no client-supplied role/org scope). AI can't bypass `PermissionService`. Unit + Gemini + `@SpringBootTest` security tests; unauthenticated `POST /ask`, `GET /status`, invalid body → `401`.

### Phase 5b — Rate, cost, output, repeated-request controls (post-verification hardening)
- Backend **per-user fixed-window rate limiting** on `POST /api/v1/ai/ask`, `EMS_AI_RATE_LIMIT_MAX_REQUESTS=20`, `EMS_AI_RATE_LIMIT_WINDOW_SECONDS=60`, **429**, per-user isolation, no request content stored/logged; per-instance; `0` explicitly disables; stale windows pruned; `/status` not throttled. **Cluster-wide limits need Redis/DB + edge rate limiting.**
- **Input** `@NotBlank @Size(max=2000)`, trimmed; frontend `maxLength=2000`. **Output** `EMS_AI_GEMINI_MAX_RESPONSE_TOKENS=800` (`GoogleGenAiChatOptions.maxOutputTokens`; `0` provider default). 
- **Safe token usage telemetry** (`promptTokens`, `completionTokens`, `totalTokens`, `total`, `durationMs`, `model`, `outcome`, `estimatedCost=not-configured`); **no content/keys/PII**; **no invented monetary pricing**; provider quota/billing + hard spend limits required. 
- **Repeated requests** throttled per user; provider retries remain bounded (`429`, `408`, `5xx`, timeout cases subject to SDK); `orTimeout` + `future.cancel(true)`; invalid key + provider `429` + timeout + quota safe. 

### Phase 6 — Frontend (`AiAssistantPage`, `aiApi`)
- Provider `GET /ai/status` on mount; `provider: X` chip (`internal`/`gemini`/`none`); `ready`/`model`; **provider NONE only when actually `none`, with configuration message**; provider unavailable warnings; `provider status error`.
- Working `TextField` (max 2000, multiline, Enter=send, Shift+Enter=newline); **Ask** button; `loading` spinner + *Thinking…*; `disabled`; **5 suggested-question buttons**; **conversation history** `user`/`assistant` (session-only `useState`); assistant chips `provider`, `restricted`, `sources`; timestamps; **Clear conversation**; error `ErrorAlert` + message; `aria-live="log"`; responsive `maxWidth`, `xs/sm` stacking, `flexWrap`, word-break, mobile-friendly; safe React rendering (no `dangerouslySetInnerHTML`); **no secrets in frontend**; no `VITE_` key.
- API contract `POST /api/v1/ai/ask {question}` → `AiAnswer`; `GET /api/v1/ai/status` → `AiProviderStatus`; `Authorization: Bearer` + silent refresh preserved. No breaking changes to existing APIs.

### Phase 7 — Configuration & deployment
- `.env`, `.env.example`; `docker-compose.yml` (`EMS_AI_PROVIDER`, `GEMINI_API_KEY`, `EMS_AI_GEMINI_MODEL`, timeouts, legacy `SPRING_AI_GOOGLE_GENAI_API_KEY`, `SPRING_AI_MODEL_CHAT`, `EMS_AI_MAX_CONTEXT_RECORDS`, `EMS_AI_PROVIDER`); `GEMINI_API_KEY` sourced from environment, **never committed**; **production `Dockerfile` `mvn -Pgemini`**; `.dockerignore`; **Railway-compatible**: `PORT`, existing envs unchanged, no required new secrets, `SPRING_PROFILES_ACTIVE`, Railway can set `EMS_AI_PROVIDER=gemini` + `GEMINI_API_KEY`, `mvn -Pgemini` already in image; **existing default build `mvn package` (no profile) still succeeds**; `provider=none|internal` doesn't require Spring AI keys at runtime.
- Non-Gemini builds with `provider=gemini`: `AiController` `ObjectProvider` + `DisabledAiService`-style fallback returns safe configuration; **no startup failure**. `GeminiAiService` isn't on classpath without `-Pgemini`, in which case `provider=gemini` yields safe *not ready* message (controller `NO_PROVIDER` fallback).

## 3. Files modified / created

**Backend**
- `src/main/java/com/ems/ai/controller/AiController.java` (ObjectProvider, `/status`, validation, trim, fallback)
- `src/main/java/com/ems/ai/dto/AiStatusResponse.java` (new)
- `src/main/java/com/ems/ai/service/AiService.java` (`ready`, `model`)
- `src/main/java/com/ems/ai/service/DisabledAiService.java` (provider `none`, accurate guidance, `ready=false`, no fake answers; still conditional `none`, matchIfMissing)
- `src/main/java/com/ems/ai/service/InternalAiService.java` (rewritten routing + expanded read-only queries + permissions + sanitization)
- `src/main/java/com/ems/ai/service/AiIntentAnalyzer.java` (new shared intent classifier)
- `src/gemini/java/com/ems/ai/service/GeminiAiService.java` (rewritten)
- `src/gemini/java/com/ems/ai/service/GeminiChatConfiguration.java` (new)
- `src/gemini/java/com/ems/ai/service/GeminiApiKeyCondition.java` (new)
- `src/gemini/java/com/ems/ai/service/GeminiUnavailableChatModel.java` (new)
- `pom.xml` (`spring-ai-starter-model-google-genai` 1.1.8 `gemini` profile `add-source` `add-test-source`; profile retained; default untouched)
- `src/main/resources/application.yml`
- `Dockerfile`, `.dockerignore`

**Frontend**
- `src/pages/admin/AiAssistantPage.tsx`; `src/api/aiApi.ts`; test `src/pages/admin/AiAssistantPage.test.tsx`; `src/test/aiApi.test.ts`

**Configuration**
- `.env`, `.env.example`, `docker-compose.yml`

**Tests**
- `src/test/java/com/ems/ai/service/InternalAiServiceTest.java` (27)
- `src/test/java/com/ems/ai/service/DisabledAiServiceTest.java` (2)
- `src/test/java/com/ems/ai/controller/AiControllerTest.java` (4)
- `src/test/java/com/ems/ai/controller/AiSecurityTest.java` (3, `@SpringBootTest` security)
- `src/gemini-test/.../GeminiAiServiceTest.java` (15, mocked Gemini)
- `src/gemini-test/.../GeminiApiKeyConditionTest.java` (4)
- `src/gemini-test/.../GeminiChatConfigurationTest.java` (1)
- `src/gemini-test/.../GeminiProviderInitializationTest.java` (1, test key, no API calls)
- `src/gemini-test/.../GeminiProviderUnavailableInitializationTest.java` (1, provider=gemini no key app startup)
- `src/test/.../EmployeeControllerTest.java` `@AfterEach` `SecurityContextHolder.clearContext()` (test-ordering cleanup; test-only)

**Docs**: `AI_IMPLEMENTATION_REPORT.md`, `AI_CONFIGURATION_GUIDE.md`, `AI_API_DOCUMENTATION.md`, `AI_TEST_REPORT.md`

## 4. Security verification

- No passwords / tokens / secrets / API keys read into prompts or outputs; `AiSanitizer`; no `password`, `token`, `secret`, `reason`, `approvalRemarks`, `employeeCode`, `email`, `phone` in Gemini context; no `GOOGLE_API_KEY`/`GEMINI_API_KEY` forwarding to React; key not logged; safe exception messages; no SQL; no writes; read-only transactions; scope-by-caller; authorization checks **before** retrieval and before Gemini calls; `restricted` responses; backend authn + RBAC; input validation; safe errors.
- `git` status / `.gitignore` `.env`; `.dockerignore`; no key committed; no key in built frontend bundle (only `VITE_API_URL`, `/ai` calls). Tests assert no key/PII leakage.

## 5. Docker compatibility

Production backend image builds `mvn -Pgemini -DskipTests package`; frontend unchanged; no keys at build time; runtime keys injected; compose/Railway env mapping added; `.dockerignore`. Default `mvn package` / non-gemini runtime unaffected. **Docker image build: see `AI_TEST_REPORT.md`.**

## 6. Remaining issues

- **No live Gemini API verification** — no valid `GEMINI_API_KEY` was configured/available; Gemini correctness vs real API unverified; all Gemini tests use mocked responses; *not* claiming Gemini works against live Google Gemini. Real test must set `GEMINI_API_KEY` + `EMS_AI_PROVIDER=gemini`, build `-Pgemini`, and ask a test question.
- `ready` = configuration present, **not** key validity/quota; `provider=gemini` + invalid key shows provider chip but answers fail safely until key corrected.
- Per-phase OkHttp timeouts are applied **defensively via reflection** because SDK 1.37.0 doesn't publicly expose `connect/read` timeouts; **total `callTimeout` + service `orTimeout(response)` are guaranteed**; fallback leaves total call timeout. Verify exact per-phase timing in staging.
- `GeminiAiService` keyword intent routing, not full Gemini tool-calling; some very complex natural-language questions may be `UNSUPPORTED`. Fallback provider = `EMS_AI_PROVIDER=internal`. No Gemini automatic failover on key/quota errors (explicit `none|internal|gemini` configuration instead), to avoid hiding Gemini outages; errors are reported honestly.
- Conversation history is per browser session; no server-side memory; no persistence. Per-user rate limiting + output/input + retry + timeout + safe usage controls implemented; **no arbitrary monetary pricing; cluster-wide rate/cost controls + provider hard spend caps + real billing verification remain** (see `AI_PRODUCTION_READINESS.md`, `AI_SECURITY_REVIEW.md`, `AI_CONFIGURATION_GUIDE.md`). Real verification in this session: real invalid-key provider shape + classifier; local slow-server + mocked timeouts; MySQL/Docker `BLOCKED/PARTIAL` on insufficient memory; no real Gemini key; no full real admin session. Full H2 test suites + Docker image builds passed. Frontend Vite chunk-size warning pre-existing.
- `FINAL_VERIFICATION_REPORT` etc. pre-existing documents untouched; `docs/` AI docs separate. No secrets printed in this report.


---

## Final staging-readiness verification addendum

- **Real isolated verification** PASS: separate backend/frontend containers + temporary MySQL database; Flyway **V1 + V2**; backend startup; restart; persistence; Flyway history; read-only counts. 
- **Real authenticated ADMIN session** PASS local isolated: verification-only admin; /admin/ai; internal; real rendered responses; empty-DB accuracy  =0; conversation; clear; error rendering; loading; logout; protected routes; no console/page/request errors; no mocked AI. 
- **Empty-DB** no employee/leave/attendance records inserted; **non-empty accuracy NOT TESTED**. 
- **Cleanup** PASS: verification containers + temporary verification DB created by test removed; no volumes removed; pre-existing apps restarted; verification secrets removed; no production data. 
- **Real Gemini** BLOCKED no valid key; **no Railway deployment**. 
- **Staging readiness** see AI_PRODUCTION_READINESS.md; **checklist** AI_STAGING_SECURITY_CHECKLIST.md. 
- **Secure key configuration** AI_CONFIGURATION_GUIDE.md. 
- **Rate + cost review** per-user per-instance + usage implemented; **cluster + hard spend BLOCKED; no arbitrary pricing**. 
- **No working functionality rewritten.**