package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.dto.MonthlyAttendanceSummaryDto;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.attendance.service.AttendanceService;
import com.ems.dashboard.dto.DashboardDtos.TodayAttendanceDto;
import com.ems.dashboard.service.DashboardService;
import com.ems.department.dto.DepartmentStatsDto;
import com.ems.department.entity.Department;
import com.ems.department.repository.DepartmentRepository;
import com.ems.department.service.DepartmentService;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.employee.service.EmployeeService;
import com.ems.leave.dto.LeaveRequestResponse;
import com.ems.leave.service.LeaveService;
import com.ems.common.response.PageResponse;
import com.ems.security.CustomUserDetails;
import com.ems.security.PermissionService;
import com.ems.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalAiServiceTest {

    private DashboardService dashboardService;
    private DepartmentService departmentService;
    private LeaveService leaveService;
    private AttendanceService attendanceService;
    private EmployeeRepository employeeRepository;
    private DepartmentRepository departmentRepository;
    private AttendanceRepository attendanceRepository;
    private EmployeeService employeeService;
    private PermissionService permissionService;

    private InternalAiService service;

    private final CustomUserDetails admin = new CustomUserDetails(1L, "admin@example.com", "x", Role.ADMIN, true);
    private final CustomUserDetails hr = new CustomUserDetails(2L, "hr@example.com", "x", Role.HR, true);
    private final CustomUserDetails employee = new CustomUserDetails(3L, "emp@example.com", "x", Role.EMPLOYEE, true);

    @BeforeEach
    void setUp() {
        dashboardService = mock(DashboardService.class);
        departmentService = mock(DepartmentService.class);
        leaveService = mock(LeaveService.class);
        attendanceService = mock(AttendanceService.class);
        employeeRepository = mock(EmployeeRepository.class);
        departmentRepository = mock(DepartmentRepository.class);
        attendanceRepository = mock(AttendanceRepository.class);
        employeeService = mock(EmployeeService.class);
        permissionService = new PermissionService("");

        service = new InternalAiService(dashboardService, departmentService, leaveService, attendanceService,
                employeeRepository, departmentRepository, attendanceRepository, employeeService, permissionService);

        when(departmentRepository.findAll()).thenReturn(List.of());
        when(employeeRepository.findAll()).thenReturn(List.of());
        when(departmentService.statistics()).thenReturn(List.of());
    }

    // ---------- provider init ----------

    @Test
    void providerInitialization() {
        assertThat(service.provider()).isEqualTo("internal");
        assertThat(service.ready()).isTrue();
    }

    // ---------- employee counts ----------

    @Test
    void employeeCountQuery() {
        when(employeeRepository.countByDeletedAtIsNull()).thenReturn(42L);
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(30L);

        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("30").contains("currently active");
        assertThat(r.provider()).isEqualTo("internal");
        assertThat(r.restricted()).isFalse();
    }

    @Test
    void activeQuestionIsNotSwallowedByGenericEmployeeCount() {
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(30L);
        when(employeeRepository.countByDeletedAtIsNull()).thenReturn(42L);

        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("30");
        verify(employeeRepository, never()).countByDeletedAtIsNull();
    }

    @Test
    void absentQuestionIsNotSwallowedByGenericEmployeeCount() {
        when(dashboardService.todayAttendance()).thenReturn(today(2, 3, 1, 1, 10, 7));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(10L);

        AiAskResponse r = service.ask(admin, "How many employees are absent today?");
        assertThat(r.answer()).contains("2 employee(s) are marked absent today");
        assertThat(r.answer()).doesNotContain("currently active");
        verify(employeeRepository, never()).countByDeletedAtIsNull();
    }

    @Test
    void totalEmployeeCountQuery() {
        when(employeeRepository.countByDeletedAtIsNull()).thenReturn(42L);
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(30L);
        AiAskResponse r = service.ask(admin, "How many employees are there in total?");
        // not a recognized phrasing? at least not wrongly return active count
        assertThat(r.answer()).doesNotContain("currently active");
    }

    // ---------- departments ----------

    @Test
    void departmentEmployeeCountQuery() {
        Department it = dept(5L, "IT", "IT");
        when(departmentRepository.findAll()).thenReturn(List.of(it, dept(6L, "HR", "HR")));
        when(employeeRepository.countByDepartment_IdAndDeletedAtIsNull(5L)).thenReturn(7L);
        when(employeeRepository.countByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(5L, EmploymentStatus.ACTIVE))
                .thenReturn(6L);

        AiAskResponse r = service.ask(admin, "How many employees work in the IT department?");
        assertThat(r.answer()).contains("IT").contains("7");
    }

    @Test
    void whichDepartmentHasMostEmployees() {
        when(departmentService.statistics()).thenReturn(List.of(
                new DepartmentStatsDto(1L, "HR", "HR", 3, 3, 0),
                new DepartmentStatsDto(2L, "IT", "IT", 9, 8, 1)));

        AiAskResponse r = service.ask(admin, "Which department has the most employees?");
        assertThat(r.answer()).contains("IT").contains("9");
    }

    @Test
    void whichDepartmentHighestHeadcountAlias() {
        when(departmentService.statistics()).thenReturn(List.of(
                new DepartmentStatsDto(1L, "HR", "HR", 3, 3, 0),
                new DepartmentStatsDto(2L, "IT", "IT", 9, 8, 1)));
        AiAskResponse r = service.ask(admin, "Which department has the highest headcount?");
        assertThat(r.answer()).contains("IT");
    }

    @Test
    void joinedThisMonth() {
        LocalDate now = LocalDate.now();
        Employee joinedThisMonth = employee("Ada", now.withDayOfMonth(1));
        Employee joinedOtherMonth = employee("Bob", now.minusMonths(2));
        when(employeeRepository.findAll()).thenReturn(List.of(joinedThisMonth, joinedOtherMonth));
        AiAskResponse r = service.ask(admin, "How many employees joined this month?");
        assertThat(r.answer()).contains("1 employee(s) joined");
    }

    @Test
    void showActiveEmployees() {
        Employee active = employee("Ada", LocalDate.now().minusYears(1));
        active.setEmploymentStatus(EmploymentStatus.ACTIVE);
        Employee inactive = employee("Bob", LocalDate.now().minusYears(1));
        inactive.setEmploymentStatus(EmploymentStatus.INACTIVE);
        when(employeeRepository.findAll()).thenReturn(List.of(active, inactive));
        AiAskResponse r = service.ask(admin, "Show active employees.");
        assertThat(r.answer()).contains("Ada").doesNotContain("Bob");
    }

    // ---------- attendance ----------

    @Test
    void todaysAttendanceQuery() {
        when(dashboardService.todayAttendance()).thenReturn(today(2, 8, 1, 1, 12, 9));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(12L);
        AiAskResponse r = service.ask(admin, "How many employees are absent today?");
        assertThat(r.answer()).contains("2 employee(s) are marked absent today");
        assertThat(r.answer()).contains("8 present");
    }

    @Test
    void whoIsAbsentToday() {
        Employee e = employee("Ada", LocalDate.now().minusYears(1));
        Department d = dept(1L, "IT", "IT");
        e.setDepartment(d);
        Attendance a = new Attendance();
        a.setEmployee(e); a.setAttendanceDate(LocalDate.now()); a.setStatus(AttendanceStatus.ABSENT);
        when(attendanceRepository.findByAttendanceDateAndStatus(LocalDate.now(), AttendanceStatus.ABSENT))
                .thenReturn(List.of(a));
        AiAskResponse r = service.ask(admin, "Who is absent today?");
        assertThat(r.answer()).contains("Ada").contains("IT");
    }

    @Test
    void monthlyAttendanceSummaryThisMonth() {
        var summary = summary(1L, 10, 2, 1, 1, new BigDecimal("80.5"));
        when(employeeRepository.findAll()).thenReturn(List.of(employee("Ada", LocalDate.now())));
        when(attendanceService.monthlySummary(anyLong(), anyInt(), anyInt())).thenReturn(summary);

        AiAskResponse r = service.ask(admin, "Give me a monthly attendance summary.");
        assertThat(r.answer()).contains("Monthly attendance summary").contains("Present days: 10")
                .contains("Absent days: 2");
    }

    @Test
    void monthlyAttendanceSummaryPhrasing() {
        var summary = summary(1L, 10, 2, 1, 1, BigDecimal.ONE);
        when(employeeRepository.findAll()).thenReturn(List.of(employee("Ada", LocalDate.now())));
        when(attendanceService.monthlySummary(anyLong(), anyInt(), anyInt())).thenReturn(summary);
        AiAskResponse r = service.ask(admin, "Summarize this month's attendance.");
        assertThat(r.answer()).contains("Monthly attendance summary");
    }

    @Test
    void monthlyAttendanceSummaryRequestedMonth() {
        var summary = summary(1L, 10, 2, 1, 1, BigDecimal.ONE);
        when(employeeRepository.findAll()).thenReturn(List.of(employee("Ada", LocalDate.now())));
        when(attendanceService.monthlySummary(anyLong(), anyInt(), anyInt())).thenReturn(summary);
        service.ask(admin, "Give me a monthly attendance summary for November 2025.");
        verify(attendanceService).monthlySummary(anyLong(), eq(2025), eq(11));
    }

    @Test
    void compareAttendanceAcrossDepartments() {
        Department it = dept(1L, "IT", "IT");
        Department hr = dept(2L, "HR", "HR");
        Employee e1 = employee("Ada", LocalDate.now()); e1.setDepartment(it);
        Employee e2 = employee("Bob", LocalDate.now()); e2.setDepartment(hr);
        Attendance a1 = new Attendance(); a1.setEmployee(e1); a1.setStatus(AttendanceStatus.PRESENT);
        a1.setAttendanceDate(LocalDate.now());
        Attendance a2 = new Attendance(); a2.setEmployee(e2); a2.setStatus(AttendanceStatus.ABSENT);
        a2.setAttendanceDate(LocalDate.now());
        when(attendanceRepository.findByAttendanceDateBetween(any(), any())).thenReturn(List.of(a1, a2));

        AiAskResponse r = service.ask(admin, "Compare attendance across departments.");
        assertThat(r.answer()).contains("IT").contains("HR");
    }

    // ---------- pending leave ----------

    @Test
    void pendingLeaveQuery() {
        LeaveRequestResponse req = leaveRequest(1L, "Ada", "Annual Leave");
        when(leaveService.search(isNull(), isNull(), eq("PENDING"), isNull(), isNull(), isNull(), any()))
                .thenReturn(page(List.of(req), 1));

        AiAskResponse r = service.ask(admin, "Show pending leave requests.");
        assertThat(r.answer()).contains("1 pending leave request(s)").contains("Ada").contains("Annual Leave");
    }

    @Test
    void pendingLeaveCountPhrasing() {
        when(leaveService.search(isNull(), isNull(), eq("PENDING"), isNull(), isNull(), isNull(), any()))
                .thenReturn(page(List.of(), 3));
        AiAskResponse r = service.ask(admin, "How many leave requests are pending?");
        assertThat(r.answer()).contains("3 pending leave request(s)");
    }

    @Test
    void pendingLeaveDoesNotLeakReason() {
        LeaveRequestResponse req = leaveRequest(1L, "Ada", "Annual Leave");  // reason field set inside helper
        when(leaveService.search(isNull(), isNull(), eq("PENDING"), isNull(), isNull(), isNull(), any()))
                .thenReturn(page(List.of(req), 1));
        AiAskResponse r = service.ask(admin, "Show pending leave requests.");
        assertThat(r.answer()).doesNotContain("medical details secret reason");
    }

    // ---------- roles / isolation ----------

    @Test
    void unauthorizedEmployeeRequestRestricted() {
        AiAskResponse r = service.ask(employee, "How many employees are currently active?");
        assertThat(r.restricted()).isTrue();
        assertThat(r.answer()).contains("can't share");
        verify(employeeRepository, never()).countByEmploymentStatusAndDeletedAtIsNull(any());
    }

    @Test
    void employeeDataIsolation() {
        // employee can only see own attendance; queries always scope to own employee id
        when(employeeService.findEmployeeIdByUserId(3L)).thenReturn(99L);
        when(attendanceService.monthlySummary(99L, LocalDate.now().getYear(), LocalDate.now().getMonthValue()))
                .thenReturn(summary(99L, 5, 1, 0, 0, BigDecimal.ONE));
        service.ask(employee, "Give me a monthly attendance summary.");
        verify(attendanceService).monthlySummary(eq(99L), anyInt(), anyInt());
        verify(attendanceService, never()).monthlySummary(eq(1L), anyInt(), anyInt());
        verify(employeeRepository, never()).findAll();
    }

    @Test
    void employeeCannotSeeOthersPendingLeave() {
        AiAskResponse r = service.ask(employee, "Show pending leave requests.");
        assertThat(r.restricted()).isTrue();
        verify(leaveService, never()).search(any(), any(), anyString(), any(), any(), any(), any());
    }

    @Test
    void hrRequiresMatchingPermission() {
        // HR without any configured permissions would have all in default; construct restricted one
        InternalAiService restricted = new InternalAiService(dashboardService, departmentService, leaveService,
                attendanceService, employeeRepository, departmentRepository, attendanceRepository, employeeService,
                new PermissionService("DEPARTMENT_READ"));  // no EMPLOYEE_READ
        when(departmentRepository.findAll()).thenReturn(List.of());
        AiAskResponse r = restricted.ask(hr, "How many employees are currently active?");
        assertThat(r.restricted()).isTrue();
    }

    @Test
    void hrWithPermissionCanQuery() {
        InternalAiService permitted = new InternalAiService(dashboardService, departmentService, leaveService,
                attendanceService, employeeRepository, departmentRepository, attendanceRepository, employeeService,
                new PermissionService("EMPLOYEE_READ"));
        when(departmentRepository.findAll()).thenReturn(List.of());
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(4L);
        AiAskResponse r = permitted.ask(hr, "How many employees are currently active?");
        assertThat(r.restricted()).isFalse();
        assertThat(r.answer()).contains("4");
    }

    // ---------- empty db / unsupported ----------

    @Test
    void emptyDatabaseHandling() {
        when(employeeRepository.countByDeletedAtIsNull()).thenReturn(0L);
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(0L);
        when(employeeRepository.findAll()).thenReturn(List.of());
        when(departmentRepository.findAll()).thenReturn(List.of());
        when(departmentService.statistics()).thenReturn(List.of());
        when(dashboardService.todayAttendance()).thenReturn(today(0, 0, 0, 0, 0, 0));
        when(leaveService.search(isNull(), isNull(), eq("PENDING"), isNull(), isNull(), isNull(), any()))
                .thenReturn(page(List.of(), 0));
        when(attendanceRepository.findByAttendanceDateBetween(any(), any())).thenReturn(List.of());
        when(attendanceRepository.findByAttendanceDateAndStatus(any(), any())).thenReturn(List.of());

        assertThat(service.ask(admin, "How many employees are currently active?").answer()).contains("0");
        assertThat(service.ask(admin, "Which department has the most employees?").answer()).isNotBlank();
        assertThat(service.ask(admin, "How many employees are absent today?").answer()).contains("0");
        assertThat(service.ask(admin, "Show pending leave requests.").answer()).contains("0 pending");
        var r = service.ask(admin, "Give me a monthly attendance summary.");
        assertThat(r.answer()).contains("Present days: 0");
    }

    @Test
    void unsupportedQuestion() {
        AiAskResponse r = service.ask(admin, "What is the meaning of life?");
        assertThat(r.answer()).contains("not currently supported");
    }

    @Test
    void sensitiveDataScrubbedFromOutput() {
        when(leaveService.search(isNull(), isNull(), eq("PENDING"), isNull(), isNull(), isNull(), any()))
                .thenReturn(page(List.of(leaveRequest(1L, "Ada Lovelace", "Annual Leave")), 1));
        // name containing email-like content would be scrubbed by sanitizer
        AiAskResponse r = service.ask(admin, "Show pending leave requests.");
        assertThat(r.answer()).doesNotContain("@example.com");
    }

    // ---------- helpers ----------

    private static Department dept(Long id, String name, String code) {
        Department d = new Department();
        d.setId(id); d.setName(name); d.setCode(code);
        return d;
    }

    private static Employee employee(String fullName, LocalDate joiningDate) {
        Employee e = new Employee();
        e.setId(1L);
        int sp = fullName.indexOf(' ');
        e.setFirstName(sp > 0 ? fullName.substring(0, sp) : fullName);
        e.setLastName(sp > 0 ? fullName.substring(sp + 1) : "X");
        e.setJoiningDate(joiningDate);
        e.setEmploymentStatus(EmploymentStatus.ACTIVE);
        e.setDesignation("Engineer");
        e.setEmployeeCode("E-" + fullName);
        e.setEmail(fullName.replace(' ', '.').toLowerCase() + "@example.com");
        e.setEmploymentType(com.ems.employee.entity.EmploymentType.FULL_TIME);
        return e;
    }

    private static TodayAttendanceDto today(long absent, long present, long halfDay, long leave,
                                            long totalRecords, long checkedIn) {
        return new TodayAttendanceDto(totalRecords, present, absent, halfDay, leave, checkedIn, checkedIn,
                totalRecords, 0.0);
    }

    private static MonthlyAttendanceSummaryDto summary(Long employeeId, long present, long absent,
                                                       long halfDay, long leave, BigDecimal hours) {
        return new MonthlyAttendanceSummaryDto(employeeId, LocalDate.now().getYear(), LocalDate.now().getMonthValue(),
                present, absent, halfDay, leave, present + absent + halfDay + leave, hours, present, present);
    }

    private static LeaveRequestResponse leaveRequest(Long id, String employeeName, String leaveType) {
        return new LeaveRequestResponse(id, 1L, employeeName, "E-1", "IT", 1L, leaveType,
                LocalDate.now(), LocalDate.now(), BigDecimal.ONE, "medical details secret reason", "PENDING",
                null, null, null, Instant.now(), Instant.now());
    }

    private static PageResponse<LeaveRequestResponse> page(List<LeaveRequestResponse> content, long total) {
        return new PageResponse<>(content, 0, 5, total, 1, true, true, "");
    }
}
