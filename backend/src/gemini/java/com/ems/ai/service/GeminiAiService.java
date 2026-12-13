package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.attendance.service.AttendanceService;
import com.ems.dashboard.service.DashboardService;
import com.ems.department.entity.Department;
import com.ems.department.repository.DepartmentRepository;
import com.ems.department.service.DepartmentService;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.employee.service.EmployeeService;
import com.ems.leave.dto.LeaveBalanceDto;
import com.ems.leave.dto.LeaveRequestResponse;
import com.ems.leave.service.LeaveService;
import com.ems.security.CustomUserDetails;
import com.ems.security.PermissionService;
import com.ems.security.Role;
import com.google.genai.errors.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * OPTIONAL Google Gemini provider through Spring AI. Compiled with the {@code gemini} Maven
 * profile; active when {@code ems.ai.provider=gemini}. Requires a server-side Gemini API key
 * (never sent to React, never logged); the app still starts and answers a safe configuration
 * message when Gemini is unavailable.
 *
 * <p>Read-only. Authorization is checked locally BEFORE any data retrieval. Gemini receives
 * only minimum authorized, sanitized, aggregated or explicitly-named data for the classified
 * question; no passwords, tokens, secrets, unrelated PII, or arbitrary SQL. Gemini cannot
 * bypass RBAC, execute SQL, or trigger writes. Unsupported questions are answered as
 * not currently supported. API errors, rate limits, invalid keys, and timeouts are handled
 * with safe messages.</p>
 */
@Service
@ConditionalOnClass(ChatClient.class)
@ConditionalOnProperty(name = "ems.ai.provider", havingValue = "gemini")
public class GeminiAiService implements AiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiAiService.class);

    private static final Executor GEMINI_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();

    private static final String SYSTEM_PROMPT = """
            You are a read-only employee-management assistant.
            Answer ONLY from the sanitized CONTEXT provided. Do not invent employees, numbers,
            dates, departments, attendance, leave, or salaries. If the context does not contain
            the answer, say you don't know or that it is not currently supported. Never reveal
            passwords, tokens, secrets, API keys, or unauthorized personal information. Never
            suggest or perform writes. Never produce SQL. Never imply you can access data beyond
            the provided context. Respect the stated role restrictions. Keep answers concise.
            If the context says a question is unsupported, say it is not currently supported.
            """;

    private static final String RESTRICTED =
            "I can't share that information. Employees can only see their own data, "
                    + "and organization-wide insights require HR or admin access.";

    private static final String NOT_SUPPORTED =
            "That question is not currently supported. I can answer read-only questions about employee "
                    + "counts, active employees, department headcounts, employees joined this month, "
                    + "attendance, absence, leave, and monthly summaries.";

    private static final String UNAVAILABLE_CONFIG =
            "Gemini provider is selected but not ready. Set GEMINI_API_KEY (or legacy "
                    + "SPRING_AI_GOOGLE_GENAI_API_KEY) on the server, verify EMS_AI_PROVIDER=gemini, "
                    + "and run a Gemini-enabled build (Maven profile 'gemini'). No API key is exposed "
                    + "to the browser.";

    private final ObjectProvider<ChatClient.Builder> chatClientBuilderProvider;
    private final DashboardService dashboardService;
    private final DepartmentService departmentService;
    private final LeaveService leaveService;
    private final AttendanceService attendanceService;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final AttendanceRepository attendanceRepository;
    private final EmployeeService employeeService;
    private final PermissionService permissionService;

    @Value("${spring.ai.google.genai.chat.options.model:gemini-2.5-flash}")
    private String model = "gemini-2.5-flash";

    @Value("${spring.ai.google.genai.api-key:}")
    private String springApiKey = "";

    @Value("${GEMINI_API_KEY:}")
    private String geminiApiKey = "";

    @Value("${SPRING_AI_GOOGLE_GENAI_API_KEY:}")
    private String legacyApiKey = "";

    @Value("${ems.ai.max-context-records:50}")
    private int maxContextRecords = 50;

    @Value("${ems.ai.gemini.response-timeout:30s}")
    private java.time.Duration responseTimeout = java.time.Duration.ofSeconds(30);

    public GeminiAiService(ObjectProvider<ChatClient.Builder> chatClientBuilderProvider,
                           DashboardService dashboardService,
                           DepartmentService departmentService,
                           LeaveService leaveService,
                           AttendanceService attendanceService,
                           EmployeeRepository employeeRepository,
                           DepartmentRepository departmentRepository,
                           AttendanceRepository attendanceRepository,
                           EmployeeService employeeService,
                           PermissionService permissionService) {
        this.chatClientBuilderProvider = chatClientBuilderProvider;
        this.dashboardService = dashboardService;
        this.departmentService = departmentService;
        this.leaveService = leaveService;
        this.attendanceService = attendanceService;
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.employeeService = employeeService;
        this.permissionService = permissionService;
    }

    @Override
    @Transactional(readOnly = true)
    public AiAskResponse ask(CustomUserDetails user, String question) {
        if (user == null) return restricted();
        String safeQuestion = sanitize(question == null ? "" : question.trim());
        if (safeQuestion.isBlank()) return answer(NOT_SUPPORTED, List.of("help"));

        // Classification uses ONLY the question text; no database retrieval before authorization.
        var analysis = AiIntentAnalyzer.analyze(safeQuestion, List.of());

        if (analysis.intent() == AiIntentAnalyzer.Intent.UNSUPPORTED) {
            return answer(NOT_SUPPORTED, List.of("help"));
        }

        if (!ready()) {
            return answer(UNAVAILABLE_CONFIG, List.of());
        }
        ChatClient.Builder chatClientBuilder = chatClientBuilderProvider.getIfAvailable();

        // ---- authorization + minimum-data retrieval BEFORE any Gemini call ----
        String context;
        try {
            context = buildSanitizedContext(user, analysis, safeQuestion);
        } catch (RestrictedException e) {
            return restricted();
        }

        ChatClient chatClient = chatClientBuilder == null ? null : chatClientBuilder.build();
        if (chatClient == null) return answer(UNAVAILABLE_CONFIG, List.of());
        long timeoutMillis = Math.max(1, responseTimeout == null
                ? 30_000 : responseTimeout.toMillis());

        String userPrompt = "CONTEXT:\n" + context + "\n\nQUESTION:\n" + safeQuestion;
        CompletableFuture<String> future = CompletableFuture.supplyAsync(
                () -> callGemini(chatClient, userPrompt), GEMINI_EXECUTOR);

        String response;
        try {
            response = future.orTimeout(timeoutMillis, TimeUnit.MILLISECONDS).join();
        } catch (CompletionException e) {
            future.cancel(true);
            log.warn("Gemini call failed ({})", e.getCause() == null
                    ? e.getClass().getSimpleName() : e.getCause().getClass().getSimpleName());
            return answer(classifyError(e), List.of());
        } catch (RuntimeException e) {
            future.cancel(true);
            log.warn("Gemini call failed ({})", e.getClass().getSimpleName());
            return answer(classifyError(e), List.of());
        }

        String out = sanitize(response == null ? "" : response);
        if (out.isBlank()) out = "The AI provider returned an empty response. Please try again.";
        return answer(out, List.of("gemini"));
    }

    /** Perform call + emit safe usage telemetry only; never log prompts, answers, keys, PII, or employee data. */
    private String callGemini(ChatClient chatClient, String userPrompt) {
        long started = System.currentTimeMillis();
        ChatClient.CallResponseSpec callResponse = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(userPrompt)
                .call();
        ChatResponse chatResponse = callResponse.chatResponse();
        String content;
        if (chatResponse == null) {
            content = callResponse.content();   // test/doubles or SDK response fallback
        } else {
            content = extractContent(chatResponse);
        }
        long durationMs = Math.max(0, System.currentTimeMillis() - started);
        Integer promptTokens = null, completionTokens = null, totalTokens = null;
        if (chatResponse != null && chatResponse.getMetadata() != null && chatResponse.getMetadata().getUsage() != null) {
            var usage = chatResponse.getMetadata().getUsage();
            promptTokens = usage.getPromptTokens();
            completionTokens = usage.getCompletionTokens();
            totalTokens = usage.getTotalTokens();
        }
        log.info("AI request provider=gemini model={} outcome=provider-success durationMs={} "
                        + "promptTokens={} completionTokens={} totalTokens={} estimatedCost=not-configured",
                model, durationMs, promptTokens, completionTokens, totalTokens);
        return content;
    }

    private static String extractContent(ChatResponse chatResponse) {
        if (chatResponse.getResult() == null || chatResponse.getResult().getOutput() == null) return "";
        String text = chatResponse.getResult().getOutput().getText();
        return text == null ? "" : text;
    }

    @Override
    public String provider() { return "gemini"; }

    @Override
    public boolean ready() {
        return hasApiKey() && chatClientBuilderProvider.getIfAvailable() != null;
    }

    private boolean hasApiKey() {
        return GeminiApiKeyCondition.firstNonBlank(springApiKey, geminiApiKey, legacyApiKey) != null;
    }

    @Override
    public String model() { return model; }

    // ---------- authorization ----------

    private boolean can(CustomUserDetails user, String permission) {
        if (user.getRole() == Role.ADMIN) return true;
        if (user.getRole() != Role.HR) return false;
        try {
            return permissionService.getHrPermissions().contains(permission);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void require(CustomUserDetails user, String permission) {
        if (!can(user, permission)) throw new RestrictedException();
    }

    private static final class RestrictedException extends RuntimeException { }

    // ---------- sanitized, per-intent minimum context ----------

    private String buildSanitizedContext(CustomUserDetails user,
                                         AiIntentAnalyzer.Analysis analysis,
                                         String question) {
        boolean admin = user.getRole() == Role.ADMIN;

        StringBuilder sb = new StringBuilder();
        sb.append("ROLE: ").append(user.getRole()).append("\n");
        sb.append("SCOPE: ").append(admin ? "organization-wide (authorized)"
                : user.getRole() == Role.HR ? "organization-wide per HR permissions, else own data"
                : "own data only").append("\n");
        sb.append("QUESTION_TYPE: ").append(analysis.intent()).append("\n");
        sb.append("TODAY: ").append(LocalDate.now()).append("\n");

        int limit = Math.max(1, Math.min(maxContextRecords, 200));

        switch (analysis.intent()) {
            case EMPLOYEE_COUNT -> {
                require(user, PermissionService.EMPLOYEE_READ);
                sb.append("TOTAL_EMPLOYEES: ").append(employeeRepository.countByDeletedAtIsNull()).append("\n");
            }
            case ACTIVE_EMPLOYEE_COUNT -> {
                require(user, PermissionService.EMPLOYEE_READ);
                sb.append("ACTIVE_EMPLOYEES: ")
                        .append(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE))
                        .append("\n");
            }
            case ACTIVE_EMPLOYEE_LIST -> {
                require(user, PermissionService.EMPLOYEE_READ);
                List<Employee> active = employeeRepository.findAll().stream()
                        .filter(e -> e.getDeletedAt() == null && e.getEmploymentStatus() == EmploymentStatus.ACTIVE)
                        .sorted(Comparator.comparing(Employee::getFullName))
                        .limit(limit).toList();
                sb.append("ACTIVE_EMPLOYEE_COUNT: ")
                        .append(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE))
                        .append("\n");
                sb.append("ACTIVE_EMPLOYEES (name;department;designation, names only - no contact info):\n");
                if (active.isEmpty()) sb.append("- (none)\n");
                for (Employee e : active) {
                    sb.append("- ").append(sanitize(e.getFullName())).append(";")
                            .append(e.getDepartment() == null ? "" : sanitize(nullToEmpty(e.getDepartment().getName())))
                            .append(";").append(sanitize(nullToEmpty(e.getDesignation()))).append("\n");
                }
            }
            case DEPARTMENT_EMPLOYEE_COUNT -> {
                require(user, PermissionService.EMPLOYEE_READ);   // authorization BEFORE retrieval
                List<Department> departments = departmentRepository.findAll();   // read-only; in-memory name match
                Department dept = resolveDepartment(departments, analysis.departmentName(), question);
                if (dept == null) {
                    sb.append("DEPARTMENT_NOT_FOUND: ").append(sanitize(nullToEmpty(analysis.departmentName())))
                            .append("\nAVAILABLE_DEPARTMENTS: ");
                    List<String> names = new ArrayList<>();
                    for (Department d : departments) if (d.getName() != null) names.add(sanitize(d.getName()));
                    sb.append(names.isEmpty() ? "(none)" : String.join(", ", names)).append("\n");
                } else {
                    long total = employeeRepository.countByDepartment_IdAndDeletedAtIsNull(dept.getId());
                    long active = employeeRepository.countByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(
                            dept.getId(), EmploymentStatus.ACTIVE);
                    sb.append("DEPARTMENT name=").append(sanitize(nullToEmpty(dept.getName())))
                            .append(" total=").append(total).append(" active=").append(active).append("\n");
                }
            }
            case DEPARTMENT_WITH_MOST_EMPLOYEES -> {
                require(user, PermissionService.EMPLOYEE_READ);
                sb.append("DEPARTMENTS (name,total,active):\n");
                var stats = departmentService.statistics();
                if (stats.isEmpty()) sb.append("- (none)\n");
                for (var d : stats) {
                    sb.append("- ").append(sanitize(nullToEmpty(d.departmentName()))).append(",")
                            .append(d.totalEmployees()).append(",").append(d.activeEmployees()).append("\n");
                }
            }
            case JOINED_THIS_MONTH -> {
                require(user, PermissionService.EMPLOYEE_READ);
                YearMonth ym = analysis.month() == null ? YearMonth.now() : analysis.month();
                long joined = employeeRepository.findAll().stream()
                        .filter(e -> e.getDeletedAt() == null && e.getJoiningDate() != null
                                && YearMonth.from(e.getJoiningDate()).equals(ym))
                        .count();
                sb.append("MONTH: ").append(ym).append("\n");
                sb.append("EMPLOYEES_JOINED_IN_MONTH: ").append(joined).append("\n");
            }
            case ABSENT_TODAY_COUNT, ABSENT_TODAY_LIST -> {
                require(user, PermissionService.ATTENDANCE_READ);
                var today = dashboardService.todayAttendance();
                long totalEmployees =
                        employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE);
                sb.append("DATE_TODAY_ATTENDANCE\n");
                sb.append("present=").append(today.present())
                        .append(" absent=").append(today.absent())
                        .append(" half_day=").append(today.halfDay())
                        .append(" leave=").append(today.leave())
                        .append(" no_record=").append(Math.max(0, totalEmployees - today.totalRecords()))
                        .append(" active_employees=").append(totalEmployees).append("\n");
                if (analysis.intent() == AiIntentAnalyzer.Intent.ABSENT_TODAY_LIST) {
                    List<Attendance> absent = attendanceRepository.findByAttendanceDateAndStatus(
                            LocalDate.now(), AttendanceStatus.ABSENT).stream().limit(limit).toList();
                    sb.append("ABSENT_TODAY (name;department):\n");
                    if (absent.isEmpty()) sb.append("- (none)\n");
                    for (Attendance a : absent) {
                        Employee e = a.getEmployee();
                        sb.append("- ").append(e == null ? "" : sanitize(e.getFullName())).append(";")
                                .append(e == null || e.getDepartment() == null
                                        ? "" : sanitize(nullToEmpty(e.getDepartment().getName()))).append("\n");
                    }
                }
            }
            case PENDING_LEAVE, PENDING_LEAVE_COUNT -> {
                require(user, PermissionService.LEAVE_READ);
                int pageSize = analysis.intent() == AiIntentAnalyzer.Intent.PENDING_LEAVE
                        ? Math.min(5, limit) : 1;
                var page = leaveService.search(null, null, "PENDING", null, null, null, PageRequest.of(0, pageSize));
                sb.append("PENDING_LEAVE_REQUESTS_TOTAL: ").append(page.totalElements()).append("\n");
                if (analysis.intent() == AiIntentAnalyzer.Intent.PENDING_LEAVE) {
                    sb.append("PENDING_LEAVE_SAMPLE (employee;leaveType;start;end;days - no reason/notes):\n");
                    if (page.content().isEmpty()) sb.append("- (none)\n");
                    for (LeaveRequestResponse r : page.content()) {
                        sb.append("- ").append(sanitize(nullToEmpty(r.employeeName()))).append(";")
                                .append(sanitize(nullToEmpty(r.leaveTypeName()))).append(";")
                                .append(r.startDate()).append(";").append(r.endDate()).append(";")
                                .append(r.numberOfDays() == null ? "" : r.numberOfDays().stripTrailingZeros().toPlainString())
                                .append("\n");
                    }
                }
            }
            case PERSONAL_PENDING_LEAVE -> {
                Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                if (employeeId == null) throw new RestrictedException();
                var page = leaveService.search(employeeId, null, "PENDING", null, null, null, PageRequest.of(0, 5));
                sb.append("MY_PENDING_LEAVE_REQUESTS_TOTAL: ").append(page.totalElements()).append("\n");
                sb.append("MY_PENDING_LEAVE (leaveType;start;end;days):\n");
                if (page.content().isEmpty()) sb.append("- (none)\n");
                for (LeaveRequestResponse r : page.content()) {
                    sb.append("- ").append(sanitize(nullToEmpty(r.leaveTypeName()))).append(";")
                            .append(r.startDate()).append(";").append(r.endDate()).append(";")
                            .append(r.numberOfDays() == null ? "" : r.numberOfDays().stripTrailingZeros().toPlainString())
                            .append("\n");
                }
            }
            case MONTHLY_ATTENDANCE -> {
                YearMonth ym = analysis.month() == null ? YearMonth.now() : analysis.month();
                int year = ym.getYear();
                int month = ym.getMonthValue();
                sb.append("MONTH: ").append(ym).append("\n");
                if (can(user, PermissionService.ATTENDANCE_READ)) {
                    var employees = employeeRepository.findAll().stream()
                            .filter(e -> e.getDeletedAt() == null).toList();
                    long present = 0, absent = 0, halfDay = 0, leave = 0;
                    java.math.BigDecimal hours = java.math.BigDecimal.ZERO;
                    for (Employee e : employees) {
                        var s = attendanceService.monthlySummary(e.getId(), year, month);
                        present += s.presentDays(); absent += s.absentDays(); halfDay += s.halfDayDays();
                        leave += s.leaveDays(); hours = hours.add(s.totalWorkingHours());
                    }
                    sb.append("ORGANIZATION_MONTHLY_ATTENDANCE employees=").append(employees.size())
                            .append(" present_days=").append(present).append(" absent_days=").append(absent)
                            .append(" half_day_days=").append(halfDay).append(" leave_days=").append(leave)
                            .append(" total_working_hours=").append(hours).append("\n");
                } else {
                    Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                    if (employeeId == null) throw new RestrictedException();
                    var s = attendanceService.monthlySummary(employeeId, year, month);
                    sb.append("MY_MONTHLY_ATTENDANCE present=").append(s.presentDays())
                            .append(" absent=").append(s.absentDays())
                            .append(" half_day=").append(s.halfDayDays())
                            .append(" leave=").append(s.leaveDays())
                            .append(" total_working_hours=").append(s.totalWorkingHours()).append("\n");
                }
            }
            case COMPARE_ATTENDANCE_DEPARTMENTS -> {
                require(user, PermissionService.ATTENDANCE_READ);
                YearMonth ym = analysis.month() == null ? YearMonth.now() : analysis.month();
                LocalDate from = ym.atDay(1);
                LocalDate to = ym.atEndOfMonth();
                List<Attendance> records = attendanceRepository.findByAttendanceDateBetween(from, to);
                sb.append("MONTH: ").append(ym).append("\n");
                sb.append("ATTENDANCE_BY_DEPARTMENT (name;present;absent;half_day;leave):\n");
                if (records.isEmpty()) sb.append("- (none)\n");
                Map<String, long[]> byDept = new LinkedHashMap<>();
                for (Attendance a : records) {
                    String deptName = a.getEmployee() != null && a.getEmployee().getDepartment() != null
                            ? a.getEmployee().getDepartment().getName() : "Unassigned";
                    long[] counts = byDept.computeIfAbsent(deptName, k -> new long[4]);
                    switch (a.getStatus()) {
                        case PRESENT -> counts[0]++;
                        case ABSENT -> counts[1]++;
                        case HALF_DAY -> counts[2]++;
                        case LEAVE -> counts[3]++;
                    }
                }
                for (var en : byDept.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                    sb.append("- ").append(sanitize(nullToEmpty(en.getKey()))).append(";")
                            .append(en.getValue()[0]).append(";").append(en.getValue()[1]).append(";")
                            .append(en.getValue()[2]).append(";").append(en.getValue()[3]).append("\n");
                }
            }
            case MY_LEAVE_BALANCE -> {
                Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                if (employeeId == null) throw new RestrictedException();
                int year = LocalDate.now().getYear();
                List<LeaveBalanceDto> balances = leaveService.balances(employeeId, year);
                sb.append("MY_LEAVE_BALANCE year=").append(year).append(":\n");
                if (balances.isEmpty()) sb.append("- (none)\n");
                for (LeaveBalanceDto b : balances) {
                    sb.append("- ").append(sanitize(nullToEmpty(b.leaveTypeName()))).append(":");
                    if (b.unlimited()) sb.append("unlimited");
                    else sb.append("available=")
                            .append(b.availableDays() == null ? "" : b.availableDays().stripTrailingZeros().toPlainString())
                            .append(" used=")
                            .append(b.usedDays() == null ? "" : b.usedDays().stripTrailingZeros().toPlainString());
                    sb.append("\n");
                }
            }
            case MY_ATTENDANCE -> {
                Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                if (employeeId == null) throw new RestrictedException();
                YearMonth ym = analysis.month() == null ? YearMonth.now() : analysis.month();
                var s = attendanceService.monthlySummary(employeeId, ym.getYear(), ym.getMonthValue());
                sb.append("MY_ATTENDANCE month=").append(ym)
                        .append(" present=").append(s.presentDays())
                        .append(" absent=").append(s.absentDays())
                        .append(" half_day=").append(s.halfDayDays())
                        .append(" leave=").append(s.leaveDays())
                        .append(" total_working_hours=").append(s.totalWorkingHours()).append("\n");
            }
            case UNSUPPORTED -> { /* short-circuited earlier */ }
        }
        return sb.toString();
    }

    private static Department resolveDepartment(List<Department> departments, String target, String question) {
        if (departments.isEmpty()) return null;
        String lowerQ = question == null ? "" : question.toLowerCase(Locale.ROOT);
        if (target != null) {
            for (Department d : departments) {
                if (eq(d.getName(), target) || eq(d.getCode(), target)) return d;
            }
            String lowerTarget = target.toLowerCase(Locale.ROOT);
            for (Department d : departments) {
                if (d.getName() != null && lowerQ.contains(d.getName().toLowerCase(Locale.ROOT))) return d;
                if (d.getName() != null && d.getName().toLowerCase(Locale.ROOT).contains(lowerTarget)) return d;
            }
        }
        for (Department d : departments) {
            if (d.getName() != null && lowerQ.contains(d.getName().toLowerCase(Locale.ROOT))) return d;
        }
        return null;
    }

    private static boolean eq(String a, String b) {
        return a != null && b != null && a.equalsIgnoreCase(b.trim());
    }

    private static String nullToEmpty(String s) { return s == null ? "" : s; }

    private static String sanitize(String s) { return AiSanitizer.sanitize(s == null ? "" : s); }

    // ---------- errors ----------

    private static String classifyError(Throwable e) {
        ApiException apiException = findCause(e, ApiException.class);
        int code = apiException == null ? -1 : apiException.code();

        // Flatten exception chain text (in-memory only; never logged/returned raw).
        StringBuilder chain = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (chain.length() > 4000) break;
            if (t.getMessage() != null) chain.append(t.getMessage()).append('\n');
            chain.append(t.getClass().getSimpleName()).append('\n');
        }
        String haystack = chain.toString().toLowerCase(Locale.ROOT);

        if (findCause(e, TimeoutException.class) != null
                || e instanceof java.util.concurrent.TimeoutException
                || haystack.contains("timeoutexception") || haystack.contains("timed out")
                || haystack.contains("timeout") || haystack.contains("deadline")) {
            return "The AI request timed out. Please try again; if it persists, check network access "
                    + "and the configured Gemini timeouts.";
        }
        if (code == 429 || haystack.contains("resource_exhausted") || haystack.contains("rate limit")
                || haystack.contains("ratelimit") || haystack.contains("too many requests")
                || haystack.contains("quota")) {
            return "Gemini rate limit or quota reached. Please wait a moment and try again; "
                    + "if it persists, check your Gemini API quota/billing.";
        }
        if (code == 401 || code == 403
                || haystack.contains("api key not valid") || haystack.contains("api key")
                && (haystack.contains("invalid") || haystack.contains("not valid") || haystack.contains("wrong"))
                || haystack.contains("invalid api key") || haystack.contains("invalid_api_key")
                || haystack.contains("api_key_invalid") || haystack.contains("unauthenticated")
                || haystack.contains("permission_denied") || haystack.contains("authentication")) {
            return "Gemini rejected the API key. Verify that a valid GEMINI_API_KEY is configured "
                    + "on the server (never in the browser). If the key is correct, check its permissions, "
                    + "restrictions, and quota.";
        }
        if (code >= 500 || haystack.contains("service unavailable") || haystack.contains("unavailable")) {
            return "Gemini is temporarily unavailable. Please try again shortly.";
        }
        return "The AI provider could not answer right now. Please try again, or set "
                + "EMS_AI_PROVIDER=internal to use the built-in read-only provider.";
    }

    private static <T extends Throwable> T findCause(Throwable e, Class<T> type) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (type.isInstance(t)) return type.cast(t);
            if (t.getCause() == t) break;
        }
        return null;
    }

    private AiAskResponse answer(String text, List<String> sources) {
        return AiAskResponse.of(sanitize(text), provider(), sources);
    }

    private AiAskResponse restricted() { return AiAskResponse.restricted(RESTRICTED, provider()); }
}
