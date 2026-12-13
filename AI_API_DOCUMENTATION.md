# AI Assistant API Documentation

Base URL `/api/v1`. **All AI endpoints require authentication** (`Authorization: Bearer <accessToken>`; obtain token via `POST /api/v1/auth/login`). **Read-only.** No secrets, API keys, passwords, tokens, unauthorized PII. No SQL. No write operations. Provider `none|internal|gemini`. No breaking changes to existing APIs.

Roles: **ADMIN** organization-wide; **HR** according to `PermissionService` `EMS_HR_PERMISSIONS` (`EMPLOYEE_READ`, `ATTENDANCE_READ`, `LEAVE_READ`, …); **EMPLOYEE** permitted personal data only. Authorization is **backend-enforced**; React role checks are not relied on. AI runs strictly as the authenticated user; no privilege escalation.

---

## POST `/api/v1/ai/ask`

Ask a natural-language question grounded in authorized employee data.

**Request**
```json
{ "question": "How many employees are currently active?" }
```
- `question` **required**, `@NotBlank`, `@Size(max=2000)`, trimmed; no other fields; no `role`, `employeeId`, `orgId`, `sql`, `provider`, or privilege fields honored.
- Content-Type `application/json`; `Authorization: Bearer <token>`.

**Response `200 OK` — `AiAskResponse`**
```json
{
  "answer": "12 employees are currently active.",
  "provider": "internal",          // none | internal | gemini
  "generatedAt": "2026-12-10T12:34:56.789Z",
  "sources": ["employees"],        // coarse source tags; no raw data
  "restricted": false              // true = authorization refusal
}
```
- `restricted=true` → safe refusal; **no** restricted data retrieval/sent anywhere; `sources=[]`.
- `provider=none` → safe configuration message; **no invented answer**.
- `provider=gemini` → Gemini answered from minimum sanitized context; Gemini **unavailable / invalid key / rate-limit / timeout / API error** → safe classified message (no raw provider error); `provider=gemini`, `sources=[]`.
- `provider=internal` → real MySQL reads; sanitized; `sources` e.g. `employees`, `departments`, `attendance`, `leave_requests`, `leave_balances`, `help`.
- **Unsupported** (authenticated, valid format, question not supported) → `200` with `answer` = *“not currently supported”* + supported list, `restricted=false`. Not a hard error.

**Errors** (`ApiError`, safe messages; no internals/stack/secrets; correlation id)
```json
{ "status": 400, "error": "Validation Failed", "message": "...", "path": "/api/v1/ai/ask", "timestamp": "...", "requestId": "...", "details": [] }
```
- `400` blank `question`, `question.length > 2000`, malformed JSON, invalid body
- `401` missing/invalid/expired token; `403` authorization denied at filter/security layer (service-level denials return `restricted` responses); `429` only if infrastructure rate-limits *EMS itself* (Gemini `429` inside provider → safe `200` provider-unavailable message); `500` safe `"An unexpected error occurred"`-style server error; `503` not used by AI provider failures (mapped to safe provider message).
- `GlobalExceptionHandler`; `server.error.include-message=never`. No raw DB/provider errors.

**cURL**
```bash
curl -sS -X POST http://localhost:8080/api/v1/ai/ask \
  -H "Authorization: Bearer $ACCESS_TOKEN" -H "Content-Type: application/json" \
  -d '{"question":"Which department has the most employees?"}'
```

**Suggested / supported questions**
- How many employees are currently active?
- Which department has the most employees? · Which department has the highest headcount?
- How many employees are absent today? · Who is absent today?
- Show pending leave requests. · How many leave requests are pending?
- Give me a monthly attendance summary. · Summarize this month's attendance. · monthly attendance for November 2025
- How many employees work in the IT department? · How many employees work in IT?
- Show active employees. · How many employees are currently active?
- How many employees joined this month? · How many employees joined in November 2025?
- Compare attendance across departments. · Attendance by department
- (Employee) my pending leave · my leave balance · my attendance · my monthly attendance summary

---

## GET `/api/v1/ai/status`

Provider status for UI. **Requires authentication.** No secrets.

**Response `200 OK` — `AiStatusResponse`**
```json
{
  "provider": "internal",     // actual active provider; "none" if disabled/unavailable
  "configured": true,         // provider != none
  "ready": true,              // best-effort readiness; for Gemini = ChatModel/key configured, NOT live key verification
  "model": null,              // e.g. "gemini-2.5-flash" for gemini; null otherwise
  "message": "Internal read-only AI provider is active, grounded in authorized employee data."
}
```
Messages:
- `provider=none` → “not configured… `EMS_AI_PROVIDER=internal` / `EMS_AI_PROVIDER=gemini`, `GEMINI_API_KEY`, `-Pgemini`…”
- `provider=gemini`, `ready=false` → configuration guidance; no key value.
- `provider=gemini`, `ready=true` → Gemini active read-only; **not** proof key is valid/quota remains; first real call verifies.
- `provider=internal`, `ready=true`.
`provider` is never `none` when a provider is configured **and working**.

**Errors**: `401` unauthenticated; safe `500`. 

---

## Frontend contract (`/admin/ai`, `AiAssistantPage`, `aiApi`)

- `aiApi.ask(question)` → `POST /ai/ask` `{ question }` → `AiAnswer`. 
- `aiApi.status()` → `GET /ai/status`. 
- `AiAnswer` `{ answer, provider, generatedAt, sources, restricted }`. `AiProviderStatus` `{ provider, configured, ready, model, message }`.
- Conversation history session-only; `Clear conversation`. Suggested buttons. Loading. Errors. Provider chip `provider: X`. `toApiError`. `apiClient` `VITE_API_URL`, `/api/v1`, Bearer, 30s, refresh. No keys; no `dangerouslySetInnerHTML`. Role routes/menus `/admin/ai` (ADMIN), `/hr/ai` (HR), `/employee/ai` (EMPLOYEE); requested `/admin/ai`; **backend authorization independently enforced**.

---

## Provider selection & data minimization

```bash
EMS_AI_PROVIDER=none|internal|gemini
```
Gemini (`mvn -Pgemini`; `GEMINI_API_KEY`; `EMS_AI_GEMINI_MODEL=gemini-2.5-flash`; timeouts `EMS_AI_GEMINI_CONNECT_TIMEOUT`, `EMS_AI_GEMINI_RESPONSE_TIMEOUT`). See `AI_CONFIGURATION_GUIDE.md`.

**Authorization before retrieval.** Gemini receives only minimum authorized data for classified question; aggregated/named data only when answering; no unrelated fields; `AiSanitizer`. Org-wide requires ADMIN/HR permission; EMPLOYEE personal; no other employees. Never `password`, `token`, `secret`, `apiKey`, `employeeCode`, `email`, `phone`, leave `reason`, `approvalRemarks`, salary, DOB, address, etc. **No arbitrary SQL; no tool calls; no mutations.**
