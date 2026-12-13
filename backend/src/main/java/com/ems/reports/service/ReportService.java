package com.ems.reports.service;

import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.attendance.service.AttendanceService;
import com.ems.department.dto.DepartmentStatsDto;
import com.ems.department.repository.DepartmentRepository;
import com.ems.department.service.DepartmentService;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.employee.service.EmployeeSpecifications;
import com.ems.leave.entity.LeaveRequest;
import com.ems.leave.entity.LeaveStatus;
import com.ems.leave.repository.LeaveRequestRepository;
import com.ems.reports.dto.ReportTable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ReportService {

    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE;

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final DepartmentService departmentService;
    private final AttendanceService attendanceService;

    public ReportService(EmployeeRepository employeeRepository,
                         DepartmentRepository departmentRepository,
                         AttendanceRepository attendanceRepository,
                         LeaveRequestRepository leaveRequestRepository,
                         DepartmentService departmentService,
                         AttendanceService attendanceService) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.departmentService = departmentService;
        this.attendanceService = attendanceService;
    }

    // ---------- employee reports ----------

    public ReportTable employeeReport(String search, Long departmentId, String employmentStatus,
                                      LocalDate joiningDateFrom, LocalDate joiningDateTo) {
        EmploymentStatus status = parseEmploymentStatus(employmentStatus);
        Specification<Employee> spec = Specification.where(EmployeeSpecifications.notDeleted())
                .and(EmployeeSpecifications.keyword(search))
                .and(EmployeeSpecifications.inDepartment(departmentId))
                .and(EmployeeSpecifications.hasStatus(status));
        List<Employee> employees = employeeRepository.findAll(spec, Sort.by("employeeCode"));
        List<List<String>> rows = new ArrayList<>();
        for (Employee e : employees) {
            if (joiningDateFrom != null && e.getJoiningDate().isBefore(joiningDateFrom)) continue;
            if (joiningDateTo != null && e.getJoiningDate().isAfter(joiningDateTo)) continue;
            rows.add(List.of(
                    str(e.getId()), str(e.getEmployeeCode()), str(e.getFirstName()), str(e.getLastName()),
                    str(e.getEmail()), str(e.getPhone()),
                    e.getDepartment() == null ? "" : str(e.getDepartment().getName()),
                    str(e.getDesignation()), str(e.getEmploymentType()), str(e.getEmploymentStatus()),
                    e.getJoiningDate() == null ? "" : e.getJoiningDate().format(ISO),
                    e.getManager() == null ? "" : e.getManager().getFullName(),
                    e.getCreatedAt() == null ? "" : e.getCreatedAt().toString(),
                    e.getUpdatedAt() == null ? "" : e.getUpdatedAt().toString()));
        }
        return new ReportTable("Employee Report",
                List.of("Employee ID", "Employee Code", "First Name", "Last Name", "Email", "Phone",
                        "Department", "Designation", "Employment Type", "Employment Status",
                        "Joining Date", "Manager", "Created At", "Updated At"), rows);
    }

    public ReportTable departmentWiseEmployeeReport() {
        List<List<String>> rows = new ArrayList<>();
        for (DepartmentStatsDto d : departmentService.statistics()) {
            rows.add(List.of(str(d.departmentId()), str(d.departmentName()), str(d.departmentCode()),
                    String.valueOf(d.totalEmployees()), String.valueOf(d.activeEmployees()),
                    String.valueOf(d.inactiveEmployees())));
        }
        return new ReportTable("Department-wise Employee Report",
                List.of("Department ID", "Department", "Code", "Total Employees", "Active Employees",
                        "Inactive Employees"), rows);
    }

    public ReportTable employeeStatusReport() {
        List<Employee> employees = employeeRepository.findAll(EmployeeSpecifications.notDeleted());
        List<List<String>> rows = new ArrayList<>();
        for (EmploymentStatus s : EmploymentStatus.values()) {
            long count = employees.stream().filter(e -> e.getEmploymentStatus() == s).count();
            rows.add(List.of(s.name(), String.valueOf(count)));
        }
        return new ReportTable("Employee Status Report", List.of("Status", "Count"), rows);
    }

    // ---------- attendance reports ----------

    public ReportTable attendanceReport(LocalDate from, LocalDate to, Long departmentId, Long employeeId, String status) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        AttendanceStatus attendanceStatus = parseAttendanceStatus(status);
        Pageable pageable = Pageable.unpaged(Sort.by("id"));
        // query without paging; repo applies ORDER BY
        List<Attendance> records;
        if (departmentId != null || employeeId != null || attendanceStatus != null) {
            records = attendanceRepository.search(employeeId, start, end, attendanceStatus, departmentId,
                    Pageable.unpaged()).getContent();
        } else {
            records = attendanceRepository.findByAttendanceDateBetween(start, end);
        }
        List<List<String>> rows = new ArrayList<>();
        for (Attendance a : records) {
            Employee e = a.getEmployee();
            rows.add(List.of(
                    str(a.getId()),
                    e == null ? "" : str(e.getEmployeeCode()),
                    e == null ? "" : e.getFullName(),
                    e == null || e.getDepartment() == null ? "" : e.getDepartment().getName(),
                    a.getAttendanceDate().format(ISO),
                    a.getCheckInAt() == null ? "" : a.getCheckInAt().toString(),
                    a.getCheckOutAt() == null ? "" : a.getCheckOutAt().toString(),
                    a.getWorkingHours().toPlainString(),
                    a.getStatus().name(),
                    a.getRemarks() == null ? "" : a.getRemarks()));
        }
        return new ReportTable("Attendance Report",
                List.of("Attendance ID", "Employee Code", "Employee", "Department", "Date",
                        "Check-in", "Check-out", "Working Hours", "Status", "Remarks"), rows);
    }

    public ReportTable monthlyAttendanceReport(int year, int month, Long departmentId) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();
        Specification<Employee> spec = Specification.where(EmployeeSpecifications.notDeleted())
                .and(EmployeeSpecifications.inDepartment(departmentId));
        List<Employee> employees = employeeRepository.findAll(spec, Sort.by("employeeCode"));
        List<List<String>> rows = new ArrayList<>();
        for (Employee e : employees) {
            var summary = attendanceService.monthlySummary(e.getId(), year, month);
            rows.add(List.of(
                    str(e.getEmployeeCode()), e.getFullName(),
                    e.getDepartment() == null ? "" : e.getDepartment().getName(),
                    String.valueOf(summary.presentDays()), String.valueOf(summary.absentDays()),
                    String.valueOf(summary.halfDayDays()), String.valueOf(summary.leaveDays()),
                    String.valueOf(summary.totalRecords()), summary.totalWorkingHours().toPlainString()));
        }
        return new ReportTable("Monthly Attendance Report " + ym,
                List.of("Employee Code", "Employee", "Department", "Present", "Absent", "Half Day",
                        "Leave", "Total Records", "Working Hours"), rows);
    }

    // ---------- leave report ----------

    public ReportTable leaveReport(LocalDate from, LocalDate to, Long departmentId, Long employeeId,
                                   Long leaveTypeId, String status) {
        LeaveStatus leaveStatus = parseLeaveStatus(status);
        var page = leaveRequestRepository.search(employeeId, leaveTypeId, leaveStatus, departmentId, from, to,
                Pageable.unpaged());
        List<List<String>> rows = new ArrayList<>();
        for (LeaveRequest l : page.getContent()) {
            Employee e = l.getEmployee();
            rows.add(List.of(
                    str(l.getId()),
                    e == null ? "" : str(e.getEmployeeCode()),
                    e == null ? "" : e.getFullName(),
                    e == null || e.getDepartment() == null ? "" : e.getDepartment().getName(),
                    l.getLeaveType() == null ? "" : l.getLeaveType().getName(),
                    l.getStartDate().format(ISO), l.getEndDate().format(ISO),
                    l.getNumberOfDays().stripTrailingZeros().toPlainString(),
                    l.getStatus().name(),
                    l.getReason() == null ? "" : l.getReason(),
                    l.getApprovalRemarks() == null ? "" : l.getApprovalRemarks(),
                    l.getCreatedAt() == null ? "" : l.getCreatedAt().toString()));
        }
        return new ReportTable("Leave Report",
                List.of("Leave ID", "Employee Code", "Employee", "Department", "Leave Type",
                        "Start Date", "End Date", "Days", "Status", "Reason", "Approval Remarks", "Created At"),
                rows);
    }

    // ---------- helpers ----------

    private static String str(Object value) { return value == null ? "" : String.valueOf(value); }

    private static EmploymentStatus parseEmploymentStatus(String status) {
        if (status == null || status.isBlank()) return null;
        try { return EmploymentStatus.valueOf(status.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { return null; }
    }

    private static AttendanceStatus parseAttendanceStatus(String status) {
        if (status == null || status.isBlank()) return null;
        try { return AttendanceStatus.valueOf(status.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { return null; }
    }

    private static LeaveStatus parseLeaveStatus(String status) {
        if (status == null || status.isBlank()) return null;
        try { return LeaveStatus.valueOf(status.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { return null; }
    }
}
