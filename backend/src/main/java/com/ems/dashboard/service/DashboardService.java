package com.ems.dashboard.service;

import com.ems.attendance.dto.AttendanceResponse;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.attendance.service.AttendanceMapper;
import com.ems.attendance.service.AttendanceService;
import com.ems.common.audit.AuditLog;
import com.ems.common.audit.AuditLogRepository;
import com.ems.common.exception.ResourceNotFoundException;
import com.ems.dashboard.dto.DashboardDtos.*;
import com.ems.department.repository.DepartmentRepository;
import com.ems.department.service.DepartmentService;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.employee.service.EmployeeMapper;
import com.ems.leave.entity.LeaveRequest;
import com.ems.leave.entity.LeaveStatus;
import com.ems.leave.repository.LeaveRequestRepository;
import com.ems.leave.service.LeaveMapper;
import com.ems.leave.service.LeaveService;
import com.ems.notification.dto.NotificationDto;
import com.ems.notification.service.NotificationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final AuditLogRepository auditLogRepository;
    private final DepartmentService departmentService;
    private final LeaveService leaveService;
    private final AttendanceService attendanceService;
    private final NotificationService notificationService;
    private final EmployeeMapper employeeMapper;
    private final AttendanceMapper attendanceMapper;
    private final LeaveMapper leaveMapper;

    public DashboardService(EmployeeRepository employeeRepository,
                            DepartmentRepository departmentRepository,
                            AttendanceRepository attendanceRepository,
                            LeaveRequestRepository leaveRequestRepository,
                            AuditLogRepository auditLogRepository,
                            DepartmentService departmentService,
                            LeaveService leaveService,
                            AttendanceService attendanceService,
                            NotificationService notificationService,
                            EmployeeMapper employeeMapper,
                            AttendanceMapper attendanceMapper,
                            LeaveMapper leaveMapper) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.auditLogRepository = auditLogRepository;
        this.departmentService = departmentService;
        this.leaveService = leaveService;
        this.attendanceService = attendanceService;
        this.notificationService = notificationService;
        this.employeeMapper = employeeMapper;
        this.attendanceMapper = attendanceMapper;
        this.leaveMapper = leaveMapper;
    }

    // ---------- ADMIN ----------

    public AdminDashboardDto adminDashboard() {
        long totalEmployees = employeeRepository.countByDeletedAtIsNull();
        long activeEmployees = employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE);
        long inactiveEmployees = totalEmployees - activeEmployees;
        long totalDepartments = departmentRepository.count();
        TodayAttendanceDto today = todayAttendance();
        long employeesOnLeave = countEmployeesOnLeave(LocalDate.now());

        List<ActivityDto> recentEmployeeActivities = auditLogRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .filter(a -> "EMPLOYEE".equals(a.getEntityType()))
                .limit(10)
                .map(this::toActivity)
                .toList();

        return new AdminDashboardDto(
                totalEmployees, activeEmployees, inactiveEmployees, totalDepartments, today, employeesOnLeave,
                departmentService.statistics(), attendanceTrend(14), recentEmployeeActivities);
    }

    // ---------- HR ----------

    public HrDashboardDto hrDashboard() {
        long total = employeeRepository.countByDeletedAtIsNull();
        long active = employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE);
        long onLeave = employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ON_LEAVE);
        long probation = employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.PROBATION);
        EmployeeStatsDto employeeStats = new EmployeeStatsDto(
                total, active, total - active, onLeave, probation, departmentRepository.count());

        List<LeaveRequest> pending = leaveRequestRepository.findByStatusOrderByCreatedAtDesc(LeaveStatus.PENDING);
        List<ActivityDto> recentActivities = auditLogRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .limit(10).map(this::toActivity).toList();

        return new HrDashboardDto(
                employeeStats,
                pending.size(),
                pending.stream().limit(10).map(leaveMapper::toResponse).toList(),
                todayAttendance(),
                departmentService.statistics(),
                recentActivities);
    }

    // ---------- EMPLOYEE ----------

    public EmployeeDashboardDto employeeDashboard(Long userId) {
        Employee employee = employeeRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No employee profile is linked to your account"));
        Long employeeId = employee.getId();
        LocalDate today = LocalDate.now();

        AttendanceResponse todaysAttendance = attendanceService.todayForEmployee(employeeId);
        boolean checkedIn = todaysAttendance != null && todaysAttendance.checkInAt() != null;
        boolean checkedOut = todaysAttendance != null && todaysAttendance.checkOutAt() != null;

        List<com.ems.leave.dto.LeaveBalanceDto> leaveBalance = leaveService.balances(employeeId, today.getYear());
        List<LeaveRequest> myLeaves = leaveRequestRepository.findByEmployee_IdOrderByCreatedAtDesc(employeeId);
        LeaveStatusSummaryDto leaveStatus = new LeaveStatusSummaryDto(
                myLeaves.stream().filter(l -> l.getStatus() == LeaveStatus.PENDING).count(),
                myLeaves.stream().filter(l -> l.getStatus() == LeaveStatus.APPROVED).count(),
                myLeaves.stream().filter(l -> l.getStatus() == LeaveStatus.REJECTED).count(),
                myLeaves.stream().filter(l -> l.getStatus() == LeaveStatus.CANCELLED).count(),
                myLeaves.size());

        return new EmployeeDashboardDto(
                employeeMapper.toResponse(employee),
                todaysAttendance,
                checkedIn,
                checkedOut,
                attendanceService.monthlySummary(employeeId, today.getYear(), today.getMonthValue()),
                leaveBalance,
                leaveStatus,
                notificationService.recentForCurrentUser(5));
    }

    // ---------- shared ----------

    public TodayAttendanceDto todayAttendance() { return todayAttendance(LocalDate.now()); }

    public TodayAttendanceDto todayAttendance(LocalDate date) {
        List<Attendance> records = attendanceRepository.findByAttendanceDate(date);
        long present = records.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
        long absent = records.stream().filter(a -> a.getStatus() == AttendanceStatus.ABSENT).count();
        long halfDay = records.stream().filter(a -> a.getStatus() == AttendanceStatus.HALF_DAY).count();
        long leave = records.stream().filter(a -> a.getStatus() == AttendanceStatus.LEAVE).count();
        long checkedIn = records.stream().filter(a -> a.getCheckInAt() != null).count();
        long checkedOut = records.stream().filter(a -> a.getCheckOutAt() != null).count();
        long totalActive = employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE);
        double rate = totalActive == 0 ? 0.0 : Math.round((present + halfDay * 0.5) * 1000.0 / totalActive) / 10.0;
        return new TodayAttendanceDto(records.size(), present, absent, halfDay, leave, checkedIn, checkedOut,
                totalActive, rate);
    }

    public long countEmployeesOnLeave(LocalDate date) {
        Set<Long> onLeaveEmployeeIds = new HashSet<>();
        for (Attendance a : attendanceRepository.findByAttendanceDateAndStatus(date, AttendanceStatus.LEAVE)) {
            if (a.getEmployee() != null) onLeaveEmployeeIds.add(a.getEmployee().getId());
        }
        for (LeaveRequest l : leaveRequestRepository.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(date, date)) {
            if (l.getStatus() == LeaveStatus.APPROVED && l.getEmployee() != null) {
                onLeaveEmployeeIds.add(l.getEmployee().getId());
            }
        }
        return onLeaveEmployeeIds.size();
    }

    public List<AttendanceTrendPointDto> attendanceTrend(int days) {
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(days - 1L);
        List<Attendance> records = attendanceRepository.findByAttendanceDateBetween(start, end);
        List<AttendanceTrendPointDto> points = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            LocalDate date = start.plusDays(i);
            long present = records.stream().filter(a -> a.getAttendanceDate().equals(date)
                    && a.getStatus() == AttendanceStatus.PRESENT).count();
            long absent = records.stream().filter(a -> a.getAttendanceDate().equals(date)
                    && a.getStatus() == AttendanceStatus.ABSENT).count();
            long halfDay = records.stream().filter(a -> a.getAttendanceDate().equals(date)
                    && a.getStatus() == AttendanceStatus.HALF_DAY).count();
            long leave = records.stream().filter(a -> a.getAttendanceDate().equals(date)
                    && a.getStatus() == AttendanceStatus.LEAVE).count();
            points.add(new AttendanceTrendPointDto(date.toString(), present, absent, halfDay, leave,
                    present + absent + halfDay + leave));
        }
        return points;
    }

    private ActivityDto toActivity(AuditLog a) {
        return new ActivityDto(a.getId(), a.getActorUserId(), a.getAction(), a.getEntityType(),
                a.getEntityId(), a.getDetails(), a.getCreatedAt());
    }
}
