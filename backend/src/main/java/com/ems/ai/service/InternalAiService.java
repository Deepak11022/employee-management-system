package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.attendance.service.AttendanceService;
import com.ems.dashboard.service.DashboardService;
import com.ems.department.entity.Department;
import com.ems.department.repository.DepartmentRepository;
import com.ems.department.dto.DepartmentStatsDto;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Built-in, read-only, data-grounded assistant. Answers supported employee-related questions
 * from real MySQL-backed data. Organization-wide questions require ADMIN, or HR with the
 * matching existing HR permission. EMPLOYEE users only ever see their own permitted data.
 * No secrets, no PII beyond names already visible to the authorized role. No writes.
 */
@Service
@ConditionalOnProperty(name = "ems.ai.provider", havingValue = "internal")
public class InternalAiService implements AiService {

    private static final String RESTRICTED =
            "I can't share that information. Employees can only see their own data, "
                    + "and organization-wide insights require HR or admin access.";

    private static final String NOT_SUPPORTED =
            "That question is not currently supported. I can answer read-only questions about: "
                    + "active employee counts, which department has the most employees, employees per department, "
                    + "employees joined this month, active employees, employees absent today, pending leave requests, "
                    + "monthly attendance summaries, attendance compared across departments, your leave balance, "
                    + "your pending leave, and your attendance.";

    private final DashboardService dashboardService;
    private final DepartmentService departmentService;
    private final LeaveService leaveService;
    private final AttendanceService attendanceService;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final AttendanceRepository attendanceRepository;
    private final EmployeeService employeeService;
    private final PermissionService permissionService;

    public InternalAiService(DashboardService dashboardService,
                             DepartmentService departmentService,
                             LeaveService leaveService,
                             AttendanceService attendanceService,
                             EmployeeRepository employeeRepository,
                             DepartmentRepository departmentRepository,
                             AttendanceRepository attendanceRepository,
                             EmployeeService employeeService,
                             PermissionService permissionService) {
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

        // Classification uses ONLY the question text; no database retrieval before authorization.
        var analysis = AiIntentAnalyzer.analyze(question, List.of());

        return switch (analysis.intent()) {
            case EMPLOYEE_COUNT -> {
                if (!can(user, PermissionService.EMPLOYEE_READ)) yield restricted();
                long total = employeeRepository.countByDeletedAtIsNull();
                yield answer(total + " employee(s) total; "
                        + employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)
                        + " currently active.", "employees");
            }
            case ACTIVE_EMPLOYEE_COUNT -> {
                if (!can(user, PermissionService.EMPLOYEE_READ)) yield restricted();
                long active = employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE);
                yield answer(active + " employee(s) are currently active.", "employees");
            }
            case ACTIVE_EMPLOYEE_LIST -> {
                if (!can(user, PermissionService.EMPLOYEE_READ)) yield restricted();
                List<Employee> active = employeeRepository.findAll().stream()
                        .filter(e -> e.getDeletedAt() == null
                                && e.getEmploymentStatus() == EmploymentStatus.ACTIVE)
                        .sorted(Comparator.comparing(Employee::getFullName))
                        .toList();
                if (active.isEmpty()) yield answer("No employees are currently active.", "employees");
                StringBuilder sb = new StringBuilder();
                sb.append(active.size()).append(" active employee(s):");
                int limit = Math.min(active.size(), 25);
                for (int i = 0; i < limit; i++) {
                    Employee e = active.get(i);
                    sb.append("\n- ").append(e.getFullName());
                    if (e.getDepartment() != null && e.getDepartment().getName() != null) {
                        sb.append(" - ").append(e.getDepartment().getName());
                    }
                    if (e.getDesignation() != null && !e.getDesignation().isBlank()) {
                        sb.append(", ").append(e.getDesignation());
                    }
                }
                if (active.size() > limit) sb.append("\n... and ").append(active.size() - limit).append(" more.");
                yield answer(sb.toString(), "employees");
            }
            case DEPARTMENT_EMPLOYEE_COUNT -> {
                if (!can(user, PermissionService.EMPLOYEE_READ)) yield restricted();   // authorization BEFORE retrieval
                List<Department> departments = departmentRepository.findAll();
                Department dept = resolveDepartment(departments, analysis.departmentName(), question);
                if (dept == null) {
                    yield answer("No department named \"" + safe(analysis.departmentName())
                            + "\" was found. Departments: " + departmentNamesCsv(departments), "departments");
                }
                long total = employeeRepository.countByDepartment_IdAndDeletedAtIsNull(dept.getId());
                long active = employeeRepository.countByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(
                        dept.getId(), EmploymentStatus.ACTIVE);
                if (analysis.list()) {  // 'active' flag reuse: activeOnly
                    yield answer("The " + dept.getName() + " department has " + active
                            + " active employee(s) (of " + total + " total).", "departments");
                }
                yield answer("The " + dept.getName() + " department has " + total + " employee(s) ("
                        + active + " currently active).", "departments");
            }
            case DEPARTMENT_WITH_MOST_EMPLOYEES -> {
                if (!can(user, PermissionService.EMPLOYEE_READ)) yield restricted();
                List<DepartmentStatsDto> stats = departmentService.statistics();
                if (stats.isEmpty()) yield answer("No departments exist yet.", "departments");
                yield stats.stream().max(Comparator.comparingLong(DepartmentStatsDto::totalEmployees))
                        .filter(d -> d.totalEmployees() > 0)
                        .map(d -> answer("The department with the most employees is " + d.departmentName()
                                + " (" + d.departmentCode() + ") with " + d.totalEmployees() + " employee(s).",
                                "departments"))
                        .orElse(answer("No departments have employees yet.", "departments"));
            }
            case JOINED_THIS_MONTH -> {
                if (!can(user, PermissionService.EMPLOYEE_READ)) yield restricted();
                YearMonth ym = analysis.month() == null ? YearMonth.now() : analysis.month();
                List<Employee> joined = employeeRepository.findAll().stream()
                        .filter(e -> e.getDeletedAt() == null && e.getJoiningDate() != null
                                && YearMonth.from(e.getJoiningDate()).equals(ym))
                        .sorted(Comparator.comparing(Employee::getJoiningDate))
                        .toList();
                StringBuilder sb = new StringBuilder();
                sb.append(joined.size()).append(" employee(s) joined in ").append(ym).append(".");
                if (analysis.list() && !joined.isEmpty()) {
                    int limit = Math.min(joined.size(), 25);
                    for (int i = 0; i < limit; i++) {
                        Employee e = joined.get(i);
                        sb.append("\n- ").append(e.getFullName()).append(" (").append(e.getJoiningDate()).append(")");
                    }
                }
                yield answer(sb.toString(), "employees");
            }
            case ABSENT_TODAY_COUNT -> {
                if (!can(user, PermissionService.ATTENDANCE_READ)) yield restricted();
                var today = dashboardService.todayAttendance();
                long totalEmployees =
                        employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE);
                long noRecord = Math.max(0, totalEmployees - today.totalRecords());
                yield answer(today.absent() + " employee(s) are marked absent today; "
                        + today.present() + " present, " + today.leave() + " on leave, "
                        + today.halfDay() + " half-day, " + noRecord + " with no attendance record.", "attendance");
            }
            case ABSENT_TODAY_LIST -> {
                if (!can(user, PermissionService.ATTENDANCE_READ)) yield restricted();
                LocalDate today = LocalDate.now();
                List<Attendance> absentRecords =
                        attendanceRepository.findByAttendanceDateAndStatus(today, AttendanceStatus.ABSENT);
                if (absentRecords.isEmpty()) yield answer("No employees are marked absent today.", "attendance");
                StringBuilder sb = new StringBuilder();
                sb.append(absentRecords.size()).append(" employee(s) marked absent today:");
                int limit = Math.min(absentRecords.size(), 25);
                for (int i = 0; i < limit; i++) {
                    Employee e = absentRecords.get(i).getEmployee();
                    sb.append("\n- ").append(e == null ? "Unknown" : e.getFullName());
                    if (e != null && e.getDepartment() != null && e.getDepartment().getName() != null) {
                        sb.append(" - ").append(e.getDepartment().getName());
                    }
                }
                if (absentRecords.size() > limit) {
                    sb.append("\n... and ").append(absentRecords.size() - limit).append(" more.");
                }
                yield answer(sb.toString(), "attendance");
            }
            case PENDING_LEAVE, PENDING_LEAVE_COUNT -> {
                if (!can(user, PermissionService.LEAVE_READ)) yield restricted();
                var page = leaveService.search(null, null, "PENDING", null, null, null, PageRequest.of(0, 5));
                StringBuilder sb = new StringBuilder();
                sb.append(page.totalElements()).append(" pending leave request(s).");
                if (analysis.intent() == AiIntentAnalyzer.Intent.PENDING_LEAVE) {
                    for (LeaveRequestResponse r : page.content()) {
                        sb.append("\n- ").append(r.employeeName()).append(": ").append(r.leaveTypeName())
                                .append(", ").append(r.startDate()).append(" to ").append(r.endDate())
                                .append(" (").append(r.numberOfDays().stripTrailingZeros().toPlainString())
                                .append(" day(s))");
                    }
                    if (page.totalElements() > page.content().size()) {
                        sb.append("\n... showing first ").append(page.content().size()).append(".");
                    }
                }
                yield answer(sb.toString(), "leave_requests");
            }
            case PERSONAL_PENDING_LEAVE -> {
                Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                if (employeeId == null) yield restricted();
                var page = leaveService.search(employeeId, null, "PENDING", null, null, null, PageRequest.of(0, 5));
                StringBuilder sb = new StringBuilder();
                sb.append(page.totalElements()).append(" pending leave request(s) of yours.");
                for (LeaveRequestResponse r : page.content()) {
                    sb.append("\n- ").append(r.leaveTypeName()).append(", ").append(r.startDate()).append(" to ")
                            .append(r.endDate()).append(" (")
                            .append(r.numberOfDays().stripTrailingZeros().toPlainString()).append(" day(s))");
                }
                yield answer(sb.toString(), "leave_requests");
            }
            case MONTHLY_ATTENDANCE -> {
                YearMonth ym = analysis.month() == null ? YearMonth.now() : analysis.month();
                int year = ym.getYear();
                int month = ym.getMonthValue();
                if (can(user, PermissionService.ATTENDANCE_READ)) {
                    var employees = employeeRepository.findAll().stream()
                            .filter(e -> e.getDeletedAt() == null).toList();
                    long present = 0, absent = 0, halfDay = 0, leave = 0;
                    BigDecimal hours = BigDecimal.ZERO;
                    for (Employee e : employees) {
                        var s = attendanceService.monthlySummary(e.getId(), year, month);
                        present += s.presentDays(); absent += s.absentDays(); halfDay += s.halfDayDays();
                        leave += s.leaveDays(); hours = hours.add(s.totalWorkingHours());
                    }
                    yield answer("Monthly attendance summary for " + ym + ":\n"
                            + "- Employees: " + employees.size() + "\n- Present days: " + present
                            + "\n- Absent days: " + absent + "\n- Half-day: " + halfDay
                            + "\n- Leave days: " + leave + "\n- Total working hours: " + hours, "attendance");
                }
                Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                if (employeeId == null) yield restricted();
                var s = attendanceService.monthlySummary(employeeId, year, month);
                yield answer("Your monthly attendance summary for " + ym + ":\n"
                        + "- Present: " + s.presentDays() + "\n- Absent: " + s.absentDays()
                        + "\n- Half-day: " + s.halfDayDays() + "\n- Leave: " + s.leaveDays()
                        + "\n- Total working hours: " + s.totalWorkingHours(), "attendance");
            }
            case COMPARE_ATTENDANCE_DEPARTMENTS -> {
                if (!can(user, PermissionService.ATTENDANCE_READ)) yield restricted();
                YearMonth ym = analysis.month() == null ? YearMonth.now() : analysis.month();
                LocalDate from = ym.atDay(1);
                LocalDate to = ym.atEndOfMonth();
                List<Attendance> records = attendanceRepository.findByAttendanceDateBetween(from, to);
                if (records.isEmpty()) {
                    yield answer("No attendance records for " + ym + "; nothing to compare across departments.",
                            "attendance");
                }
                Map<String, long[]> byDept = new LinkedHashMap<>();  // present, absent, halfDay, leave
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
                StringBuilder sb = new StringBuilder();
                sb.append("Attendance by department for ").append(ym).append(" (present/absent/half-day/leave):");
                byDept.entrySet().stream()
                        .sorted(Map.Entry.<String, long[]>comparingByKey())
                        .forEach(en -> sb.append("\n- ").append(en.getKey()).append(": ")
                                .append(en.getValue()[0]).append("/").append(en.getValue()[1]).append("/")
                                .append(en.getValue()[2]).append("/").append(en.getValue()[3]));
                yield answer(sb.toString(), "attendance");
            }
            case MY_LEAVE_BALANCE -> {
                Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                if (employeeId == null) yield restricted();
                int year = LocalDate.now().getYear();
                List<LeaveBalanceDto> balances = leaveService.balances(employeeId, year);
                StringBuilder sb = new StringBuilder("Your leave balance for " + year + ":");
                if (balances.isEmpty()) sb.append("\n- No leave types configured.");
                for (LeaveBalanceDto b : balances) {
                    sb.append("\n- ").append(b.leaveTypeName()).append(": ");
                    if (b.unlimited()) {
                        sb.append("unlimited");
                    } else {
                        sb.append(b.availableDays().stripTrailingZeros().toPlainString())
                                .append(" day(s) available (")
                                .append(b.usedDays().stripTrailingZeros().toPlainString()).append(" used");
                        if (b.annualQuota() != null) {
                            sb.append(", quota ").append(b.annualQuota().stripTrailingZeros().toPlainString());
                        }
                        sb.append(")");
                    }
                }
                yield answer(sb.toString(), "leave_balances");
            }
            case MY_ATTENDANCE -> {
                Long employeeId = employeeService.findEmployeeIdByUserId(user.getId());
                if (employeeId == null) yield restricted();
                var s = analysis.month() == null
                        ? attendanceService.monthlySummary(employeeId, LocalDate.now().getYear(),
                                LocalDate.now().getMonthValue())
                        : attendanceService.monthlySummary(employeeId, analysis.month().getYear(),
                                analysis.month().getMonthValue());
                yield answer("This month you have " + s.presentDays() + " present, " + s.absentDays() + " absent, "
                        + s.halfDayDays() + " half-day, " + s.leaveDays() + " leave; total hours "
                        + s.totalWorkingHours() + ".", "attendance");
            }
            case UNSUPPORTED -> answer(NOT_SUPPORTED, "help");
        };
    }

    @Override
    public String provider() { return "internal"; }

    public boolean ready() { return true; }

    // ---------- helpers ----------

    private boolean can(CustomUserDetails user, String permission) {
        if (user.getRole() == Role.ADMIN) return true;
        if (user.getRole() != Role.HR) return false;
        try {
            return permissionService.getHrPermissions().contains(permission);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static Department resolveDepartment(List<Department> departments, String target, String question) {
        if (departments.isEmpty()) return null;
        String lowerQ = question == null ? "" : question.toLowerCase(Locale.ROOT);
        if (target != null) {
            for (Department d : departments) {
                if (matches(d.getName(), target) || matches(d.getCode(), target)) return d;
            }
            String lowerTarget = target.toLowerCase(Locale.ROOT);
            for (Department d : departments) {
                if (d.getName() != null && lowerQ.contains(d.getName().toLowerCase(Locale.ROOT))) return d;
                if (d.getName() != null && d.getName().toLowerCase(Locale.ROOT).contains(lowerTarget)) return d;
                if (d.getCode() != null && lowerQ.contains(d.getCode().toLowerCase(Locale.ROOT))) return d;
            }
        }
        for (Department d : departments) {
            if (d.getName() != null && lowerQ.contains(d.getName().toLowerCase(Locale.ROOT))) return d;
            if (d.getCode() != null && lowerQ.contains(d.getCode().toLowerCase(Locale.ROOT))) return d;
        }
        return null;
    }

    private static boolean matches(String a, String b) {
        return a != null && b != null && a.equalsIgnoreCase(b.trim());
    }

    private static String departmentNamesCsv(List<Department> departments) {
        if (departments.isEmpty()) return "(none)";
        StringBuilder sb = new StringBuilder();
        for (Department d : departments) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(d.getName());
        }
        return sb.toString();
    }

    private static String safe(String s) { return s == null ? "" : s; }

    private AiAskResponse answer(String text, String source) {
        return AiAskResponse.of(AiSanitizer.sanitize(text), provider(), List.of(source));
    }

    private AiAskResponse restricted() { return AiAskResponse.restricted(RESTRICTED, provider()); }
}
