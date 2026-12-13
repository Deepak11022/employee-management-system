package com.ems.attendance.service;

import com.ems.attendance.dto.AdminAttendanceRequest;
import com.ems.attendance.dto.AttendanceResponse;
import com.ems.attendance.dto.MonthlyAttendanceSummaryDto;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.BusinessRuleException;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.ResourceNotFoundException;
import com.ems.common.response.PageResponse;
import com.ems.employee.entity.Employee;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.notification.entity.NotificationType;
import com.ems.notification.service.NotificationService;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final AttendanceMapper mapper;

    public AttendanceService(AttendanceRepository attendanceRepository,
                             EmployeeRepository employeeRepository,
                             NotificationService notificationService,
                             AuditService auditService,
                             AttendanceMapper mapper) {
        this.attendanceRepository = attendanceRepository;
        this.employeeRepository = employeeRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.mapper = mapper;
    }

    // ---------- employee check-in / check-out ----------

    @Transactional
    public AttendanceResponse checkIn(Long employeeId, String remarks, Long actorUserId) {
        Employee employee = loadEmployee(employeeId);
        LocalDate today = LocalDate.now();
        if (attendanceRepository.existsByEmployee_IdAndAttendanceDate(employeeId, today)) {
            throw new ConflictException("Attendance already exists for employee on " + today
                    + ". Duplicate attendance records are not allowed.");
        }
        Attendance attendance = new Attendance();
        attendance.setEmployee(employee);
        attendance.setAttendanceDate(today);
        attendance.setCheckInAt(Instant.now());
        attendance.setCheckOutAt(null);
        attendance.setWorkingHours(BigDecimal.ZERO);
        attendance.setStatus(AttendanceStatus.PRESENT);
        attendance.setRemarks(blankToNull(remarks));
        Attendance saved = attendanceRepository.save(attendance);
        auditService.record(actorUserId, "ATTENDANCE_CHECK_IN", "ATTENDANCE", saved.getId(),
                employee.getEmployeeCode());
        return mapper.toResponse(saved);
    }

    @Transactional
    public AttendanceResponse checkOut(Long employeeId, String remarks, Long actorUserId) {
        LocalDate today = LocalDate.now();
        Attendance attendance = attendanceRepository.findByEmployee_IdAndAttendanceDate(employeeId, today)
                .orElseThrow(() -> new BusinessRuleException("No check-in found for today. Check in before checking out."));
        if (attendance.getCheckInAt() == null) {
            throw new BusinessRuleException("Cannot check out: no check-in time recorded");
        }
        if (attendance.getCheckOutAt() != null) {
            throw new ConflictException("Already checked out for today");
        }
        Instant checkOutAt = Instant.now();
        if (!checkOutAt.isAfter(attendance.getCheckInAt())) {
            throw new BusinessRuleException("Check-out time must be later than check-in time");
        }
        attendance.setCheckOutAt(checkOutAt);
        attendance.setWorkingHours(computeWorkingHours(attendance.getCheckInAt(), checkOutAt));
        if (remarks != null && !remarks.isBlank()) {
            String existing = attendance.getRemarks() == null ? "" : attendance.getRemarks() + " ";
            attendance.setRemarks((existing + remarks.trim()));
        }
        Attendance saved = attendanceRepository.save(attendance);
        auditService.record(actorUserId, "ATTENDANCE_CHECK_OUT", "ATTENDANCE", saved.getId(),
                "hours=" + saved.getWorkingHours());

        // Attendance alert: short day
        if (saved.getWorkingHours().compareTo(BigDecimal.valueOf(4)) < 0) {
            Employee employee = saved.getEmployee();
            if (employee.getUserId() != null) {
                notificationService.notify(employee.getUserId(), NotificationType.ATTENDANCE_ALERT,
                        "Short working hours",
                        "Today's working hours are " + saved.getWorkingHours() + ".",
                        "ATTENDANCE", saved.getId());
            }
        }
        return mapper.toResponse(saved);
    }

    // ---------- admin / HR marking ----------

    @Transactional
    public AttendanceResponse markAttendance(AdminAttendanceRequest request, Long actorUserId) {
        Employee employee = loadEmployee(request.employeeId());
        if (attendanceRepository.existsByEmployee_IdAndAttendanceDate(request.employeeId(), request.attendanceDate())) {
            throw new ConflictException("Attendance already exists for employee on " + request.attendanceDate()
                    + ". Prevent duplicate attendance records.");
        }
        boolean noTimesStatus = request.status() == AttendanceStatus.ABSENT || request.status() == AttendanceStatus.LEAVE;
        Instant checkInAt = null;
        Instant checkOutAt = null;
        BigDecimal workingHours = BigDecimal.ZERO;

        if (request.checkOutTime() != null && request.checkInTime() == null) {
            throw new BusinessRuleException("Check-out time requires a check-in time");
        }
        if (request.checkInTime() != null && request.checkOutTime() != null) {
            if (!request.checkOutTime().isAfter(request.checkInTime())) {
                throw new BusinessRuleException("Check-out time must be later than check-in time");
            }
            checkInAt = request.attendanceDate().atTime(request.checkInTime()).toInstant(ZoneOffset.UTC);
            checkOutAt = request.attendanceDate().atTime(request.checkOutTime()).toInstant(ZoneOffset.UTC);
            workingHours = computeWorkingHours(checkInAt, checkOutAt);
        } else if (request.checkInTime() != null) {
            checkInAt = request.attendanceDate().atTime(request.checkInTime()).toInstant(ZoneOffset.UTC);
        }
        if (noTimesStatus) {
            checkInAt = null;
            checkOutAt = null;
            workingHours = BigDecimal.ZERO;
        }
        // check-in/out times are not valid for ABSENT / LEAVE; if supplied for PRESENT/HALF_DAY they are validated above

        Attendance attendance = new Attendance();
        attendance.setEmployee(employee);
        attendance.setAttendanceDate(request.attendanceDate());
        attendance.setCheckInAt(checkInAt);
        attendance.setCheckOutAt(checkOutAt);
        attendance.setWorkingHours(workingHours);
        attendance.setStatus(request.status());
        attendance.setRemarks(blankToNull(request.remarks()));
        Attendance saved = attendanceRepository.save(attendance);
        auditService.record(actorUserId, "ATTENDANCE_MARKED", "ATTENDANCE", saved.getId(),
                employee.getEmployeeCode() + " " + request.status());
        return mapper.toResponse(saved);
    }

    // ---------- queries ----------

    public PageResponse<AttendanceResponse> search(Long employeeId, LocalDate from, LocalDate to,
                                                   String status, Long departmentId, Pageable pageable) {
        AttendanceStatus attendanceStatus = null;
        if (status != null && !status.isBlank()) {
            try {
                attendanceStatus = AttendanceStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("Invalid attendance status: " + status);
            }
        }
        var page = attendanceRepository.search(employeeId, from, to, attendanceStatus, departmentId, pageable);
        return PageResponse.from(page.map(mapper::toResponse), pageable.getSort().toString());
    }

    public List<AttendanceResponse> myAttendance(Long employeeId, LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        return attendanceRepository.findByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAsc(employeeId, start, end)
                .stream().map(mapper::toResponse).toList();
    }

    public List<AttendanceResponse> employeeAttendance(Long employeeId, LocalDate from, LocalDate to) {
        loadEmployee(employeeId);
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        return attendanceRepository.findByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAsc(employeeId, start, end)
                .stream().map(mapper::toResponse).toList();
    }

    public AttendanceResponse todayForEmployee(Long employeeId) {
        return attendanceRepository.findByEmployee_IdAndAttendanceDate(employeeId, LocalDate.now())
                .map(mapper::toResponse).orElse(null);
    }

    public MonthlyAttendanceSummaryDto monthlySummary(Long employeeId, int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();
        List<Attendance> records = attendanceRepository.findByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                employeeId, from, to);
        return summarize(employeeId, year, month, records);
    }

    public MonthlyAttendanceSummaryDto myMonthlySummary(Long employeeId, int year, int month) {
        return monthlySummary(employeeId, year, month);
    }

    /** Internal reuse for reports. */
    public List<Attendance> findInRange(LocalDate from, LocalDate to) {
        return attendanceRepository.findByAttendanceDateBetween(from, to);
    }

    // ---------- helpers ----------

    public static BigDecimal computeWorkingHours(Instant checkIn, Instant checkOut) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) return BigDecimal.ZERO;
        long seconds = Duration.between(checkIn, checkOut).getSeconds();
        return BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(3600), 2, RoundingMode.HALF_UP);
    }

    /** Pure function exposed for unit tests. */
    public static void validateCheckInOut(Instant checkIn, Instant checkOut) {
        if (checkIn == null) throw new BusinessRuleException("Check-in time is required");
        if (checkOut == null) throw new BusinessRuleException("Check-out time is required");
        if (!checkOut.isAfter(checkIn)) throw new BusinessRuleException("Check-out must be later than check-in");
    }

    private MonthlyAttendanceSummaryDto summarize(Long employeeId, int year, int month, List<Attendance> records) {
        long present = records.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
        long absent = records.stream().filter(a -> a.getStatus() == AttendanceStatus.ABSENT).count();
        long half = records.stream().filter(a -> a.getStatus() == AttendanceStatus.HALF_DAY).count();
        long leave = records.stream().filter(a -> a.getStatus() == AttendanceStatus.LEAVE).count();
        BigDecimal hours = records.stream().map(Attendance::getWorkingHours)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        long checkIns = records.stream().filter(a -> a.getCheckInAt() != null).count();
        long checkOuts = records.stream().filter(a -> a.getCheckOutAt() != null).count();
        return new MonthlyAttendanceSummaryDto(employeeId, year, month, present, absent, half, leave,
                records.size(), hours, checkIns, checkOuts);
    }

    private Employee loadEmployee(Long employeeId) {
        if (employeeId == null) throw new BusinessRuleException("Employee is required");
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> ResourceNotFoundException.of("Employee", employeeId));
        if (employee.getDeletedAt() != null) throw new BusinessRuleException("Employee is not active");
        return employee;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
