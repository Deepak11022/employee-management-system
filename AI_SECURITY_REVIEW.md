# AI Security Review

**Scope:** AI Assistant `POST /api/v1/ai/ask`, `GET /api/v1/ai/status`, `internal`, `gemini`, `none`; read-only. **No production deployment.** Status values: **PASS**, **FAIL**, **BLOCKED**, **NOT TESTED**. **Mocked** vs **real** verification distinguished. No keys/tokens/PII printed; no secrets in repo/report.

---

## 1. Checklist

### Authentication / authorization

| Check | Status | Evidence / notes |
|---|---|---|
| Authentication required | **PASS** | Spring Security `.anyRequest().authenticated()`; `AiSecurityTest` real `@SpringBootTest` `POST /ask`, `GET /status`, invalid body unauthenticated → `401`. |
| Backend enforcement (not frontend-only) | **PASS** | `AiController` uses `@AuthenticationPrincipal`; `InternalAiService` + `GeminiAiService` check `Role`; React checks are UX only; `AiSecurityTest`. |
| Unauthenticated `401`, authorization `403` / `restricted` | **PASS** | `AiSecurityTest` `401`; service `restricted=true` refusals; `GlobalExceptionHandler`. |
| ADMIN organization-wide | **PASS** | `can()` `Role.ADMIN`; org queries + personal; `InternalAiServiceTest`, `GeminiAiServiceTest`, `EmsIntegrationTest`. |
| HR according to existing HR permissions | **PASS** | `PermissionService.getHrPermissions()` + `EMS_HR_PERMISSIONS`; `EMPLOYEE_READ`, `ATTENDANCE_READ`, `LEAVE_READ`; `hrRequiresMatchingPermission`, `hrWithPermissionCanQuery`. **No** `privileged=ADMIN\|\|HR`. |
| EMPLOYEE permitted personal only | **PASS** | `MY_*`, `PERSONAL_*`; personal `MONTHLY_ATTENDANCE`; `findEmployeeIdByUserId(user.getId())`; no org-wide fallback. |
| Employee data isolation | **PASS** | `employeeDataIsolation`, `employeeCannotSeeOthersPendingLeave`, Gemini `employeeDataIsolation`, `PERSONAL_*`, `MY_*`, `UNAUTHORIZED` + retrieval-suppression verification. No arbitrary `employeeId`, `orgId`, `role`, `sql`, `provider`, `privilege` accepted. |
| No unauthorized employee data disclosure | **PASS** | Authorization checked **before** retrieval; per-intent minimum context; unsupported checked first; restricted before Gemini; no retrieval when `restricted`. No emails/phones/names beyond answer-required + role-authorized minimal fields. |
| Authorization checked before retrieval | **PASS** | Gemini + internal restructured; classification uses question only; `require(user, perm)` / `can(user, perm)` precedes DB; unauthorized test verifies `departmentRepository`, `employeeRepository`, `leaveService`, `chatClientBuilder`, `attendanceService` not called. |

### Data minimization / privacy

| Check | Status | Evidence / notes |
|---|---|---|
| Gemini minimum authorized data only | **PASS** | Per-intent `CONTEXT`, aggregates + explicitly-needed fields only; `ROLE`, `SCOPE`, `QUESTION_TYPE`, `TODAY`; no unrelated records. |
| No passwords / tokens / secrets / API keys | **PASS** | No key in prompt/output/log/frontend; `AiSanitizer` scrubs emails, phone-like, JWT-like, `password=`, `token=`, `secret=`, `api_key=`; provider invalid-key test checks fake key not returned; no key in Docker image / `.env` committed. |
| No unrelated PII | **PASS** | No email, phone, address, DOB, employeeCode, salary, `reason`, `approvalRemarks`, `approvedBy`, check-in times, remarks, `userId`; name+department+designation only for `show active`, `who absent`, `pending leave`; pending leave `employee;leaveType;start;end;days`; `AiSanitizer`. |
| No arbitrary SQL / no write operations | **PASS** | No SQL generation; no `@Tool`; `internalToolExecutionEnabled=false`; `googleSearchRetrieval=false`; `@Transactional(readOnly=true)`; no mutation repository methods; controller only `POST /ask` + `GET /status`. |
| No privilege escalation / RBAC bypass | **PASS** | `user` only from authenticated `CustomUserDetails`; no frontend role trust; no provider direct DB; no hidden admin; no token/API key in browser. |
| Gemini doesn't receive unauthorized data | **PASS** | `buildSanitizedContext` runs only after `require`; restricted requests throw before retrieval; no key/data in logs; minimum data. |
| Output sanitization | **PASS** | `AiSanitizer.sanitize` on question/output/answer; safe provider errors; no raw provider body; `server.error.include-message=never`. |

### Validation / errors / logging

| Check | Status | Evidence / notes |
|---|---|---|
| Input validation | **PASS** | `@Valid @NotBlank @Size(max=2000)`, trim, safe `400`; unsupported safe; no arbitrary fields; UI `maxLength=2000`. |
| Safe error handling | **PASS** | `classifyError`, `GlobalExceptionHandler`, `toApiError`; no stack/provider internals; no raw key/provider body; no secrets. |
| Invalid API key safe | **PASS real provider error shape + PASS mocked app** | Real Google GenAI invalid key `400` `API key not valid`, passed to actual `classifyError`, returns `Gemini rejected the API key`, no raw message/key. Mocked `400/401/403` app tests. **Real valid key NOT tested.** |
| Rate-limit safe | **PASS per-user + PASS mocked provider `429`; real provider `429` BLOCKED** | Per-user `429`; `RESOURCE_EXHAUSTED`/`429`/quota/rate-limit → safe; `Retry-After` not emitted; provider retries bounded; live Google `429` **BLOCKED** no quota-exhausted key. |
| Secrets in logs | **PASS code + test + scan** | Failure logs exception class only; usage logs token counts + `estimatedCost=not-configured`, no content; `AiSanitizer`; no API key value logged; `.gitignore`, `.dockerignore`; repo + frontend + Docker scans; generated crash logs removed. |
| No sensitive verification artifacts | **PASS** | Isolated verification secrets in temporary files, not repo/report; no printing key values; no fake production records inserted; no existing DB/volume modified; temporary generated test keys only in test source. |

### Rate / cost / resource controls

| Check | Status | Evidence / notes |
|---|---|---|
| Per-user request rate limiting | **PASS** | Fixed window `EMS_AI_RATE_LIMIT_MAX_REQUESTS=20`, `EMS_AI_RATE_LIMIT_WINDOW_SECONDS=60`, per authenticated id, per instance; tests; `0` explicitly disables; no silent arbitrary provider pricing. **Cluster-wide BLOCKED until shared store/edge**. |
| Maximum input length | **PASS** | `@Size(max=2000)` + UI; test `2000` ok / `2001` rejected. |
| Maximum response token limit | **PASS** | `EMS_AI_GEMINI_MAX_RESPONSE_TOKENS=800`, `maxOutputTokens`, test; `0` removes app cap. |
| Request timeout | **PASS** | `EMS_AI_GEMINI_CONNECT_TIMEOUT`, `EMS_AI_GEMINI_RESPONSE_TIMEOUT`, SDK `callTimeout`, service `orTimeout`, `callTimeoutMillis`, `connect/read/write`, mocked + local slow check; real Gemini slow **BLOCKED**. |
| Retry + cost explosion | **PASS bounded; monetary hard cap NOT TESTED** | Bounded SDK attempts + backoff + timeouts + output cap + per-user; `429` safe. No invented monetary pricing; provider quota + spend hard limit **required production**. |
| Cost / usage logging without sensitive content | **PASS usage + `not-configured` cost; real billing NOT TESTED** | Prompt/completion/total tokens + duration + model; no content; `estimatedCost=not-configured`; no raw provider error; **no monetary cost computed without verified pricing**; verify Google billing separately **BLOCKED** no real key. |
| Repeated requests | **PASS** | Per-user fixed window; rejected requests not counted; `429`; provider retry separately bounded. |

---

## 2. Timeout verification (Phase 6)

Preserved defensive OkHttp configuration in `GeminiChatConfiguration.applyOkHttpTimeouts`.

| Check | Status | Verification |
|---|---|---|
| Total `callTimeout` | **PASS** | `HttpOptions.timeout(connect+response)`, OkHttp `callTimeout=connect+response`, test `callTimeoutMillis`, local real HTTP slow-server `callTimeout` `GenAiIOException` + timeout category. |
| Response timeout | **PASS mocked + SDK read** | Service `orTimeout(response)`, `responseTimeoutConfigured` slow mocked + timeout `classifyError`; OkHttp `readTimeout=response`; real Gemini slow **BLOCKED**. |
| Connection timeout | **PASS config + field; real connect test NOT TESTED** | OkHttp `connectTimeout=connect`, test `connectTimeoutMillis`, combined `callTimeout`; independent real network timeout not measured. |
| Slow API responses | **PASS local slow server + mocked slow Gemini; real Gemini BLOCKED** | Local `HttpServer` slow + total timeout; `orTimeout` slow `ChatClient`; output propagation safe. |
| Cancellation + error propagation | **PASS local `future.cancel(true)`, safe propagation; provider-side cancellation NOT TESTED** | `future.cancel(true)`, `orTimeout`, `CompletionException`, `RuntimeException`, `classifyError`; exact SDK interrupt/cancellation inside OkHttp not independently verified. |
| SDK per-phase controls defensive | **PASS + documented limitation** | Google GenAI 1.37.0 doesn't publicly expose every underlying OkHttp phase; `applyOkHttpTimeouts` applies `connect`, `read`, `write`, `call`, `HttpOptions` when reachable; **total `callTimeout` + service `orTimeout` are guaranteed**; failure leaves total. |
| Connection/response knobs honesty | **PASS** | Both properties configured + applied where possible; no claim that SDK natively exposes independent phases; no live Google timeout test. |

---

## 3. Unsupported questions (Phase 7)

| Check | Status | Notes |
|---|---|---|
| No invented answers | **PASS** | `UNSUPPORTED` returns `not currently supported`; `DisabledAiService` no stats; Gemini `UNSUPPORTED` **not called**; Gemini only answers `CONTEXT`, can't invent; empty DB zeros. |
| Clearly communicate unsupported | **PASS** | `NOT_SUPPORTED`, supported list; `provider=none` configuration message; `restricted` distinct. |
| No claim Gemini processed when it didn't | **PASS** | `UNSUPPORTED`, `UNAVAILABLE`, `RESTRICTED`, `provider=none` short-circuit; `provider` field truthful; no silent internal answer labeled Gemini. |
| Internal only supported operations | **PASS** | Real DB supported intents; `UNSUPPORTED`; no arbitrary SQL. |
| Complex questions not supported | **PASS documented** | Complex `UNSUPPORTED`; not claimed; **no automatic hidden fallback on Gemini error**. |
| Fallback configuration | **PASS** | `EMS_AI_PROVIDER=internal`; `none` safe; `gemini` safe error; `ObjectProvider` no-key `GeminiUnavailableChatModel` never called; **not automatic Gemini→internal failover** (explicitly documented); `GeminiAiService` error suggests `EMS_AI_PROVIDER=internal`. |

---

## 4. Real-world verification status

| Phase | Check | Status | Notes |
|---|---|---|---|
| Real Gemini | valid key + real response | **BLOCKED** | No valid key configured/explicitly available. **No claim live Gemini.** |
| Real Gemini | actual key validity + quota + live model + currently supported model | **BLOCKED** live; **PASS** bundled `GEMINI_2_5_FLASH`, Spring AI `GoogleGenAiChatModel`, `maxOutputTokens`, real invalid-key response shape | `gemini-2.5-flash`, Spring AI 1.1.8; no live quota. |
| Real Gemini | invalid key real provider | **PASS** real Google GenAI invalid-key error + `GeminiAiService.classifyError`; **PASS mocked app**; full app real invalid key **NOT TESTED** | `400 API key not valid`, safe category, no key/provider body printed. |
| Real Gemini | rate limit + quota real provider | **BLOCKED** real; **PASS mocked** `429`, `RESOURCE_EXHAUSTED`, quota; **PASS per-user `429`.** | |
| Real Gemini | timeout real provider | **BLOCKED** real Gemini; **PASS local slow server + mocked + unit.** | |
| Real MySQL + Docker | MySQL + Flyway + startup + AI + queries + persistence | **PASS partial real**; **BLOCKED remainder** | Real MySQL `Hikari` connected; Flyway `Successfully validated 2 migrations`, V1 applied in isolated; existing `ems-mysql-local`, `ems-backend-local` healthy; full verification not completed on memory-constrained host. |
| Real admin session | login `/admin/ai`, real response + accuracy + history + error + logout + protected routes | **BLOCKED** real data session; **PASS** real rendering/unit + existing pre-existing verification references + security test | No mocked Gemini claimed; no real data accuracy test this session; no existing records created/modified. |
| Security live review | formal penetration scan / cluster rate limit / hard spend / secret rotation | **NOT TESTED** | Unit + integration + code scans done; production checklist remains. |

**No FAIL items in executed tests.** Items not executed are **BLOCKED** or **NOT TESTED**, not represented as passed.


---

## 5. Railway-staging pre-check verification addendum

### Real isolated verification results
- **Real MySQL connectivity** PASS
- **Flyway** PASS: temporary fresh schema; **V1 + V2**; lyway_schema_history 1,1,2,1; Successfully validated 2; Successfully applied 2.
- **Backend startup** PASS; provider=internal.
- **Restart + persistence** PASS; before/after restart lyway_schema_history, verification users, employees, leave_requests counts match.
- **Real authenticated ADMIN /admin/ai session** PASS: protected route, disposable verification admin login, provider internal, real POST /ai/ask, rendered answers, history, clear, error rendering, logout + protected routes; no console/page/request errors; no mocked AI.
- **Empty-DB response accuracy** PASS: rendered  , actual read-only COUNT(*)=0, ccuracy=true. **No fake records**; **non-empty accuracy NOT TESTED.**
- **Department + attendance + pending leave + monthly attendance queries** PASS real rendered on empty DB + unit; no unrelated data. 
- **No existing production data/volumes touched**; verification containers removed; verification DB created by test dropped; verification temp secrets removed; pre-existing apps restarted; no deployment.

### Cleanup
- Source + generated scan: no key printed; no real key committed; no secret in reports. 
- .gitignore + .dockerignore; no Docker volumes removed. 
- Fake test keys only in test source; no production key. 

### Still BLOCKED / NOT TESTED
- Real valid Gemini key/quota/model + real provider 429, timeout, invalid key full app + cancellation. 
- Real **non-empty DB** accuracy vs inserted records (not inserted, per instruction). 
- Cluster-wide + shared + edge rate limiting; hard monetary spend; actual cost dashboards. 
- Formal pen test; scans; TLS; secrets rotation. 